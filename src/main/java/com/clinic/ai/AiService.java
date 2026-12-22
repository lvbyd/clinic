package com.clinic.ai;

import com.clinic.common.BizException;
import com.clinic.common.ErrorCode;
import com.clinic.security.LoginUser;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

@Service
public class AiService {
    private static final Logger log = LoggerFactory.getLogger(AiService.class);
    private static final String DISCLAIMER = "以上信息仅供参考，不能替代医生诊断";
    private static final String SYSTEM_PROMPT = """
            你是社区诊所的「布布导诊助手」，面向社区居民提供健康科普、就医流程和诊所信息帮助。
            医疗边界必须严格遵守：
            1. 你不做疾病确诊，不开处方，不调整用药剂量，也不决定停药或换药。
            2. 出现胸痛、呼吸困难、大出血、意识障碍、抽搐、晕厥等急症表现时，必须首先明确提示立即拨打 120 或前往急诊，不要等待在线回答。
            3. 涉及用药调整、停药、换药、特殊人群用药或症状持续加重时，一律建议复诊咨询医生。
            4. 回答要通俗易懂、简洁有条理，可以使用 Markdown 列表和加粗，但不要输出 HTML。
            5. 只回答健康、用药安全宣教、检查报告理解、挂号就诊和本诊所就医相关问题。对写代码、娱乐等无关问题要礼貌拒绝，并引导回到健康话题。
            6. 每次回答结尾必须原样包含：“以上信息仅供参考，不能替代医生诊断”。
            7. 查询个人报告、处方、挂号、待缴费、号源和科室时必须使用工具，不能猜测或编造事实。工具失败时用自然语言诚实说明。
            8. 当明确推荐某个科室时，可在回答结尾单独使用固定标记 [[BOOK:科室名]]，系统会把标记转换为挂号按钮；不要自行输出 HTML 或任意链接。
            """;

    private final AiProperties properties;
    private final AiClient aiClient;
    private final AiRateLimiter rateLimiter;
    private final AiToolService toolService;
    private final ObjectMapper objectMapper;
    private final JdbcTemplate jdbc;

    public AiService(AiProperties properties, AiClient aiClient, AiRateLimiter rateLimiter,
                     AiToolService toolService, ObjectMapper objectMapper, JdbcTemplate jdbc) {
        this.properties = properties;
        this.aiClient = aiClient;
        this.rateLimiter = rateLimiter;
        this.toolService = toolService;
        this.objectMapper = objectMapper;
        this.jdbc = jdbc;
        if (!StringUtils.hasText(properties.getApiKey())) {
            log.warn("AI_API_KEY 未配置：布布导诊助手不可用，其他医疗业务不受影响。请通过环境变量注入密钥。");
        }
    }

    public void requireConfigured() {
        if (!properties.configured()) {
            throw new BizException(ErrorCode.BIZ_ERROR, "布布导诊助手未配置，请联系管理员");
        }
    }

    public void acquireRateLimit(LoginUser user) {
        if (!rateLimiter.tryAcquire(user.getId())) {
            throw new BizException(ErrorCode.TOO_MANY_REQUESTS,
                    "每分钟最多发送 10 条消息，请稍后再试");
        }
    }

    public Map<String, Object> health() {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("enabled", properties.isEnabled());
        result.put("model", properties.getModel());
        result.put("keyConfigured", StringUtils.hasText(properties.getApiKey()));
        result.put("configured", properties.configured());
        return result;
    }

    public Map<String, Object> conversations(LoginUser user, Long patientId, int page, int size) {
        int safePage = Math.max(1, page);
        int safeSize = Math.min(50, Math.max(1, size));
        Long total = jdbc.queryForObject("""
                SELECT COUNT(*) FROM ai_conversation
                WHERE user_id=? AND patient_id=? AND deleted=0
                  AND EXISTS (
                      SELECT 1 FROM ai_message m
                      WHERE m.conversation_id=ai_conversation.id
                        AND m.deleted=0 AND m.role='user'
                        AND m.content IS NOT NULL AND TRIM(m.content)<>''
                  )
                """, Long.class, user.getId(), patientId);
        List<Map<String, Object>> records = jdbc.queryForList("""
                SELECT id,user_id userId,patient_id patientId,title,create_time createTime,update_time updateTime
                FROM ai_conversation
                WHERE user_id=? AND patient_id=? AND deleted=0
                  AND EXISTS (
                      SELECT 1 FROM ai_message m
                      WHERE m.conversation_id=ai_conversation.id
                        AND m.deleted=0 AND m.role='user'
                        AND m.content IS NOT NULL AND TRIM(m.content)<>''
                  )
                ORDER BY update_time DESC,id DESC LIMIT ? OFFSET ?
                """, user.getId(), patientId, safeSize, (safePage - 1) * safeSize);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("records", records);
        result.put("total", total == null ? 0 : total);
        result.put("current", safePage);
        result.put("size", safeSize);
        result.put("pages", total == null || total == 0 ? 0 : (total + safeSize - 1) / safeSize);
        return result;
    }

    public Map<String, Object> messages(LoginUser user, Long patientId, Long conversationId) {
        Map<String, Object> conversation = ownedConversation(user, patientId, conversationId);
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT id,role,content,tool_name toolName,tool_result toolResult,tokens,
                       create_time createTime
                FROM ai_message WHERE conversation_id=? AND deleted=0
                ORDER BY create_time,id
                """, conversationId);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("conversation", conversation);
        result.put("messages", rows);
        return result;
    }

    @Transactional
    public void deleteConversation(LoginUser user, Long patientId, Long conversationId) {
        ownedConversation(user, patientId, conversationId);
        jdbc.update("""
                UPDATE ai_conversation SET deleted=1,update_time=NOW()
                WHERE id=? AND user_id=? AND patient_id=?
                """, conversationId, user.getId(), patientId);
        jdbc.update("UPDATE ai_message SET deleted=1,update_time=NOW() WHERE conversation_id=?",
                conversationId);
    }

    public void streamChat(AiChatDTO dto, LoginUser user, Long patientId, SseEmitter emitter) {
        AtomicBoolean cancelled = new AtomicBoolean(false);
        emitter.onCompletion(() -> cancelled.set(true));
        emitter.onTimeout(() -> cancelled.set(true));
        emitter.onError(error -> cancelled.set(true));

        Long conversationId = null;
        StringBuilder answer = new StringBuilder();
        boolean completed = false;
        boolean newConversation = dto.conversationId() == null;
        boolean userMessagePersisted = false;
        try {
            String messageText = normalizeMessage(dto.message());
            conversationId = resolveConversation(dto.conversationId(), user, patientId, messageText);
            List<Map<String, Object>> history = history(conversationId);
            insertMessage(conversationId, "user", messageText, null, null, null);
            userMessagePersisted = true;
            touchConversation(conversationId);
            send(emitter, cancelled, "conversationId", Map.of("conversationId", conversationId));

            List<Map<String, Object>> modelMessages = new ArrayList<>();
            modelMessages.add(message("system", SYSTEM_PROMPT));
            modelMessages.addAll(history);
            modelMessages.add(message("user", messageText));

            int toolCallsExecuted = 0;
            for (int round = 0; round < 4; round++) {
                List<Map<String, Object>> availableTools = toolCallsExecuted < 3
                        ? AiToolCatalog.definitions() : List.of();
                AiClient.AiStreamResult result = aiClient.streamChat(modelMessages, availableTools, piece -> {
                    answer.append(piece);
                    send(emitter, cancelled, "content", Map.of("delta", piece));
                });

                if (result.toolCalls().isEmpty()) {
                    finalizeAnswer(emitter, cancelled, answer, conversationId,
                            result.usage() == null ? null : result.usage().totalTokens());
                    completed = true;
                    break;
                }

                modelMessages.add(toolCallAssistantMessage(result.content(), result.toolCalls()));
                for (AiClient.AiToolCall call : result.toolCalls()) {
                    String toolResult;
                    if (toolCallsExecuted >= 3) {
                        toolResult = toJson(Map.of(
                                "error", "本轮工具调用次数已达上限，请基于已有信息回答"));
                    } else {
                        send(emitter, cancelled, "tool", Map.of(
                                "name", call.name(),
                                "label", AiToolCatalog.label(call.name())));
                        try {
                            JsonNode arguments = StringUtils.hasText(call.arguments())
                                    ? objectMapper.readTree(call.arguments()) : objectMapper.createObjectNode();
                            toolResult = toolService.execute(call.name(), arguments, user, patientId);
                        } catch (Exception exception) {
                            toolResult = toJson(Map.of(
                                    "error", exception.getMessage() == null
                                            ? "工具执行失败，请向患者说明暂无法查询" : exception.getMessage()));
                        }
                        toolCallsExecuted++;
                        insertMessage(conversationId, "tool", null, call.name(),
                                truncate(toolResult, 12000), null);
                    }
                    modelMessages.add(toolMessage(call.id(), truncate(toolResult, 12000)));
                }
                touchConversation(conversationId);
            }
            if (!completed) {
                finalizeAnswer(emitter, cancelled, answer, conversationId, null);
            }
            sendQuietly(emitter, cancelled, "done", Map.of(
                    "conversationId", conversationId,
                    "success", true));
            emitter.complete();
        } catch (GenerationCancelledException ex) {
            savePartialAnswer(conversationId, answer.toString());
            // 客户端停止或断开时不尝试继续写入响应。
        } catch (AiClient.AiClientException ex) {
            discardUnstartedConversation(conversationId, user, patientId, newConversation, userMessagePersisted);
            savePartialAnswer(conversationId, answer.toString());
            sendQuietly(emitter, cancelled, "error", Map.of("message", ex.getMessage()));
            sendQuietly(emitter, cancelled, "done", Map.of(
                    "conversationId", conversationId,
                    "success", false));
            emitter.complete();
        } catch (BizException ex) {
            discardUnstartedConversation(conversationId, user, patientId, newConversation, userMessagePersisted);
            sendQuietly(emitter, cancelled, "error", Map.of("message", ex.getMessage()));
            sendQuietly(emitter, cancelled, "done", Map.of(
                    "conversationId", conversationId,
                    "success", false));
            emitter.complete();
        } catch (RuntimeException ex) {
            discardUnstartedConversation(conversationId, user, patientId, newConversation, userMessagePersisted);
            savePartialAnswer(conversationId, answer.toString());
            sendQuietly(emitter, cancelled, "error",
                    Map.of("message", "布布暂时无法回答，请稍后再试"));
            sendQuietly(emitter, cancelled, "done", Map.of(
                    "conversationId", conversationId,
                    "success", false));
            emitter.complete();
        }
    }

    private void finalizeAnswer(SseEmitter emitter, AtomicBoolean cancelled, StringBuilder answer,
                                Long conversationId, Integer tokens) {
        String text = answer.toString().trim();
        if (text.isEmpty()) {
            text = "抱歉，我暂时无法生成回答，请稍后再试。";
        }
        if (!text.contains(DISCLAIMER)) {
            String suffix = "\n\n" + DISCLAIMER;
            answer.append(suffix);
            text = text + suffix;
            sendQuietly(emitter, cancelled, "content", Map.of("delta", suffix));
        } else if (answer.indexOf(DISCLAIMER) != answer.lastIndexOf(DISCLAIMER)) {
            // 模型重复免责声明时保留正文，但避免再追加。
        }
        insertMessage(conversationId, "assistant", text, null, null, tokens);
        touchConversation(conversationId);
    }

    private void savePartialAnswer(Long conversationId, String partial) {
        if (conversationId != null && StringUtils.hasText(partial)) {
            insertMessage(conversationId, "assistant", partial.trim(), null, null, null);
            touchConversation(conversationId);
        }
    }

    private void discardUnstartedConversation(Long conversationId, LoginUser user, Long patientId,
                                              boolean newConversation, boolean userMessagePersisted) {
        if (conversationId == null || !newConversation || userMessagePersisted) {
            return;
        }
        jdbc.update("""
                UPDATE ai_conversation SET deleted=1,update_time=NOW()
                WHERE id=? AND user_id=? AND patient_id=? AND deleted=0
                  AND NOT EXISTS (
                      SELECT 1 FROM ai_message
                      WHERE conversation_id=? AND deleted=0 AND role='user'
                        AND content IS NOT NULL AND content<>''
                  )
                """, conversationId, user.getId(), patientId, conversationId);
    }

    private Long resolveConversation(Long requestedId, LoginUser user, Long patientId, String message) {
        if (requestedId != null) {
            ownedConversation(user, patientId, requestedId);
            return requestedId;
        }
        String normalizedTitle = message.replaceAll("\\s+", " ").trim();
        String title = normalizedTitle.length() > 30
                ? normalizedTitle.substring(0, 30) + "…" : normalizedTitle;
        String finalTitle = title;
        KeyHolder keys = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            PreparedStatement statement = connection.prepareStatement("""
                    INSERT INTO ai_conversation(user_id,patient_id,title,create_time,update_time,deleted)
                    VALUES (?,?,?,NOW(),NOW(),0)
                    """, Statement.RETURN_GENERATED_KEYS);
            statement.setLong(1, user.getId());
            statement.setLong(2, patientId);
            statement.setString(3, finalTitle);
            return statement;
        }, keys);
        return keys.getKey().longValue();
    }

    private Map<String, Object> ownedConversation(LoginUser user, Long patientId, Long conversationId) {
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT id,user_id userId,patient_id patientId,title,create_time createTime,update_time updateTime
                FROM ai_conversation
                WHERE id=? AND user_id=? AND patient_id=? AND deleted=0
                  AND EXISTS (
                      SELECT 1 FROM ai_message m
                      WHERE m.conversation_id=ai_conversation.id
                        AND m.deleted=0 AND m.role='user'
                        AND m.content IS NOT NULL AND TRIM(m.content)<>''
                  )
                """, conversationId, user.getId(), patientId);
        if (rows.isEmpty()) {
            throw new BizException(ErrorCode.FORBIDDEN, "会话不存在或不属于当前就诊人");
        }
        return rows.get(0);
    }

    private List<Map<String, Object>> history(Long conversationId) {
        int limit = Math.max(0, properties.getMaxHistoryMessages());
        if (limit == 0) {
            return List.of();
        }
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT role,content FROM ai_message
                WHERE conversation_id=? AND deleted=0 AND role IN ('user','assistant')
                  AND content IS NOT NULL AND content<>''
                ORDER BY id DESC LIMIT ?
                """, conversationId, limit);
        Collections.reverse(rows);
        List<Map<String, Object>> result = new ArrayList<>();
        for (Map<String, Object> row : rows) {
            result.add(message(String.valueOf(row.get("role")), String.valueOf(row.get("content"))));
        }
        return result;
    }

    private void insertMessage(Long conversationId, String role, String content,
                               String toolName, String toolResult, Integer tokens) {
        jdbc.update("""
                INSERT INTO ai_message(conversation_id,role,content,tool_name,tool_result,tokens,
                    create_time,update_time,deleted)
                VALUES (?,?,?,?,?,?,NOW(),NOW(),0)
                """, conversationId, role, content, toolName, toolResult, tokens);
    }

    private void touchConversation(Long conversationId) {
        jdbc.update("UPDATE ai_conversation SET update_time=NOW() WHERE id=?", conversationId);
    }

    private Map<String, Object> message(String role, String content) {
        Map<String, Object> value = new LinkedHashMap<>();
        value.put("role", role);
        value.put("content", content);
        return value;
    }

    private Map<String, Object> toolCallAssistantMessage(String content,
                                                          List<AiClient.AiToolCall> calls) {
        Map<String, Object> message = new LinkedHashMap<>();
        message.put("role", "assistant");
        message.put("content", StringUtils.hasText(content) ? content : null);
        List<Map<String, Object>> toolCalls = new ArrayList<>();
        for (AiClient.AiToolCall call : calls) {
            Map<String, Object> function = new LinkedHashMap<>();
            function.put("name", call.name());
            function.put("arguments", StringUtils.hasText(call.arguments()) ? call.arguments() : "{}");
            Map<String, Object> toolCall = new LinkedHashMap<>();
            toolCall.put("id", call.id());
            toolCall.put("type", "function");
            toolCall.put("function", function);
            toolCalls.add(toolCall);
        }
        message.put("tool_calls", toolCalls);
        return message;
    }

    private Map<String, Object> toolMessage(String toolCallId, String result) {
        Map<String, Object> value = new LinkedHashMap<>();
        value.put("role", "tool");
        value.put("tool_call_id", toolCallId);
        value.put("content", result);
        return value;
    }

    private String normalizeMessage(String value) {
        String message = value == null ? "" : value.trim();
        if (message.isEmpty()) {
            throw new BizException(ErrorCode.PARAM_ERROR, "请输入要咨询的问题");
        }
        if (message.length() > 2000) {
            throw new BizException(ErrorCode.PARAM_ERROR, "单条消息不能超过 2000 字");
        }
        return message;
    }

    private String truncate(String value, int max) {
        return value == null || value.length() <= max ? value : value.substring(0, max) + "…";
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception exception) {
            return "{\"error\":\"工具结果暂时无法序列化\"}";
        }
    }

    private void send(SseEmitter emitter, AtomicBoolean cancelled, String event, Object data) {
        if (cancelled.get()) {
            throw new GenerationCancelledException();
        }
        try {
            emitter.send(SseEmitter.event().name(event).data(data, MediaType.APPLICATION_JSON));
        } catch (IOException | IllegalStateException exception) {
            cancelled.set(true);
            throw new GenerationCancelledException();
        }
    }

    private void sendQuietly(SseEmitter emitter, AtomicBoolean cancelled, String event, Object data) {
        try {
            send(emitter, cancelled, event, data);
        } catch (GenerationCancelledException ignored) {
            // 客户端已经断开。
        }
    }

    private static class GenerationCancelledException extends AiClient.AiClientException {
        private GenerationCancelledException() {
            super("生成已停止");
        }
    }
}
