package com.clinic.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

@Component
public class AiClient {
    private final AiProperties properties;
    private final ObjectMapper objectMapper;
    private final RestClient restClient;

    public AiClient(AiProperties properties, ObjectMapper objectMapper) {
        this.properties = properties;
        this.objectMapper = objectMapper;
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        int timeoutMs = Math.max(1, properties.getTimeoutSeconds()) * 1000;
        factory.setConnectTimeout(timeoutMs);
        factory.setReadTimeout(timeoutMs);
        this.restClient = RestClient.builder().requestFactory(factory).build();
    }

    /**
     * 调用 OpenAI-compatible /chat/completions。只暴露安全的用户提示，不记录或返回上游正文。
     */
    public AiStreamResult streamChat(List<Map<String, Object>> messages,
                                     List<Map<String, Object>> tools,
                                     Consumer<String> onContent) {
        String endpoint = stripTrailingSlash(properties.getBaseUrl()) + "/chat/completions";
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("model", properties.getModel());
        payload.put("messages", messages);
        payload.put("stream", true);
        payload.put("stream_options", Map.of("include_usage", true));
        payload.put("temperature", 0.2);
        payload.put("max_tokens", 2048);
        payload.put("thinking", Map.of("type", "disabled"));
        if (tools != null && !tools.isEmpty()) {
            payload.put("tools", tools);
            payload.put("tool_choice", "auto");
        }

        try {
            AiStreamResult result = restClient.post()
                    .uri(endpoint)
                    .contentType(MediaType.APPLICATION_JSON)
                    .accept(MediaType.TEXT_EVENT_STREAM, MediaType.APPLICATION_JSON)
                    .headers(headers -> headers.setBearerAuth(properties.getApiKey()))
                    .body(payload)
                    .exchange((request, response) -> {
                        int status = response.getStatusCode().value();
                        if (status < 200 || status >= 300) {
                            throw friendlyHttpError(status);
                        }
                        if (response.getBody() == null) {
                            throw new AiClientException("AI 服务没有返回可读取的内容，请稍后再试");
                        }
                        return parseEventStream(response.getBody(), onContent);
                    });
            return result;
        } catch (AiClientException ex) {
            throw ex;
        } catch (ResourceAccessException ex) {
            throw new AiClientException("无法连接 AI 服务，请稍后再试");
        } catch (RuntimeException ex) {
            if (ex.getCause() instanceof AiClientException clientException) {
                throw clientException;
            }
            throw new AiClientException("AI 服务暂时不可用，请稍后再试");
        }
    }

    private AiStreamResult parseEventStream(java.io.InputStream stream, Consumer<String> onContent) {
        StringBuilder content = new StringBuilder();
        Map<Integer, ToolCallBuilder> toolBuilders = new LinkedHashMap<>();
        AiUsage usage = null;
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                String value = line.trim();
                if (!value.startsWith("data:")) {
                    continue;
                }
                value = value.substring(5).trim();
                if (value.isEmpty()) {
                    continue;
                }
                if ("[DONE]".equals(value)) {
                    break;
                }
                JsonNode root = objectMapper.readTree(value);
                JsonNode usageNode = root.get("usage");
                if (usageNode != null && !usageNode.isNull()) {
                    usage = new AiUsage(
                            integerOrNull(usageNode.get("prompt_tokens")),
                            integerOrNull(usageNode.get("completion_tokens")),
                            integerOrNull(usageNode.get("total_tokens")));
                }
                JsonNode choices = root.path("choices");
                if (!choices.isArray() || choices.isEmpty()) {
                    continue;
                }
                JsonNode delta = choices.get(0).path("delta");
                JsonNode contentNode = delta.get("content");
                if (contentNode != null && !contentNode.isNull()) {
                    String piece = contentNode.asText();
                    if (!piece.isEmpty()) {
                        content.append(piece);
                        onContent.accept(piece);
                    }
                }
                JsonNode toolCalls = delta.path("tool_calls");
                if (toolCalls.isArray()) {
                    for (JsonNode item : toolCalls) {
                        int index = item.path("index").asInt(toolBuilders.size());
                        ToolCallBuilder builder = toolBuilders.computeIfAbsent(index,
                                ignored -> new ToolCallBuilder());
                        if (item.hasNonNull("id")) {
                            builder.id.append(item.get("id").asText());
                        }
                        JsonNode function = item.path("function");
                        if (function.hasNonNull("name")) {
                            builder.name.append(function.get("name").asText());
                        }
                        if (function.hasNonNull("arguments")) {
                            builder.arguments.append(function.get("arguments").asText());
                        }
                    }
                }
            }
        } catch (AiClientException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new AiClientException("AI 服务响应中断，请稍后再试");
        }
        List<AiToolCall> calls = new ArrayList<>();
        toolBuilders.forEach((index, builder) -> {
            if (StringUtils.hasText(builder.name.toString())) {
                calls.add(new AiToolCall(
                        builder.id.length() == 0 ? "call_" + index : builder.id.toString(),
                        builder.name.toString(),
                        builder.arguments.toString()));
            }
        });
        return new AiStreamResult(content.toString(), List.copyOf(calls), usage);
    }

    private AiClientException friendlyHttpError(int status) {
        if (status == 401 || status == 403) {
            return new AiClientException("AI 服务认证失败，请联系管理员检查服务配置");
        }
        if (status == 429) {
            return new AiClientException("AI 助手当前请求较多，请稍后再试");
        }
        if (status >= 500) {
            return new AiClientException("AI 服务暂时不可用，请稍后再试");
        }
        return new AiClientException("AI 服务无法处理本次请求，请稍后重试");
    }

    private Integer integerOrNull(JsonNode node) {
        return node == null || node.isNull() ? null : node.asInt();
    }

    private String stripTrailingSlash(String value) {
        String result = value == null ? "" : value.trim();
        while (result.endsWith("/")) {
            result = result.substring(0, result.length() - 1);
        }
        return result;
    }

    private static final class ToolCallBuilder {
        private final StringBuilder id = new StringBuilder();
        private final StringBuilder name = new StringBuilder();
        private final StringBuilder arguments = new StringBuilder();
    }

    public record AiStreamResult(String content, List<AiToolCall> toolCalls, AiUsage usage) {
    }

    public record AiToolCall(String id, String name, String arguments) {
    }

    public record AiUsage(Integer promptTokens, Integer completionTokens, Integer totalTokens) {
    }

    public static class AiClientException extends RuntimeException {
        public AiClientException(String message) {
            super(message);
        }
    }
}
