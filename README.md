# 社区医院门诊系统

Spring Boot 3 + MyBatis-Plus + MySQL + Vue 3 + Element Plus。

## 一键启动

### 1. 初始化 MySQL

已有 MySQL 时，按顺序执行迁移；`m11_schema.sql` 可重复执行，并会生成相对日期的演示排班和挂号：

```powershell
.\start-clinic.ps1 -MysqlUser root -MysqlPassword 123456 -InitDbOnly
```

或使用 Docker 启动 MySQL：

```powershell
docker compose up -d mysql
```

Compose 会按顺序挂载 `sql/m1_schema.sql` 至 `sql/m20_review_fixes.sql`，并追加 `sql/m21_appointment_validity.sql`。若已经存在 `clinic` 数据库和卷，需要手工执行尚未应用的增量迁移。

迁移执行遇到错误时，`start-clinic.ps1` 会立即停止后续脚本和应用启动。终端会明确显示失败的 `sql/文件名`，其上方的 MySQL 报错会指出出错行；修复该 SQL 后从失败文件重新执行即可，前面已成功执行的脚本可安全重跑。

### 2. 启动后端和前端

```powershell
.\start-clinic.ps1 -MysqlUser root -MysqlPassword 123456
```

脚本会依次执行 `m1`–`m16`、`m19`、`m20`、`m21`，Maven 打包，然后启动后端 `http://localhost:8080` 和前端 `http://localhost:5173`。也可分开运行：

```powershell
.\mvnw.cmd -DskipTests package
java -jar target\clinic-1.0.0.jar
cd clinic-web
npm install
npm run dev
```

## 演示账号

除检验师外，默认密码均为 `123456`：

| 角色 | 账号 |
|---|---|
| 管理员 | `admin` |
| 医生 | `doctor` |
| 药师 | `pharmacist` |
| 收费员 | `cashier` |
| 挂号员 | `registrar` |
| 检验检查医生 | `examiner` |
| 患者 | `13900000001` |
| 新增医生演示账号 | `doc04` 至 `doc12` |

## 数据库

- 当前共 37 张表，包含 M16 的完成就诊留痕表；不创建 AI 表。
- 初始化顺序：`sql/m1_schema.sql` 至 `sql/m11_schema.sql`，再执行 `sql/m12_seed_enrich.sql`、`sql/m13_huayitong.sql`、`sql/m14_fix.sql`、`sql/m15_ai.sql`、`sql/m16_visit_decoupling.sql`、`sql/m19_role_permissions.sql` 与 `sql/m20_review_fixes.sql`。
- `m11_schema.sql` 包含权限、病历、检查、支付流水、发药明细、历史回填与相对日期演示数据。
- `m12_seed_enrich.sql` 可重复执行，扩充科室、12 名医生、27 个检查项目和未来 7 天轮转排班。
- `m13_huayitong.sql` 可重复执行，增加就诊人、候诊、消息、预约、评价、症状自查、自助开单、在线复诊、健康档案和适老服务所需数据。
- `m14_fix.sql` 可重复执行，为旧库中尚未关联员工档案的演示账号补齐绑定，不覆盖已有关系。
- `m16_visit_decoupling.sql` 可重复执行，解除“每挂号一张处方”的唯一约束，增加复诊来源、报告查看和完成就诊留痕，并将历史就诊状态 `3/8` 映射为 `2（接诊中）`。
- `m19_role_permissions.sql` 可重复执行，移除管理员的临床、检查、药房和收费权限，将现场挂号拆分为 `registrar` 角色；管理员患者档案、病历与处方均保持只读。
- `m20_review_fixes.sql` 可重复执行，将复诊防重改为仅约束有效挂号，回填历史报告已看时间，并将消息幂等键升级为支持同日提醒与就诊人过滤的结构。
- `m21_appointment_validity.sql` 可重复执行，增加挂号有效期与改期次数、回填存量挂号、独立处理过期状态与审计，并释放过期挂号占用。

## 验证

```powershell
.\mvnw.cmd test
cd clinic-web
npm run build
```

安全整改仍按独立计划执行，本轮不将其标记为已完成。

## AI 健康助手配置

AI 助手只从环境变量读取服务地址和凭据，不把 API Key 写入配置文件、数据库、前端或接口响应：

| 环境变量 | 作用 | 默认值 |
|---|---|---|
| `AI_ENABLED` | 是否启用 AI 助手 | `true` |
| `AI_BASE_URL` | OpenAI-compatible 服务地址 | `https://api.deepseek.com` |
| `AI_API_KEY` | 服务凭据；为空时 AI 页面显示未配置且其他功能不受影响 | 空 |
| `AI_MODEL` | 模型名称 | `deepseek-flash` |

`timeout-seconds` 默认 60 秒，`max-history-messages` 默认 20 条，配置位于
`src/main/resources/application.yml` 的 `ai` 节点。`GET /api/ai/health` 只返回启用状态、
模型名和 `keyConfigured` 布尔值。

`tools/ai-mock-server.mjs` 是本地协议验收用 mock，不是生产模型；它只在显式设置
`AI_BASE_URL` 指向本机 mock 并注入临时测试凭据时使用。
