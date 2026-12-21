# Product

<!-- impeccable:product-schema 1 -->

## Platform

web

## Users

- 未登录的社区居民与患者：在手机或桌面浏览器查看医院信息、临床科室、医生团队和健康科普，再决定登录预约或注册患者账号。
- 已登录患者：从入口直接进入患者首页，办理挂号、报告、病历、缴费和 AI 健康助手。
- 已登录职工：从入口直接进入对应工作台，继续挂号收费、接诊、检查、药房、管理或审计工作。

## Product Purpose

为社区医院提供真实、可访问的公开门面，让未登录访客先了解医院、科室、医生和健康内容，再进入受保护的医疗服务；同时让已登录用户从 `/` 按角色直接到达工作首页。成功标准是公开内容读取不需登录、受保护写操作和个人数据仍被拒绝、移动端与适老用户能清楚完成下一步。

## Positioning

门户直接复用医院现有数据库中的医院资料、20 个临床科室、在职医生和科普文章，不另建内容库、不生成演示假数据；公开只读入口与患者/职工业务系统保持同一身份体系。

## Operating Context

- 公开入口：患者预约挂号、检查报告、我的病历、AI 健康助手等受保护功能统一经登录后回跳。
- 日常使用设备：桌面多列浏览与移动端单列浏览。
- 现有产品事实来自 `hospital_info`、`department`、`employee`、`hospital_announcement`，以及现有医院插画、科普插画、空状态插画和蓝白界面。
- 当前代码库没有 `DESIGN.md`；门户与登录、注册继续继承已有蓝白视觉系统，不创建独立品牌世界。

## Capabilities and Constraints

- `/` 未登录显示公开门户；已登录访问时按角色跳转患者首页或职工工作台。
- `/login` 与 `/register` 保留现有路径、接口、字段和校验规则。
- 公开 API 只允许精确的只读 GET 路径；任何写操作和 `/api/patient/**` 个人数据仍需认证。
- 公开数据不返回患者隐私、职工手机号、工号、账号 ID 等内部字段。
- 数据为空时使用现有空状态插画，不白屏、不编造内容。
- 注册页必须复用登录页的布局和视觉骨架，不改变注册接口或业务逻辑。

## Brand Commitments

- 保持现有蓝白医疗界面语言和圆角、阴影、表单、按钮、字体层级。
- 使用现有 `hospital.webp` 与空状态等插画资产，不伪造医院照片或个人头像。

## Evidence on Hand

- 医院资料与公告：`sql/m10_hospital_content_schema.sql`
- 科普文章：`sql/m13_huayitong.sql`
- 科室与医生：`sql/m12_seed_enrich.sql`、`sql/m23_seed_departments_doctors.sql`
- 视觉资产：`clinic-web/src/assets/illustrations/`、`clinic-web/src/assets/images/`
- 现有患者医院页与科普页：`clinic-web/src/views/patient/hospital.vue`、`clinic-web/src/views/patient/article.vue`

## Product Principles

1. 先公开真实医院信息，再进入个人医疗服务。
2. 身份边界由后端白名单和归属校验保证，不依赖前端隐藏。
3. 门户、登录和注册使用同一视觉与交互语言。
4. 所有内容来自现有数据，缺失时明确呈现空状态。
5. 桌面、移动端和适老字号规则同等可用。

## Accessibility & Inclusion

- 保持现有适老模式字号规则。
- 导航、筛选、卡片和表单支持键盘焦点，移动端导航可折叠。
- 正文、辅助文字、按钮和错误提示保持清晰对比度。
