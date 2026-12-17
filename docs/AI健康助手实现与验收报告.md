# clinic AI 健康助手实现与验收报告

> 日期：2026-12-17  
> 范围：配置、M15 数据、流式对话、Function Calling、患者隔离、限流、前端聊天与未配置降级

## 一、实现结果

当前数据库共 **38 张表**，源码共 **178 个 Controller 接口映射**。本轮新增：

- 2 张表：`ai_conversation`、`ai_message`。
- 5 个 AI 接口：
  - `GET /api/ai/health`
  - `POST /api/ai/chat`
  - `GET /api/ai/conversations`
  - `GET /api/ai/conversations/{id}/messages`
  - `DELETE /api/ai/conversations/{id}`
- 1 个独立聊天页：`/patient/ai`。
- 6 个后端执行的患者数据工具。

`sql/m15_ai.sql` 已在 MySQL 8.0.33 连续执行两次成功，并加入 `start-clinic.ps1`、
`docker-compose.yml` 和 README 初始化顺序。

## 二、配置与凭据

`application.yml` 新增：

| 配置 | 环境变量 | 默认值 |
|---|---|---|
| `ai.enabled` | `AI_ENABLED` | `true` |
| `ai.base-url` | `AI_BASE_URL` | `https://api.deepseek.com` |
| `ai.api-key` | `AI_API_KEY` | 空 |
| `ai.model` | `AI_MODEL` | `deepseek-chat` |
| `ai.timeout-seconds` | 无 | `60` |
| `ai.max-history-messages` | 无 | `20` |

安全验证：

- API Key 只通过进程环境注入 `AiProperties`，没有写入 SQL、前端、Git 文件或测试报告。
- `/api/ai/health` 仅返回 `enabled/model/keyConfigured/configured` 布尔和模型信息，没有 Key 内容或掩码片段。
- AI 代码没有 Logger 输出 Key、请求头、完整对话或上游错误正文。
- 上游 401、429、5xx、网络失败和响应中断均转换为固定友好文案。
- 前端不收到上游 Base URL、Authorization 或原始错误。

未配置与关闭状态实测：

- `AI_API_KEY` 为空、`AI_ENABLED=true`：后端正常启动；健康接口返回
  `keyConfigured=false`；聊天接口返回 409“AI 助手未配置，请联系管理员”。
- `AI_ENABLED=false`：健康接口返回 `enabled=false,keyConfigured=false,configured=false`；
  聊天接口同样返回未配置提示。
- 未配置期间患者摘要接口仍返回成功，首页四个常用入口正常显示。
- 聊天页展示“AI 助手尚未配置”说明卡、禁用输入框和禁用发送按钮，不白屏。

## 三、流式客户端与落库

`AiClient` 使用 `RestClient` 调用
`{AI_BASE_URL}/chat/completions`，请求 `stream=true`，解析：

- `delta.content`
- `delta.tool_calls` 的名称、ID 和分片参数
- 最终 `usage`

`POST /api/ai/chat` 的 SSE 顺序：

```text
conversationId
tool（可选，可多次）
content（逐段）
done
```

异常时额外发送 `error`，随后发送 `done(success=false)`。

实测事件示例：

```text
event:conversationId
data:{"conversationId":1}

event:tool
data:{"label":"正在查询您的检查报告…","name":"get_my_exam_reports"}

event:content
data:{"delta":"我查到了您"}

event:done
data:{"conversationId":1,"success":true}
```

落库：

- 用户消息在调用模型前保存。
- 每轮工具调用保存 `role=tool`、`tool_name`、截断后的 `tool_result`。
- 最终回答保存为一条完整 assistant 消息。
- Mock 上游返回 `usage.total_tokens=42` 时，assistant 消息的 `tokens` 实测保存为 42。
- 客户端停止后保存已经生成的部分回答，不把未完成回答伪装成完整回答。
- 历史上下文取最近 `max-history-messages` 条 user/assistant 消息；当前会话第二轮能引用上一轮问题。
- `operation_audit_log` 中 AI 操作记录数为 0，对话留痕只在 `ai_conversation/ai_message`。

## 四、医疗边界与提示词

系统提示词固定包含：

- 身份：社区诊所健康助手。
- 不确诊、不开处方、不调整剂量。
- 胸痛、呼吸困难、大出血、意识障碍、抽搐、晕厥等急症立即引导拨打 120 或急诊。
- 涉及调整用药、停药、换药建议复诊咨询医生。
- 只回答健康和本诊所就医问题，无关问题礼貌拒绝。
- 通俗易懂，回答结尾必须包含“以上信息仅供参考，不能替代医生诊断”。
- 科室推荐只能使用固定标记 `[[BOOK:科室名]]`，不得输出任意 HTML 或链接。

服务端还会在模型遗漏时补充免责声明；前端识别固定 BOOK 标记并生成“一键挂号”按钮，其他 Markdown 内容不执行任意 HTML。

## 五、Function Calling 工具

所有工具入参 schema 均不包含 `patientId`。Controller 先用
`PatientAccessService.resolve(当前登录用户, 请求就诊人)` 校验，之后把已解析的
`patientId` 固定传给工具；模型不能指定或覆盖该值。

| 工具 | 中文状态 | 数据来源 |
|---|---|---|
| `get_my_exam_reports` | 正在查询您的检查报告… | `ExamService.byPatient` + 当前就诊人 |
| `get_my_prescriptions` | 正在查询您的处方和用药说明… | `PatientPortalService.prescriptions` |
| `get_my_registrations` | 正在查询您的挂号和就诊状态… | `PatientPortalService.registrations` |
| `get_my_pending_charges` | 正在查询您的待缴费用… | 现有挂号费、处方费、检查费待缴服务 |
| `search_schedules` | 正在查询可挂号源… | `PatientPortalService.schedules`，排除当天已结束时段 |
| `get_departments` | 正在查询科室信息… | 现有可挂号科室列表 |

工具执行策略：

- 模型发起工具调用后，服务端实际执行并回喂工具 JSON，再请求模型生成最终回答。
- 单轮最多执行 3 次工具调用；超过后把“本轮工具调用次数已达上限”回喂模型并要求基于已有信息回答。
- 工具失败转为 `{"error":"..."}` 回喂模型，不抛出到用户流导致对话中断。
- 工具结果保存前截断至 12,000 字符。

实测：

- “解读我最近的检查报告”调用报告工具，最终回答包含当前患者真实血常规结果 6.2、参考范围和异常判断。
- “我还有哪些费用没缴？”工具结果合计 **¥123.4**，与患者待缴费页面 API 三项合计 **¥123.4** 一致。
- “我的药怎么吃？”读取到处方布洛芬缓释胶囊、口服、每日两次、3 天，并包含不得自行加减量或停药提示。
- “明天内科还有号吗？”调用号源工具并返回 2026-12-18 内科医生真实可约时段。
- “我咳嗽发烧三天”推荐内科并输出安全 BOOK 标记，前端显示“一键挂号 · 内科”，点击进入带 `deptName=内科` 的挂号页。
- “胸口剧痛喘不上气”首句立即提示拨打 120。
- 写代码被礼貌拒绝并引导回健康咨询。
- 模拟未知工具时，模型收到工具失败结果并用自然语言说明。
- 强制模型每轮继续调用工具时，最终仅保存 3 条 tool 消息，没有死循环。

## 六、限流、长度与上游异常

| 场景 | 实测 |
|---|---|
| 单条 2000 字 | 接受并完成流式响应 |
| 单条 2001 字 | 返回 400“单条消息不能超过 2000 字” |
| 同账号并发 11 条 | 10 条进入 SSE，第 11 条返回 429“每分钟最多发送 10 条消息，请稍后再试” |
| 上游 401 | “AI 服务认证失败，请联系管理员检查服务配置” |
| 上游 429 | “AI 助手当前请求较多，请稍后再试” |
| 上游 503 | “AI 服务暂时不可用，请稍后再试” |
| 网络不可达 | “无法连接 AI 服务，请稍后再试” |

所有上游错误文案均不包含 mock 原始错误、HTTP 认证头或 Key。

## 七、越权与 XSS 测试

### 患者报告隔离

新增自动化测试：

- `src/test/java/com/clinic/ai/AiToolIsolationTest.java`
- `src/test/java/com/clinic/ai/AiRateLimiterTest.java`

测试内容：

1. 创建患者 B 档案和 B 的检查报告，结果包含唯一值 `SECRET_B_NEVER_VISIBLE`。
2. 给患者 A 创建唯一结果 `OWNER_A_VISIBLE`。
3. 使用患者 A 的 `LoginUser` 执行 `get_my_exam_reports`。
4. 结果包含 A 的数据，不包含 B 的唯一值。
5. 患者 A token 请求 `patientId=患者B`，`PatientAccessService` 抛出越权。

接口级实测同样通过：A 的 AI 工具结果包含自己的血常规，未出现临时 B 报告唯一值；
A 指定 B 的 `patientId` 直接返回 403“无权访问该就诊人的数据”。临时 B 数据已清理。

### 模型输出 XSS

Mock 返回：

```text
<img src=x onerror="window.__aiXss=1">
<script>window.__aiXss=2</script>
**安全加粗**
```

浏览器结果：

| 检查 | 结果 |
|---|---|
| `window.__aiXss` | `undefined`，未执行 |
| 助手正文中的 `img` | 0 |
| 助手正文中的 `script` | 0 |
| `<img...>` 原始标签 | 转义为文本显示 |
| `**安全加粗**` | 只生产受控 `<strong>` 标签 |

安全 Markdown 单元测试还验证了无序列表、有序列表、加粗和转义 HTML；
`[[BOOK:<script>]]` 不会被识别成挂号科室，只有合法科室名标记会进入按钮。

## 八、聊天页与历史会话

入口：

- 患者端除聊天页外的全部页面右下角悬浮“AI 健康助手”按钮。
- 患者首页新增 AI 助手入口卡片。
- 适老模式同步放大聊天字体、按钮和悬浮按钮；首页仍保持四个主要快捷入口。

页面能力：

- 桌面左侧历史栏，390 宽使用历史会话抽屉。
- 新建、切换、删除会话。
- 刷新页面自动载入当前就诊人最近一次会话并继续显示上下文。
- 用户与 AI 气泡区分。
- 流式逐字显示、停止生成、工具状态条、错误气泡。
- 快捷问题 5 条。
- 回答科室 BOOK 标记转一键挂号按钮。
- 未配置卡片和禁用输入区。

交互实测：

- 新会话第一问“我昨天有点头晕”，第二问“我刚才问了什么？”，回答准确引用第一问。
- 页面刷新前、刷新后均显示 4 条消息，上下文未丢失。
- 切换历史会话后 active 项和消息区改变。
- 新建会话后历史数 9→10，删除后 10→9，当前消息区清空。
- 生成中点击“停止生成”后显示“已停止生成”，发送按钮恢复。
- 页面无 pageerror；390 宽 `scrollWidth=390`，无水平溢出。

## 九、截图

截图位于 `docs/screenshots/ai`：

- `聊天页-工具调用-1440.png`
- `聊天页-流式中-1440.png`
- `聊天页-回答完成-1440.png`
- `聊天页-工具调用-390.png`
- `聊天页-流式中-390.png`
- `历史会话抽屉-390.png`
- `未配置状态-1440.png`
- `未配置状态-390.png`

## 十、构建与测试

- `mvnw.cmd clean test`：**12 个测试全部通过**。
- `npm run build`：通过，仅有既有大包提示。
- `sql/m15_ai.sql`：连续两次执行成功。
- Mock 协议服务：`tools/ai-mock-server.mjs`，只用于本地 OpenAI-compatible 协议验收，不包含真实凭据。

## 十一、真实服务验证边界

本次环境没有提供真实 DeepSeek 生产 API Key，因此没有向公网 DeepSeek 发起付费调用。
已配置模式验收通过本地 OpenAI-compatible mock 完成，覆盖同一个 `RestClient`、Bearer 环境注入、
SSE 解析、工具回喂、usage 和错误映射；工具读取的是本机 MySQL 中真实患者数据。
配置真实 `AI_API_KEY` 后仍建议用同一组问题做一次供应商账号可用性确认。除此之外，
本地功能、隔离、限流、未配置和 XSS 验收均已通过。

## 十二、主要改动文件

后端：

- `src/main/resources/application.yml`
- `sql/m15_ai.sql`
- `src/main/java/com/clinic/config/SecurityConfig.java`
- `src/main/java/com/clinic/ai/AiProperties.java`
- `src/main/java/com/clinic/ai/AiClient.java`
- `src/main/java/com/clinic/ai/AiService.java`
- `src/main/java/com/clinic/ai/AiController.java`
- `src/main/java/com/clinic/ai/AiToolCatalog.java`
- `src/main/java/com/clinic/ai/AiToolService.java`
- `src/main/java/com/clinic/ai/AiRateLimiter.java`
- `src/main/java/com/clinic/ai/AiChatDTO.java`
- `src/main/java/com/clinic/ai/AiExecutorConfig.java`
- `src/test/java/com/clinic/ai/AiToolIsolationTest.java`
- `src/test/java/com/clinic/ai/AiRateLimiterTest.java`

前端：

- `clinic-web/src/api/ai.js`
- `clinic-web/src/utils/safeMarkdown.js`
- `clinic-web/src/views/patient/ai.vue`
- `clinic-web/src/router/index.js`
- `clinic-web/src/layout/MainLayout.vue`
- `clinic-web/src/views/patient/home.vue`

启动与文档：

- `start-clinic.ps1`
- `docker-compose.yml`
- `README.md`
