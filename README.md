# 社区医院门诊系统

Spring Boot 3 + MyBatis-Plus + MySQL + Vue 3 + Element Plus。

## Docker 全栈部署

Compose 包含三个服务，只有 `web` 对外暴露 80 端口：

| 服务 | 作用 | 端口暴露 |
|---|---|---|
| `mysql` | MySQL 8，首次空卷时按顺序初始化数据库 | 容器内 3306，不映射宿主机 |
| `backend` | 运行 Spring Boot jar，JVM 堆上限固定 `-Xmx512m` | 容器内 8080，不映射宿主机 |
| `web` | Nginx 托管前端 `dist`、反代 `/api` 到 `backend:8080`、history fallback | 宿主机 `80:80`（`WEB_PORT` 默认 80） |

建议服务器至少 2 GB 内存。后端镜像为两阶段构建，运行阶段只保留 jar 和 JRE；MySQL、后端、前端内存上限分别为 768 MB、768 MB、128 MB。

### 1. 准备环境变量

仓库只提供占位示例，不保存真实密码或密钥：

```powershell
Copy-Item .env.example .env
notepad .env
```

至少替换 `MYSQL_PASSWORD`、`MYSQL_ROOT_PASSWORD`、`JWT_SECRET`。数据库密码和 JWT 密钥未注入时后端会启动失败或拒绝签发令牌；`JWT_SECRET` 必须不少于 32 字节。未配置 `AI_API_KEY` 时后端会记录明确警告，布布导诊助手不可用，但其他医疗业务正常启动。

`.env.example` 包含：

- `MYSQL_USER`、`MYSQL_PASSWORD`、`MYSQL_ROOT_PASSWORD`
- `WEB_PORT`（生产保持 80；仅本机端口冲突测试时临时改值）
- `JWT_SECRET`、`JWT_EXPIRE_HOURS`
- `AI_ENABLED`、`AI_API_KEY`、`AI_BASE_URL`、`AI_MODEL`
- `CLINIC_REGISTRATION_PAYMENT_MINUTES`
- `CLINIC_FORCE_PASSWORD_CHANGE`（默认 `true`，演示豁免可设为 `false`）

### 2. 构建并启动

```powershell
docker compose config
docker compose up -d --build
docker compose ps
```

首次创建空数据卷时，MySQL 会严格按以下顺序执行现有迁移：

`m1` → `m2` → … → `m16` → `m19` → `m20` → `m21` → `m22` → `m23` → `m24` → `m25` → `m26` → `m27` → `m28` → `m29` → `m30_admin_user_provisioning` → `m30_schedule_allday` → `m31_account_unique_keys` → `m32_medicine_seed_expansion` → `m33_role_permission_self_heal` → `m34_fee_integrity_and_demo_expansion` → `m35_prescription_exam_integrity` → `m36_patient_portal_consistency` → `m37_hospital_demo_identity` → `m38_hospital_name` → `m39_service_hours_wording`

其中 `m17`、`m18` 在当前仓库不存在；两个 `m30` 脚本相互独立，按 `m30_admin_user_provisioning` → `m30_schedule_allday` 顺序执行即可。`m30_*` 命名已冻结，不再新增 `m30` 前缀脚本，后续迁移从 `m31` 起命名。挂载到 `docker-entrypoint-initdb.d` 的文件以 `01`–`40` 数字前缀排序，且必须与 `start-clinic.ps1`、下方「初始化顺序」完全一致；不能改成直接挂载整个 `sql` 目录，否则会按字典序执行 `m10` 早于 `m2`。

中文导入链路固定为 UTF-8：`deploy/mysql/utf8mb4.cnf` 为容器内 `mysql` 客户端设置 `utf8mb4`，Compose 为 `mysqld` 设置 `utf8mb4`、`utf8mb4_general_ci` 并关闭客户端字符集协商；后端 JDBC 使用 `characterEncoding=UTF-8&connectionCollation=utf8mb4_general_ci`；`sql/*.sql` 均以无 BOM 的 UTF-8 保存。空库初始化时官方 MySQL entrypoint 会按 UTF-8 依次导入这些文件。

验证代理与页面：

```powershell
curl.exe -fsS http://localhost/api/ai/health
Invoke-WebRequest http://localhost/ -UseBasicParsing | Select-Object StatusCode
```

空库初始化完成后，种子账号 `doctor1` 与 `13900000002` 可直接登录；演示密码由 SQL 种子中的统一 BCrypt 哈希确定，当前为 `123456`。生产演示前应修改演示密码。

### 3. 华为云部署注意事项

- 安全组只开放 `22/80/443`。不要开放 3306、8080；Compose 也没有映射这两个端口。
- 中国大陆境内域名通过 80/443 对外提供网页服务前，需要完成 ICP 备案。
- 2 GB 云服务器建议配置 1–2 GB swap，并确认没有额外启动重型服务；应用侧已限制后端堆上限 512 MB 和三容器内存总量。
- 当前 Compose 只发布 `80:80`。需要 HTTPS 时，推荐在华为云 ELB/WAF 或宿主机反向代理终止 TLS 后转发到 80，不要把后端或 MySQL 直接暴露到公网。

### 4. 备份、恢复与升级迁移

备份数据库：

```powershell
docker compose exec -T mysql sh -c 'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysqldump -uroot --single-transaction --routines --triggers clinic' > backup-clinic.sql
```

恢复数据库前先停止后端写入：

```powershell
docker compose stop backend web
docker compose exec -T mysql sh -c 'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysql -uroot clinic' < backup-clinic.sql
docker compose up -d backend web
```

MySQL 的 `docker-entrypoint-initdb.d` 只会在**空数据卷首次初始化**时自动执行。已有 `clinic-mysql-data` 卷升级时不会自动运行新 SQL，必须按发布说明顺序手工执行增量脚本，例如：

```powershell
docker compose exec -T mysql sh -c 'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysql -uroot clinic' < sql/mXX_xxx.sql
```

升级流程：

1. 先按上面的命令备份数据库。
2. 阅读新迁移的前置版本，逐个执行尚未应用的 SQL，禁止跳过依赖。
3. 执行 `docker compose build --pull` 和 `docker compose up -d`。
4. 检查 `docker compose ps` 三服务健康状态及 `/api/ai/health`。
5. 如升级失败，保留数据卷和日志，用备份恢复到隔离库排查，不要删除生产卷。

#### 5.0 数据修复与文章封面升级（必须先迁移再启动新后端）

`m27_article_covers.sql` 为 `hospital_announcement` 增加 `cover` 列，`m28_mojibake_fix.sql` 修复历史双重编码中文，`m29_doctor_accounts.sql` 为全部临床医生补齐连续编号账号。新后端会直接读取 `cover` 列；如果数据库只执行到 m26，门户文章接口会因缺少该列返回 500。已部署服务器必须先在旧后端停止状态下按 `m26 → m27 → m28 → m29` 执行迁移，再重建并启动容器：

```bash
cd /path/to/clinic
docker compose stop backend web
docker compose exec -T mysql sh -c 'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysql --default-character-set=utf8mb4 -uroot clinic' < sql/m26_seed_portal_articles.sql
docker compose exec -T mysql sh -c 'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysql --default-character-set=utf8mb4 -uroot clinic' < sql/m27_article_covers.sql
docker compose exec -T mysql sh -c 'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysql --default-character-set=utf8mb4 -uroot clinic' < sql/m28_mojibake_fix.sql
docker compose exec -T mysql sh -c 'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysql --default-character-set=utf8mb4 -uroot clinic' < sql/m29_doctor_accounts.sql
docker compose stop mysql
docker compose build web
docker compose build backend
docker compose up -d mysql
docker compose up -d backend web
docker compose ps
```

2 GB 内存机器务必按上面的顺序先停止 `backend`/`web`，迁移完成后再停止 `mysql`，确认内存释放后依次构建 `web` 和 `backend`。三个脚本均可重复执行，不会重复插入文章、重置绑定或二次损坏中文。

#### 5.2 账号建号与全天时段升级清单（m29 → m30_admin_user_provisioning → m30_schedule_allday → m31_account_unique_keys）

本次升级涉及医生编号账号、管理员建号与强制改密标记、全天 24 时段号源和账号唯一键兜底。**新后端启动前必须按以下顺序跑完全部脚本**，尤其是 `m30_admin_user_provisioning.sql` 会为 `sys_user` 增加 `must_change_password` 列；如果只跑到 m29 就启动新后端，登录查询该列会直接报 500（Unknown column 'must_change_password'），所有账号都无法登录。升级后不要单独重跑 m29：m29 只负责医生编号账号收敛，不负责号源补齐；全天号源由 `m30_schedule_allday.sql` 负责。新版 m29 已移除排班清理，重跑不会删除 m30 生成的全天号源，整理账号请按本清单整套顺序执行。

```bash
cd /path/to/clinic
docker compose stop backend web
docker compose exec -T mysql sh -c 'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysql --default-character-set=utf8mb4 -uroot clinic' < sql/m29_doctor_accounts.sql
docker compose exec -T mysql sh -c 'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysql --default-character-set=utf8mb4 -uroot clinic' < sql/m30_admin_user_provisioning.sql
docker compose exec -T mysql sh -c 'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysql --default-character-set=utf8mb4 -uroot clinic' < sql/m30_schedule_allday.sql
docker compose exec -T mysql sh -c 'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysql --default-character-set=utf8mb4 -uroot clinic' < sql/m31_account_unique_keys.sql
docker compose stop mysql
docker compose build web
docker compose build backend
docker compose up -d mysql
docker compose up -d backend web
docker compose ps
```

- `m29_doctor_accounts.sql`：仅复用本人绑定且角色为医生的账号；误绑非医生账号不改名、不改角色、不自动解绑，汇总到 `M29_DOCTOR_ACCOUNT_SUMMARY` 的 `unresolved` / `binding_conflicts` 供人工处理。脚本不再清理任何 `schedule` 记录。
- `m30_admin_user_provisioning.sql`：新增 `sys_user.must_change_password` 与 `system:user:add` 权限；漏跑会导致新后端登录 500。
- `m30_schedule_allday.sql`：按全天 24 个整点时段补齐未来 14 天号源并同步医院/公告文案；内容与目标一致时不再更新 `update_time`，重复执行无变化。
- `m31_account_unique_keys.sql`：清理历史重复手机号与重复职工绑定后，为 `sys_user.phone`、`employee.user_id` 增加唯一索引，作为并发建号的数据库兜底。
- 以上四个脚本均可重复执行；幂等验证覆盖 `m29`、`m30_admin_user_provisioning`、`m30_schedule_allday`、`m31_account_unique_keys` 连续重复执行后全表无变化。

#### 当前版本升级（m32 → m33 → m34 → m35 → m36 → m37 → m38 → m39）

新后端会读取 `medicine.manufacturer`、`medicine.prescription_type`、`sys_role.customized` 和 `exam_item.result_unit`。已部署服务器升级时必须先停止 `backend`/`web`，按 `m32 → m33 → m34 → m35 → m36 → m37 → m38 → m39` 顺序执行，再重建并启动容器。涉及字段变更的脚本漏跑时，后端会因缺列报错。

```bash
cd /path/to/clinic
docker compose stop backend web
docker compose exec -T mysql sh -c 'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysql --default-character-set=utf8mb4 -uroot clinic' < sql/m32_medicine_seed_expansion.sql
docker compose exec -T mysql sh -c 'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysql --default-character-set=utf8mb4 -uroot clinic' < sql/m33_role_permission_self_heal.sql
docker compose exec -T mysql sh -c 'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysql --default-character-set=utf8mb4 -uroot clinic' < sql/m34_fee_integrity_and_demo_expansion.sql
docker compose exec -T mysql sh -c 'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysql --default-character-set=utf8mb4 -uroot clinic' < sql/m35_prescription_exam_integrity.sql
docker compose exec -T mysql sh -c 'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysql --default-character-set=utf8mb4 -uroot clinic' < sql/m36_patient_portal_consistency.sql
docker compose exec -T mysql sh -c 'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysql --default-character-set=utf8mb4 -uroot clinic' < sql/m37_hospital_demo_identity.sql
docker compose exec -T mysql sh -c 'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysql --default-character-set=utf8mb4 -uroot clinic' < sql/m38_hospital_name.sql
docker compose exec -T mysql sh -c 'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysql --default-character-set=utf8mb4 -uroot clinic' < sql/m39_service_hours_wording.sql
docker compose stop mysql
docker compose build web
docker compose build backend
docker compose up -d mysql
docker compose up -d backend web
docker compose ps
```

- `m32_medicine_seed_expansion.sql` 必须在 m31 后执行：增加厂家、处方药/非处方药字段，以药品编码判重新增 M035–M120 共 86 种；全新基础库从 4 种扩到 90 种，已有 34 种的库扩到 120 种。不更新既有药品价格和库存。
- `m33_role_permission_self_heal.sql` 必须在 m32 后执行：这是“一键修复迁移”。它为 `sys_role` 增加角色级 `customized` 标记并回填历史关联标记，随后补齐缺失角色/权限定义和默认关联；保存过空权限集的人工角色仍保持 `customized=1`，迁移不会覆盖。脚本不删除额外授权，重复执行有效关联数不变。
- `m34_fee_integrity_and_demo_expansion.sql` 必须在 m33 后执行：未来号源统一按职称生成挂号费（主任 20、副主任 15、主治 10、住院 8），仅同步未缴挂号及待缴收费单。固定演示业务号作为批次标记，日期按昨日为锚点滚动覆盖近 30 天，跨日重跑复用原记录；07:30/17:30 非整点演示号源不可预约，并清理孤儿号源、纠正未来完成时间。
- `m35_prescription_exam_integrity.sql` 必须在 m34 后执行：打通 `exam_item.result_unit` 并回填已知检验结果单位；仅纠正未缴处方及未支付收费单，处方金额统一为明细单价快照×数量，已支付/已退款历史不变。`m32` 至 `m35` 均可重复执行。
- `m36_patient_portal_consistency.sql` 必须在 m35 后执行，校正患者数字账号的登录手机号，修复遗留 registrar 悬空角色并清理电子就诊卡消息链接。就诊人联系电话继续由 patient.phone 保存。
- `m37_hospital_demo_identity.sql` 在 m36 后执行，仅替换默认演示机构名称、地址和电话的占位组合，保留后台已维护的机构资料。
- `m38_hospital_name.sql` 在 m37 后执行，将默认演示机构信息统一更正为虚构的「阳光社区卫生服务中心」及对应地址、咨询电话与演示说明；兼容替换 `m10` 占位行和旧版 `m37` 预设行，保留后台已维护的机构资料。已部署服务器升级时需手动执行该脚本，执行后门户显示「阳光社区卫生服务中心」。
- `m39_service_hours_wording.sql` 在 m38 后执行，去除门户 `hospital_info.service_hours` 默认文案中的括号演示字样，统一改为「周一至周日 00:00-24:00 全天开放」，保留后台已维护的服务时间。已部署服务器升级时需手动执行 `m39`（若尚未执行 `m38` 需一并执行）。
- 跨版本升级必须重跑本节列出的原地修订迁移。即使服务器已经执行过旧版 `m33` 或 `m34`，也要按 `m32 → m33 → m34 → m35 → m36 → m37 → m38 → m39` 顺序再次执行，才能回填审计日志中的空权限角色、将演示批次滚动到当前近 30 天并更正门户医院名称与服务时间文案。升级前先停止 backend/web，执行完全部脚本后再重建启动。

仓库根 `.dockerignore` 不再排除 `clinic-web`；后端 `Dockerfile` 只精确 `COPY pom.xml` 和 `src`，因此不会把前端源码带入后端构建阶段。前端使用自己的 `clinic-web/.dockerignore`。

### 5. Nginx 中文编码与服务器更新

仓库 `clinic-web/nginx.conf` 在 `server` 块内显式配置：

```nginx
charset utf-8;
charset_types text/html text/css application/javascript text/javascript application/json image/svg+xml;
```

`index.html` 的 `<meta charset="UTF-8">` 位于 head 前 1024 字节内。`npm run build` 会在 Vite 构建后执行 `scripts/verify-build-encoding.mjs`，检查所有 HTML/JS/CSS/SVG/JSON 为合法 UTF-8、没有替换字符和常见乱码片段，并检查 CSS 引用的本地字体文件不存在缺失。当前项目不包含私用区图标字体，Element Plus 图标使用内联 SVG，页面字体使用系统中文字体栈。

已部署服务器同步本次修复时，必须更新仓库文件并重建 `web` 容器；只重启旧容器不会加载新的 Nginx 配置：

```bash
cd /path/to/clinic
git pull --ff-only
docker compose build web
docker compose up -d --no-deps --force-recreate web
docker compose exec web nginx -t
```

更新后检查响应头：

```bash
curl -sI http://127.0.0.1/ | grep -i '^Content-Type:'
asset=$(curl -s http://127.0.0.1/ | grep -o '/assets/[^"]*\.js' | head -n 1)
curl -sI "http://127.0.0.1${asset}" | grep -i '^Content-Type:'
```

预期首页为 `text/html; charset=utf-8`，JS 为 `application/javascript; charset=utf-8`。完成后在浏览器按 `Ctrl+F5` 硬刷新，确保旧的 `index.html` 或长缓存资产被替换。

## 本地开发启动

本地直跑 `jar` 时，数据源密码依次读取 `SPRING_DATASOURCE_PASSWORD`、旧变量 `MYSQL_PASSWORD`，都未设置时使用仅供本地开发的默认值 `123456`。生产环境和 Docker Compose 仍强制显式注入，不依赖该默认值。JWT 在本地默认使用仅供开发的 `local-dev-only-change-me-32chars-min`，无需额外配置即可启动：

```powershell
$env:MYSQL_PASSWORD = "<本机 MySQL 密码>"
.\start-clinic.ps1 -MysqlUser root
```

本地直接运行 `java -jar` 时，如本机 MySQL 密码就是开发默认值 `123456`，可以完全不设置数据库环境变量。

JWT 规则：未设置 `JWT_SECRET` 且显式启用 `local` profile 时静默使用开发默认值；没有 active profile，或启用 `prod` 等非本地 profile，仍使用开发默认值时会输出醒目的 `[SECURITY WARNING]`。生产环境及 Docker Compose 必须注入不少于 32 字节的 `JWT_SECRET`。

本地环境变量清单：

| 环境变量 | 用途 | 本地默认/说明 |
|---|---|---|
| `SPRING_PROFILES_ACTIVE` | Spring profile | 空；设为 `local` 才属于显式本地开发 |
| `SPRING_DATASOURCE_URL` | JDBC 地址 | 本机 `clinic` 数据库 |
| `SPRING_DATASOURCE_USERNAME` | 数据库用户 | `root` |
| `SPRING_DATASOURCE_PASSWORD` | 数据源密码 | 未设置时兼容 `MYSQL_PASSWORD`，再缺省为 `123456` |
| `MYSQL_PASSWORD` | `start-clinic.ps1` 密码；也是数据源旧变量名 | 直接运行 jar 时可作为 `SPRING_DATASOURCE_PASSWORD` 的兼容值 |
| `MYSQL_USER` | `start-clinic.ps1` 数据库用户 | `root` |
| `MYSQL_ROOT_PASSWORD` | 本地 Compose 的 MySQL root 密码 | 使用 Compose 时必须设置 |
| `WEB_PORT` | 本地 Compose 前端映射端口 | 默认 `80` |
| `JWT_SECRET` | JWT 签名密钥 | 本地开发默认值；生产不少于 32 字节 |
| `JWT_EXPIRE_HOURS` | 登录令牌有效期 | `12` |
| `CLINIC_REGISTRATION_PAYMENT_MINUTES` | 未缴挂号保留时限 | `30` |
| `CLINIC_FORCE_PASSWORD_CHANGE` | 管理员新建账号首次登录是否强制改密（演示豁免可设为 `false`） | `true` |
| `AI_ENABLED` | 是否启用布布导诊助手 | `true` |
| `AI_BASE_URL` | AI 服务地址 | `https://api.deepseek.com` |
| `AI_API_KEY` | AI 服务密钥 | 空；未配置时明确告警但不阻断医疗业务 |
| `AI_MODEL` | AI 模型名 | `deepseek-flash` |

只初始化数据库、不启动应用：

```powershell
.\start-clinic.ps1 -MysqlUser root -InitDbOnly
```

脚本会依次执行现有迁移，Maven 打包，然后启动后端 `http://localhost:8080` 和前端 `http://localhost:5173`。迁移执行遇到错误时会立即停止；修复 SQL 后可从失败文件重跑，已成功执行的幂等脚本可安全重复执行。也可手动启动后端：

```powershell
$env:SPRING_DATASOURCE_PASSWORD = "<本机 MySQL 密码>"
.\mvnw.cmd -DskipTests package
java -jar target\clinic-1.0.0.jar
```

## 演示账号

除检验师外，默认密码均为 `123456`：

| 角色 | 账号 |
|---|---|
| 管理员 | `admin` |
| 医生 | `doctor1` 至 `doctor41` |
| 药师 | `pharmacist` |
| 挂号收费员（收费与挂号合并） | `cashier` |
| 第二挂号收费员（退费复核） | `cashier2` |
| 检验检查医生 | `examiner` |
| 原患者主演示账号 | `13900000001` |
| 扩充患者账号 | `13900000002` 至 `13900000010`（用户名即登录手机号） |

现场挂号、退号、待签到和收费/退费已经合并到 `cashier`。独立 `registrar` 角色与演示账号已下线，不再提供第二个挂号员登录入口；历史挂号员用户会保留密码并迁移为挂号收费员。

正价挂号创建后只保留 **30 分钟缴费时限**，未缴时 `valid_until` 为空，不进入医生有效排队、不计爽约、不发爽约提醒，也不能改期。缴费成功后才激活“号源日 + 6 天 23:59:59”；超时进入独立的“超时已取消”状态并释放号源。0 元挂号即时生效；医生安排的正价复诊同样走 30 分钟缴费时限。时限可用 `CLINIC_REGISTRATION_PAYMENT_MINUTES` 调整。

同一收费单要求四眼退费：原收费操作人不能审核自己的收费单，由另一名挂号收费员（演示可用 `cashier2`）办理。

`m29_doctor_accounts.sql` 已将全部 41 名在职临床医生统一编号为 `doctor1`–`doctor41`，工号同步重排为同号的 `D001`–`D041`，无编号的 `doctor` 用户名不再保留。原 `doctor` 账号绑定王建国，现登录名为 `doctor4`、工号 `D004`；改名和重排工号均不改 `sys_user.id`、密码、绑定关系或历史审计引用。新增账号默认密码为 `123456`，数据库只保存复用的 BCrypt 哈希。

医生可使用编号账号登录，也可使用唯一医生姓名登录；存在同名医生时系统会提示改用编号账号，非医生姓名不能作为登录账号，已离职或停用的医生账号拒绝姓名登录。登录成功与失败都会写入关键操作审计（模块 `AUTH`，动作 `LOGIN_SUCCESS` / `LOGIN_FAILED`），记录实际账号与登录标识类型（编号/姓名/手机号），失败只记原因类别不记密码。

| 登录名 | 工号 | 医生姓名 | 科室 | 职称 |
|---|---|---|---|---|
| `doctor1` | `D001` | 林晓峰 | 全科医疗科 | 副主任医师 |
| `doctor2` | `D002` | 周宁 | 全科医疗科 | 主治医师 |
| `doctor3` | `D003` | 陈雪 | 全科医疗科 | 住院医师 |
| `doctor4` | `D004` | 王建国 | 内科 | 主任医师 |
| `doctor5` | `D005` | 吴强 | 内科 | 主任医师 |
| `doctor6` | `D006` | 赵敏 | 外科 | 副主任医师 |
| `doctor7` | `D007` | 高远 | 外科 | 住院医师 |
| `doctor8` | `D008` | 何志明 | 儿科 | 副主任医师 |
| `doctor9` | `D009` | 孙丽 | 儿科 | 主治医师 |
| `doctor10` | `D010` | 许静 | 妇科 | 副主任医师 |
| `doctor11` | `D011` | 罗文涛 | 妇科 | 主治医师 |
| `doctor12` | `D012` | 沈安 | 中医科 | 主任医师 |
| `doctor13` | `D013` | 苏婉清 | 中医科 | 主治医师 |
| `doctor14` | `D014` | 莫雅静 | 口腔科 | 副主任医师 |
| `doctor15` | `D015` | 顾明 | 口腔科 | 主治医师 |
| `doctor16` | `D016` | 陆青 | 康复科 | 主治医师 |
| `doctor17` | `D017` | 程远 | 康复科 | 主治医师 |
| `doctor18` | `D018` | 郑海峰 | 心血管内科 | 主任医师 |
| `doctor19` | `D019` | 宋佳宁 | 心血管内科 | 主治医师 |
| `doctor20` | `D020` | 何静怡 | 呼吸内科 | 副主任医师 |
| `doctor21` | `D021` | 韩博 | 呼吸内科 | 住院医师 |
| `doctor22` | `D022` | 赵志远 | 消化内科 | 主任医师 |
| `doctor23` | `D023` | 罗欣 | 消化内科 | 主治医师 |
| `doctor24` | `D024` | 顾晓岚 | 内分泌科 | 副主任医师 |
| `doctor25` | `D025` | 邵明哲 | 内分泌科 | 主治医师 |
| `doctor26` | `D026` | 陆明远 | 神经内科 | 主任医师 |
| `doctor27` | `D027` | 唐雨晴 | 神经内科 | 主治医师 |
| `doctor28` | `D028` | 程建国 | 骨科 | 主任医师 |
| `doctor29` | `D029` | 梁思雨 | 骨科 | 住院医师 |
| `doctor30` | `D030` | 沈雅琴 | 皮肤科 | 副主任医师 |
| `doctor31` | `D031` | 温子健 | 皮肤科 | 主治医师 |
| `doctor32` | `D032` | 蒋文静 | 眼科 | 副主任医师 |
| `doctor33` | `D033` | 方启明 | 眼科 | 主治医师 |
| `doctor34` | `D034` | 邱志刚 | 耳鼻喉科 | 主任医师 |
| `doctor35` | `D035` | 梁舒雅 | 耳鼻喉科 | 主治医师 |
| `doctor36` | `D036` | 彭涛 | 泌尿外科 | 副主任医师 |
| `doctor37` | `D037` | 罗雪 | 泌尿外科 | 住院医师 |
| `doctor38` | `D038` | 唐晓宁 | 心理科 | 副主任医师 |
| `doctor39` | `D039` | 冯嘉树 | 心理科 | 主治医师 |
| `doctor40` | `D040` | 林蕙 | 预防保健科 | 主任医师 |
| `doctor41` | `D041` | 邓凯文 | 预防保健科 | 主治医师 |

编号规则：按 `department.sort_no`、职称从高到低（主任医师、副主任医师、主治医师、住院医师）、`employee.id` 顺序一一对应。`m29` 会对无账号医生补建账号，并按最终编号同步重排登录名与工号；`doctorN` 固定对应 `DNNN`，重复执行不改已有密码或绑定。

扩充患者账号最终为 `13900000001`–`13900000010`：原 `13900000001` 保留原账号和数据；`13900000002` 张桂兰、`13900000003` 周建华、`13900000004` 王晓梅、`13900000005` 李志强、`13900000006` 陈雨桐、`13900000007` 赵婉清（儿童家长）、`13900000008` 林可欣、`13900000009` 黄国平、`13900000010` 刘秀英。迁移会把旧 `patientN` 登录名改为对应手机号并保留绑定档案、过敏史和历史数据；系统不再有 `patientN` 用户名。`13900000002`、`13900000003`、`13900000009` 预置历史完成就诊、归档病历和已出报告，其余 6 个新增账号无业务数据。

## 数据库

- 当前共 37 张表，包含 M16 的完成就诊留痕表；不创建 AI 表。
- 初始化顺序（与 `docker-compose.yml`、`start-clinic.ps1` 次序一致）：`sql/m1_schema.sql`、`sql/m2_schema.sql`、`sql/m3_schema.sql`、`sql/m4_schema.sql`、`sql/m5_schema.sql`、`sql/m6_schema.sql`、`sql/m7_patient_schema.sql`、`sql/m8_operations_schema.sql`、`sql/m9_refund_review_schema.sql`、`sql/m10_hospital_content_schema.sql`、`sql/m11_schema.sql`、`sql/m12_seed_enrich.sql`、`sql/m13_huayitong.sql`、`sql/m14_fix.sql`、`sql/m15_ai.sql`、`sql/m16_visit_decoupling.sql`、`sql/m19_role_permissions.sql`、`sql/m20_review_fixes.sql`、`sql/m21_appointment_validity.sql`、`sql/m22_p2_integrity.sql`、`sql/m23_seed_departments_doctors.sql`、`sql/m24_merge_registrar_cashier.sql`、`sql/m25_payment_policy_and_accounts.sql`、`sql/m26_seed_portal_articles.sql`、`sql/m27_article_covers.sql`、`sql/m28_mojibake_fix.sql`、`sql/m29_doctor_accounts.sql`、`sql/m30_admin_user_provisioning.sql`、`sql/m30_schedule_allday.sql`、`sql/m31_account_unique_keys.sql`、`sql/m32_medicine_seed_expansion.sql`、`sql/m33_role_permission_self_heal.sql`、`sql/m34_fee_integrity_and_demo_expansion.sql`、`sql/m35_prescription_exam_integrity.sql`、`sql/m36_patient_portal_consistency.sql`、`sql/m37_hospital_demo_identity.sql`、`sql/m38_hospital_name.sql`、`sql/m39_service_hours_wording.sql`。
- `m11_schema.sql` 包含权限、病历、检查、支付流水、发药明细、历史回填与相对日期演示数据。
- `m12_seed_enrich.sql` 可重复执行，扩充科室、12 名医生、27 个检查项目；基础数据使用只补缺写入，排班种子只负责 `D001–D012` 并用审计标记只补一次，不覆盖人工修改或复活已删除记录。
- `m13_huayitong.sql` 可重复执行，增加就诊人、候诊、消息、预约、评价、症状自查、自助开单、在线复诊和健康档案所需数据。
- `m14_fix.sql` 可重复执行，为旧库中尚未关联员工档案的演示账号补齐绑定，不覆盖已有关系。
- `m16_visit_decoupling.sql` 可重复执行，解除“每挂号一张处方”的唯一约束，增加复诊来源、报告查看和完成就诊留痕，并将历史就诊状态 `3/8` 映射为 `2（接诊中）`。
- `m19_role_permissions.sql` 可重复执行，移除管理员的临床、检查、药房和收费权限，将现场挂号拆分为 `registrar` 角色；管理员患者档案、病历与处方均保持只读。
- `m20_review_fixes.sql` 可重复执行，是消息幂等结构的归属迁移：它创建 `notification.dedupe_key` 和 `uk_notification_dedupe`，并升级复诊有效唯一约束；同时回填历史报告已看时间。
- `m21_appointment_validity.sql` 必须晚于 `m16 → m19 → m20`。它增加有效期与改期次数、释放过期号源、关停未缴收费单，并为存量已缴过期挂号补退款流水和对账记录。爽约提醒使用固定键 `NO_SHOW_REMIND:<挂号ID>`，但列和唯一索引由 m20 创建，不能把 m21 当成独立初始化脚本。
- `m22_p2_integrity.sql` 必须晚于 m20/m21：重建包含旧状态 `3/8` 的复诊防重生成列，保留首条关联并解除历史重复关联，同时回填旧通知缺失的 `patient_id`。
- `m23_seed_departments_doctors.sql` 必须晚于 m22，可重复执行：按现有 8 个临床科室扩充到 20 个、医技 3 个排到 21–23；按 `emp_no` 只补缺新增 D013–D041 共 29 名医生，最终 41 名；按 username 幂等创建编号医生和患者账号，不重置已有密码、不覆盖已绑定关系或人工调整、不复活软删除科室医生，并为新医生预置未来 14 天错峰排班及 3 名患者的历史就诊数据。重跑还会清理未被挂号引用的未来孤儿排班。
- `m24_merge_registrar_cashier.sql` 必须晚于 m23，可重复执行：把挂号、退号、签到与收费退费全部并入 `cashier`，原挂号员用户保留密码并转为挂号收费员，软删除独立挂号员演示账号，最后删除 `registrar` 角色。
- `m25_payment_policy_and_accounts.sql` 必须晚于 m24：增加未缴挂号 `payment_deadline`，取消超时未缴并释放号源；把患者登录名收敛为 `13900000001`–`13900000010`；一次性清理新医生膨胀的未来排班并对齐历史过敏快照；增加 `cashier2` 用于四眼退费并统一角色名为“挂号收费员”。
- `m26_seed_portal_articles.sql` 必须晚于 m25，可重复执行：写入“就医服务 / 门诊公告 / 便民服务”三类九条服务动态原文，发布时间在最近 30 天内错开，唯一置顶为“门诊时间说明”。
- `m27_article_covers.sql` 必须晚于 m26，可重复执行：为 `hospital_announcement` 增加 `cover` 字段，按标题/主题回填九条专属封面、原有公告及科普封面，不新增文章；其他没有封面的存量文章按分类默认图池与文章 ID 轮换补全。
- `m28_mojibake_fix.sql` 必须晚于 m27，可重复执行：先输出所有可逆双重编码行的修复前后预览，再只在“UTF-8 双重编码特征 + latin1 无损往返 + 反解结果为汉字”同时成立时更新；对 `m2/m11` 中按 ID 固定的科室、员工、患者、药品种子，仅在字段仍含乱码或替换符时回填规范中文。
- `m30_admin_user_provisioning.sql` 必须晚于 m29，可重复执行：为 `sys_user` 增加 `must_change_password` 与手机号索引，新增 `system:user:add` 权限并仅授予 `admin` 角色。新后端启动前必须执行，否则登录查询 `must_change_password` 列会返回 500。
- `m30_schedule_allday.sql` 必须晚于 m29，可重复执行：把排班号源改为全天 24 个整点时段（00:00-01:00 … 23:00-24:00），为未来 14 天补齐缺失时段；已有号源与已挂号记录不动、不重复生成，今天已经结束的时段不补（当前小时时段照常补齐）。同时把医院信息与「门诊时间说明」等公告文案改为全天可挂号，幂等更新不重复发文。
- `m31_account_unique_keys.sql` 必须晚于 `m30_schedule_allday.sql`，可重复执行：先把历史演示账号重复手机号规范为独立值并清理其余重复非空手机号与重复 `employee.user_id`，再幂等添加 `uk_sys_user_phone`、`uk_employee_user_id` 唯一索引，用于并发建号唯一键兜底。`m30_*` 命名已冻结，后续迁移从 `m31` 起命名。
- `m32_medicine_seed_expansion.sql` 必须晚于 m31，可重复执行：增加 `medicine.manufacturer`、`medicine.prescription_type`，按药品编码补齐 M035–M120 及对应批次；不覆盖现有 34 种药品的价格和库存，重复执行数量不变。
- `m33_role_permission_self_heal.sql` 必须晚于 m32，可重复执行：增加 `sys_role.customized`，恢复未人工调整角色的缺失/软删除默认关联，并补齐缺失的角色/权限种子行。
- `m34_fee_integrity_and_demo_expansion.sql` 必须晚于 m33，可重复执行：整理职称挂号费和未缴金额；补充以昨日滚动锚定、固定业务批次判重的 50 名演示患者、60 条完成就诊/缴费及 60 条药品消耗流水，非整点演示号源不可预约。
- `m35_prescription_exam_integrity.sql` 必须晚于 m34，可重复执行：增加 `exam_item.result_unit`，回填已知检验结果单位，统一未缴处方/收费单金额为单价快照乘数量。
- `m29_doctor_accounts.sql` 必须晚于 m28，可重复执行：按科室 `sort_no`、职称高低、`employee.id` 将 41 名在职临床医生统一映射为 `doctor1`–`doctor41` 与同号工号 `D001`–`D041`；登录名和工号都先置临时值规避唯一键冲突，原 `doctor` 账号和既有编号账号保留 `sys_user.id`、密码、绑定及历史引用；仅复用本人绑定且角色为医生的账号，误绑非医生账号不改名、不改角色也不自动解绑并计入 `unresolved` / `binding_conflicts`；缺失账号使用统一 BCrypt 哈希补建，并同步姓名、手机号和医生角色；脚本不触碰 `schedule`，重跑不会删除全天号源。

### 迁移缺失后果

- 只跑 m21 而未跑 m20：应用读取队列或“我的挂号”时，爽约提醒会因缺少 `notification.dedupe_key` 被单独回滚并记录一条明确 ERROR，读取本身不再被拖垮；修复后重跑 m20 → m21 → m22 即可补齐。若连 m16/m19 的基础表或角色权限结构都不存在，m21 会直接失败。
- 只跑 m20 而未跑 m22：新环境的复诊唯一约束仍靠 m20 的表达式；旧环境若数据库里保留了状态 3/8，唯一约束升级和旧通知回填不会完成。上线时必须执行到 m22。
- 只跑到 m27 而未跑 m28：新写入数据和全新建库不受影响，但旧库里已经双重编码的科室、医生、患者、药品等中文仍会乱码；补跑 m28 即可，脚本可安全重复执行。
- 只跑到 m28 而未跑 m29：41 名医生仍只有 23 个账号，约一半医生无法登录接诊，且既有工号与最终连续编号不一致；补跑 m29 会为缺失医生补号，并完成登录名与工号的同步重排。
- 只跑到 m31 而未跑 m32：新后端读取药品厂家、处方属性时会因缺列返回 500；补跑 m32 即可，既有药品价格和库存不会变化。
- 只跑到 m32 而未跑 m33：新后端读取角色时会因 `sys_role.customized` 缺列失败；补跑 m33。漏跑 m34/m35 会保留旧演示日期/未缴金额或缺少 `exam_item.result_unit`，启动新后端前须依次补跑 m34 → m35。

## 验证

```powershell
$env:SPRING_DATASOURCE_PASSWORD = "<本机 MySQL 密码>"
.\mvnw.cmd test
cd clinic-web
npm run build
```

容器部署验证：

```powershell
docker compose --env-file .env.example config
docker compose --env-file .env.example up -d --build
docker compose --env-file .env.example ps
```

## 布布导诊助手配置

布布导诊助手只从环境变量读取服务地址和凭据，不把 API Key 写入配置文件、数据库、前端或接口响应：

| 环境变量 | 作用 | 默认值 |
|---|---|---|
| `AI_ENABLED` | 是否启用布布导诊助手 | `true` |
| `AI_BASE_URL` | OpenAI-compatible 服务地址 | `https://api.deepseek.com` |
| `AI_API_KEY` | 服务凭据；为空时启动日志明确告警，AI 页面显示未配置且其他功能不受影响 | 空 |
| `AI_MODEL` | 模型名称 | `deepseek-flash` |

`timeout-seconds` 默认 60 秒，`max-history-messages` 默认 20 条，配置位于
`src/main/resources/application.yml` 的 `ai` 节点。`GET /api/ai/health` 只返回启用状态、
模型名和 `keyConfigured` 布尔值。

`tools/ai-mock-server.mjs` 是本地协议验收用 mock，不是生产模型；它只在显式设置
`AI_BASE_URL` 指向本机 mock 并注入临时测试凭据时使用。
