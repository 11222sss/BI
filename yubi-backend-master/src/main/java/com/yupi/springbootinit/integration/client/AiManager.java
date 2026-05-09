package com.yupi.springbootinit.integration.client;

import com.tencentcloudapi.common.exception.TencentCloudSDKException;
import com.tencentcloudapi.lkeap.v20240522.LkeapClient;
import com.tencentcloudapi.lkeap.v20240522.models.ChatCompletionsRequest;
import com.tencentcloudapi.lkeap.v20240522.models.ChatCompletionsResponse;
import com.tencentcloudapi.lkeap.v20240522.models.Message;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.yupi.springbootinit.common.ErrorCode;
import com.yupi.springbootinit.exception.BusinessException;
import lombok.extern.slf4j.Slf4j;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import jakarta.annotation.Resource;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

/**
 * 用于对接 AI 平台
 */
@Service
@Slf4j
public class AiManager {

    // 使用腾讯云对接 DeepSeek AI
    @Resource
    private LkeapClient deepSeekClient;

    private final OkHttpClient okHttpClient = new OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(0, TimeUnit.SECONDS)
            .build();

    @Value("${agent.streaming.enabled:false}")
    private boolean streamingEnabled;

    @Value("${agent.streaming.tencent-base-url:https://api.lkeap.tencentcloudapi.com/v1/chat/completions}")
    private String streamingBaseUrl;

    @Value("${agent.streaming.tencent-api-key:}")
    private String streamingApiKey;

    @Value("${agent.streaming.tencent-model:deepseek-v3}")
    private String streamingModel;

    /**
     * OpenAI 兼容：非流式 chat.completions（支持 tools/tool_calls）。
     *
     * @param messagesJson 必须是 OpenAI 兼容 messages 数组
     * @param toolsJson    可为空；OpenAI 兼容 tools 数组
     * @return choices[0].message 的 JsonObject
     */
    public JsonObject doCompatibleChatOnce(JsonArray messagesJson, JsonArray toolsJson) {
        if (!streamingEnabled || streamingApiKey == null || streamingApiKey.trim().isEmpty()) {
            throw new BusinessException(ErrorCode.OPERATION_ERROR,
                    "未配置 OpenAI 兼容调用所需的 agent.streaming.tencent-api-key");
        }
        JsonObject root = new JsonObject();
        root.addProperty("model", streamingModel);
        root.addProperty("stream", false);
        root.add("messages", messagesJson);
        if (toolsJson != null && toolsJson.size() > 0) {
            root.add("tools", toolsJson);
            root.addProperty("tool_choice", "auto");
        }
        Request request = new Request.Builder()
                .url(streamingBaseUrl)
                .addHeader("Authorization", "Bearer " + streamingApiKey.trim())
                .addHeader("Content-Type", "application/json")
                .post(RequestBody.create(root.toString(), MediaType.parse("application/json; charset=utf-8")))
                .build();
        try (Response response = okHttpClient.newCall(request).execute()) {
            if (!response.isSuccessful()) {
                String errBody = response.body() != null ? response.body().string() : "";
                log.error("兼容非流式 HTTP 失败 code={}, body={}", response.code(), errBody);
                throw new BusinessException(ErrorCode.OPERATION_ERROR, "兼容非流式调用失败：" + response.code());
            }
            String body = response.body() != null ? response.body().string() : "";
            JsonObject resp = JsonParser.parseString(body).getAsJsonObject();
            JsonArray choices = resp.getAsJsonArray("choices");
            if (choices == null || choices.size() == 0) {
                throw new BusinessException(ErrorCode.OPERATION_ERROR, "兼容非流式响应为空");
            }
            JsonObject choice0 = choices.get(0).getAsJsonObject();
            JsonObject message = choice0.getAsJsonObject("message");
            if (message == null) {
                throw new BusinessException(ErrorCode.OPERATION_ERROR, "兼容非流式响应缺少 message");
            }
            return message;
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            log.error("兼容非流式调用异常", e);
            throw new BusinessException(ErrorCode.OPERATION_ERROR, "兼容非流式调用异常");
        }
    }

    /**
     * OpenAI 兼容：流式 chat.completions（支持 tools / 增量 tool_calls），内容按 token 片段回调。
     *
     * @return choices[0].message 等价结构（与非流式一致，供多轮 tools 拼接）
     */
    public JsonObject doCompatibleChatStreamOnce(JsonArray messagesJson, JsonArray toolsJson,
            Consumer<String> chunkConsumer) {
        if (!streamingEnabled || streamingApiKey == null || streamingApiKey.trim().isEmpty()) {
            JsonObject msg = doCompatibleChatOnce(messagesJson, toolsJson);
            emitAssistantTextIfPresent(msg, chunkConsumer);
            return msg;
        }
        AtomicBoolean anyChunkSent = new AtomicBoolean(false);
        try {
            return streamCompatibleChatOnce(messagesJson, toolsJson, chunk -> {
                anyChunkSent.set(true);
                if (chunkConsumer != null) {
                    chunkConsumer.accept(chunk);
                }
            });
        } catch (Exception e) {
            log.warn("兼容流式调用失败，回退非流式: {}", e.getMessage());
            JsonObject msg = doCompatibleChatOnce(messagesJson, toolsJson);
            if (!anyChunkSent.get()) {
                emitAssistantTextIfPresent(msg, chunkConsumer);
            }
            return msg;
        }
    }

    /**
     * 非流式或回退：只把用户可见正文推给 chunkConsumer；工具轮不推；兼容旧模型把 JSON 塞进 content 时尝试取出内层 content。
     */
    private void emitAssistantTextIfPresent(JsonObject assistantMsg, Consumer<String> chunkConsumer) {
        if (chunkConsumer == null || assistantMsg == null) {
            return;
        }
        if (hasNonEmptyToolCalls(assistantMsg)) {
            return;
        }
        String text = extractUserVisibleContent(assistantMsg);
        if (text != null && !text.isEmpty()) {
            chunkConsumer.accept(text);
        }
    }

    private static boolean hasNonEmptyToolCalls(JsonObject msg) {
        return msg != null
                && msg.has("tool_calls")
                && msg.get("tool_calls").isJsonArray()
                && msg.getAsJsonArray("tool_calls").size() > 0;
    }

    /** 与协议一致：content 为纯文本；若为嵌套的 assistant JSON 文本则取内层 content（旧模型兜底）。 */
    private static String extractUserVisibleContent(JsonObject assistantMsg) {
        if (!assistantMsg.has("content") || assistantMsg.get("content").isJsonNull()) {
            return "";
        }
        String raw = assistantMsg.get("content").getAsString();
        if (raw == null || raw.isEmpty()) {
            return "";
        }
        JsonObject nested = tryParseAssistantMessageJsonText(raw.trim());
        if (nested != null) {
            if (hasNonEmptyToolCalls(nested)) {
                return "";
            }
            if (nested.has("content") && !nested.get("content").isJsonNull()) {
                JsonElement c = nested.get("content");
                if (c.isJsonPrimitive() && c.getAsJsonPrimitive().isString()) {
                    return c.getAsString();
                }
            }
        }
        return raw;
    }

    private static JsonObject tryParseAssistantMessageJsonText(String text) {
        if (text == null || text.isEmpty()) {
            return null;
        }
        JsonObject parsed = tryParseAssistantJsonObject(text);
        if (parsed != null) {
            return parsed;
        }
        if (text.startsWith("\"") && text.endsWith("\"")) {
            try {
                String unwrapped = JsonParser.parseString(text).getAsString();
                return tryParseAssistantJsonObject(unwrapped);
            } catch (Exception ignored) {
                return null;
            }
        }
        int start = text.indexOf('{');
        int end = text.lastIndexOf('}');
        if (start >= 0 && end > start) {
            return tryParseAssistantJsonObject(text.substring(start, end + 1));
        }
        return null;
    }

    private static JsonObject tryParseAssistantJsonObject(String text) {
        if (text == null || text.isEmpty()) {
            return null;
        }
        try {
            JsonObject obj = JsonParser.parseString(text.trim()).getAsJsonObject();
            if (!obj.has("role") || obj.get("role").isJsonNull()) {
                return null;
            }
            if (!"assistant".equalsIgnoreCase(obj.get("role").getAsString())) {
                return null;
            }
            return obj;
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * 读取 SSE，合并 delta.content 与增量 tool_calls，组装与非流式一致的 assistant message。
     */
    private JsonObject streamCompatibleChatOnce(JsonArray messagesJson, JsonArray toolsJson,
            Consumer<String> chunkConsumer) throws Exception {
        JsonObject root = new JsonObject();
        root.addProperty("model", streamingModel);
        root.addProperty("stream", true);
        root.add("messages", messagesJson);
        if (toolsJson != null && toolsJson.size() > 0) {
            root.add("tools", toolsJson);
            root.addProperty("tool_choice", "auto");
        }
        Request request = new Request.Builder()
                .url(streamingBaseUrl)
                .addHeader("Authorization", "Bearer " + streamingApiKey.trim())
                .addHeader("Content-Type", "application/json")
                .post(RequestBody.create(root.toString(), MediaType.parse("application/json; charset=utf-8")))
                .build();

        CompatibleStreamAccumulator acc = new CompatibleStreamAccumulator();
        try (Response response = okHttpClient.newCall(request).execute()) {
            if (!response.isSuccessful()) {
                String errBody = response.body() != null ? response.body().string() : "";
                log.error("兼容流式 HTTP 失败 code={}, body={}", response.code(), errBody);
                throw new IllegalStateException("流式 HTTP " + response.code() + ": " + errBody);
            }
            if (response.body() == null) {
                throw new IllegalStateException("流式响应体为空");
            }
            BufferedReader reader = new BufferedReader(
                    new InputStreamReader(response.body().byteStream(), StandardCharsets.UTF_8));
            String line;
            while ((line = reader.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty()) {
                    continue;
                }
                if (!line.startsWith("data:")) {
                    continue;
                }
                String data = line.substring(5).trim();
                if ("[DONE]".equals(data)) {
                    break;
                }
                acc.ingestSseDataLine(data, chunkConsumer);
            }
        }
        return acc.buildAssistantMessage();
    }

    private static final class CompatibleStreamAccumulator {
        private static final Logger LOG = LoggerFactory.getLogger(CompatibleStreamAccumulator.class);
        private final StringBuilder content = new StringBuilder();
        private final Map<Integer, ToolCallPart> toolParts = new TreeMap<>();

        private static final class ToolCallPart {
            private String id;
            private String type;
            private String name;
            private final StringBuilder arguments = new StringBuilder();
        }

        private void ingestSseDataLine(String dataJson, Consumer<String> chunkConsumer) {
            try {
                JsonObject root = JsonParser.parseString(dataJson).getAsJsonObject();
                if (root.has("error")) {
                    JsonElement err = root.get("error");
                    String msg = err.isJsonObject() && err.getAsJsonObject().has("message")
                            ? err.getAsJsonObject().get("message").getAsString()
                            : err.toString();
                    throw new IllegalStateException("上游错误: " + msg);
                }
                if (!root.has("choices")) {
                    return;
                }
                JsonArray choices = root.getAsJsonArray("choices");
                if (choices == null || choices.size() == 0) {
                    return;
                }
                JsonObject choice = choices.get(0).getAsJsonObject();
                // OpenAI 标准：choices[].delta
                if (choice.has("delta") && !choice.get("delta").isJsonNull()) {
                    JsonObject delta = choice.getAsJsonObject("delta");
                    appendDelta(delta, chunkConsumer);
                    return;
                }
                // 兼容部分厂商：最后一帧可能返回 choices[].message
                if (choice.has("message") && !choice.get("message").isJsonNull()
                        && choice.get("message").isJsonObject()) {
                    JsonObject message = choice.getAsJsonObject("message");
                    appendDelta(message, chunkConsumer);
                }
            } catch (IllegalStateException e) {
                throw e;
            } catch (Exception e) {
                LOG.debug("跳过无法解析的 SSE 行: {}", dataJson);
            }
        }

        /**
         * 先合并 tool_calls，再处理 content：一旦出现工具片段，本轮不再把 delta.content 直推前端（符合「工具走 tool_calls、content 为 null」；
         * 避免工具轮误推半段 JSON）。仅当尚未累积任何 tool 片段时，才把 content 片段交给 chunkConsumer（自然语言轮真流式）。
         */
        private void appendDelta(JsonObject delta, Consumer<String> chunkConsumer) {
            if (delta.has("tool_calls") && delta.get("tool_calls").isJsonArray()) {
                JsonArray arr = delta.getAsJsonArray("tool_calls");
                for (JsonElement el : arr) {
                    if (!el.isJsonObject()) {
                        continue;
                    }
                    JsonObject t = el.getAsJsonObject();
                    int idx = t.has("index") ? t.get("index").getAsInt() : toolParts.size();
                    ToolCallPart part = toolParts.computeIfAbsent(idx, k -> new ToolCallPart());
                    if (t.has("id")) {
                        part.id = t.get("id").getAsString();
                    }
                    if (t.has("type")) {
                        part.type = t.get("type").getAsString();
                    }
                    if (t.has("function")) {
                        JsonObject fn = t.getAsJsonObject("function");
                        if (fn.has("name")) {
                            part.name = fn.get("name").getAsString();
                        }
                        if (fn.has("arguments") && !fn.get("arguments").isJsonNull()) {
                            part.arguments.append(fn.get("arguments").getAsString());
                        }
                    }
                }
            }
            boolean hasToolFragments = !toolParts.isEmpty();
            if (delta.has("content") && !delta.get("content").isJsonNull()) {
                String piece = delta.get("content").getAsString();
                if (piece != null && !piece.isEmpty()) {
                    content.append(piece);
                    if (chunkConsumer != null && !hasToolFragments) {
                        chunkConsumer.accept(piece);
                    }
                }
            }
        }

        private JsonObject buildAssistantMessage() {
            JsonObject msg = new JsonObject();
            msg.addProperty("role", "assistant");
            boolean hasTools = !toolParts.isEmpty();
            if (content.length() > 0) {
                msg.addProperty("content", content.toString());
            } else if (!hasTools) {
                msg.addProperty("content", "");
            } else {
                msg.add("content", JsonNull.INSTANCE);
            }
            if (hasTools) {
                JsonArray tcArr = new JsonArray();
                for (ToolCallPart part : toolParts.values()) {
                    JsonObject tc = new JsonObject();
                    tc.addProperty("id", part.id != null ? part.id : "");
                    tc.addProperty("type", part.type != null ? part.type : "function");
                    JsonObject fn = new JsonObject();
                    fn.addProperty("name", part.name != null ? part.name : "");
                    String args = part.arguments.length() > 0 ? part.arguments.toString() : "{}";
                    fn.addProperty("arguments", args);
                    tc.add("function", fn);
                    tcArr.add(tc);
                }
                msg.add("tool_calls", tcArr);
            }
            return msg;
        }
    }

    /**
     * AI 对话
     *
     * @param modelId
     * @param message
     * @return
     */
    public String doChat(long modelId, String message) {
        // 写系统预设
        final String SYSTEM_PROMPT = "你是一个数据分析师和前端开发专家，接下来我会按照以下固定格式给你提供内容：\n" +
                "分析需求：\n" +
                "{数据分析的需求或者目标}\n" +
                "原始数据：\n" +
                "{csv格式的原始数据，用,作为分隔符}\n" +
                "请根据这两部分内容，按照以下指定格式生成内容（此外不要输出任何多余的开头、结尾、注释）\n" +
                "【【【【【\n" +
                "{用1~3句话概括数据特征与核心发现（摘要）}\n" +
                "【【【【【\n" +
                "{给出2~5条可执行的后续分析或业务建议，多条用换行分隔；若无则写「无」}\n" +
                "【【【【【\n" +
                "{前端 Echarts V5 的 option 配置对象js代码（输出 json 格式），合理地将数据进行可视化，不要生成任何多余的内容，比如注释}\n" +
                "【【【【【\n" +
                "{明确的数据分析结论、越详细越好，不要生成多余的注释}\n";
        int userLen = message == null ? 0 : message.length();
        long t0 = System.currentTimeMillis();
        log.info("[图表生成] 调用腾讯云 LKEAP ChatCompletions 开始, userContentChars={}", userLen);
        try {
            // 实例化一个请求对象,每个接口都会对应一个request对象
            ChatCompletionsRequest req = new ChatCompletionsRequest();
            req.setModel("deepseek-v3");
            req.setStream(false);
            // 系统消息
            Message[] messages = new Message[2];
            Message message0 = new Message();
            message0.setRole("system");
            message0.setContent(SYSTEM_PROMPT);
            messages[0] = message0;
            // 用户消息
            Message message1 = new Message();
            message1.setRole("user");
            message1.setContent(message);
            messages[1] = message1;
            req.setMessages(messages);
            // 返回的resp是一个ChatCompletionsResponse的实例，与请求对象对应
            ChatCompletionsResponse resp = deepSeekClient.ChatCompletions(req);
            String content = resp.getChoices()[0].getMessage().getContent();
            long elapsed = System.currentTimeMillis() - t0;
            int outLen = content == null ? 0 : content.length();
            log.info("[图表生成] ChatCompletions 结束, elapsedMs={}, replyChars={}", elapsed, outLen);
            return content;
        } catch (TencentCloudSDKException e) {
            long elapsed = System.currentTimeMillis() - t0;
            log.error("[图表生成] ChatCompletions 失败, elapsedMs={}", elapsed, e);
            throw new BusinessException(ErrorCode.OPERATION_ERROR, "AI 对话失败");
        }
    }

    /**
     * Agent 对话（通用聊天）
     *
     * @param message 用户输入
     * @return 回复
     */
    public String doAgentChat(String message) {
        final String systemPrompt = "你是智能 BI 系统中的 AI 顾问助手。"
                + "请使用中文回答，语气专业、简洁、友好。";
        return doAgentChat(systemPrompt, message);
    }

    /**
     * Agent 对话（可注入系统提示词）
     *
     * @param systemPrompt 系统提示词
     * @param message      用户输入
     * @return 回复
     */
    public String doAgentChat(String systemPrompt, String message) {
        try {
            ChatCompletionsRequest req = new ChatCompletionsRequest();
            req.setModel("deepseek-v3");
            req.setStream(false);
            Message[] messages = new Message[2];
            Message systemMessage = new Message();
            systemMessage.setRole("system");
            systemMessage.setContent(systemPrompt);
            messages[0] = systemMessage;
            Message userMessage = new Message();
            userMessage.setRole("user");
            userMessage.setContent(message);
            messages[1] = userMessage;
            req.setMessages(messages);
            ChatCompletionsResponse resp = deepSeekClient.ChatCompletions(req);
            return resp.getChoices()[0].getMessage().getContent();
        } catch (TencentCloudSDKException e) {
            log.error("Agent 对话失败", e);
            throw new BusinessException(ErrorCode.OPERATION_ERROR, "Agent 对话失败");
        }
    }

    /**
     * 真流式 Agent 对话（上游 stream=true，OpenAI 兼容 SSE：choices[].delta.content）
     */
    public String doAgentChatStream(String systemPrompt, String message, Consumer<String> chunkConsumer) {
        if (!streamingEnabled || streamingApiKey == null || streamingApiKey.trim().isEmpty()) {
            String full = doAgentChat(systemPrompt, message);
            chunkConsumer.accept(full);
            return full;
        }
        try {
            String streamed = streamFromCompatibleApi(systemPrompt, message, chunkConsumer);
            if (streamed != null && streamed.length() > 0) {
                return streamed;
            }
        } catch (Exception e) {
            log.warn("兼容流式接口失败，将回退腾讯云 SDK 非流式: {}", e.getMessage());
        }
        String full = doAgentChat(systemPrompt, message);
        chunkConsumer.accept(full);
        return full;
    }

    /**
     * 读取 SSE，解析 OpenAI 兼容格式
     */
    private String streamFromCompatibleApi(String systemPrompt, String message, Consumer<String> chunkConsumer)
            throws Exception {
        String body = "{"
                + "\"model\":\"" + escapeJson(streamingModel) + "\","
                + "\"stream\":true,"
                + "\"messages\":["
                + "{\"role\":\"system\",\"content\":\"" + escapeJson(systemPrompt) + "\"},"
                + "{\"role\":\"user\",\"content\":\"" + escapeJson(message) + "\"}"
                + "]"
                + "}";
        Request request = new Request.Builder()
                .url(streamingBaseUrl)
                .addHeader("Authorization", "Bearer " + streamingApiKey.trim())
                .addHeader("Content-Type", "application/json")
                .post(RequestBody.create(body, MediaType.parse("application/json; charset=utf-8")))
                .build();

        StringBuilder fullAnswer = new StringBuilder();
        try (Response response = okHttpClient.newCall(request).execute()) {
            if (!response.isSuccessful()) {
                String errBody = response.body() != null ? response.body().string() : "";
                log.error("流式 HTTP 失败 code={}, body={}", response.code(), errBody);
                throw new IllegalStateException("流式 HTTP " + response.code() + ": " + errBody);
            }
            if (response.body() == null) {
                throw new IllegalStateException("流式响应体为空");
            }
            BufferedReader reader = new BufferedReader(
                    new InputStreamReader(response.body().byteStream(), StandardCharsets.UTF_8));
            String line;
            while ((line = reader.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty()) {
                    continue;
                }
                if (!line.startsWith("data:")) {
                    continue;
                }
                String data = line.substring(5).trim();
                if ("[DONE]".equals(data)) {
                    break;
                }
                appendDeltaFromSseJson(data, chunkConsumer, fullAnswer);
            }
        }
        return fullAnswer.toString();
    }

    private void appendDeltaFromSseJson(String dataJson, Consumer<String> chunkConsumer, StringBuilder fullAnswer) {
        try {
            JsonObject root = JsonParser.parseString(dataJson).getAsJsonObject();
            if (root.has("error")) {
                JsonElement err = root.get("error");
                String msg = err.isJsonObject() && err.getAsJsonObject().has("message")
                        ? err.getAsJsonObject().get("message").getAsString()
                        : err.toString();
                throw new IllegalStateException("上游错误: " + msg);
            }
            if (!root.has("choices")) {
                return;
            }
            JsonArray choices = root.getAsJsonArray("choices");
            if (choices == null || choices.size() == 0) {
                return;
            }
            JsonObject choice = choices.get(0).getAsJsonObject();
            if (choice.has("delta")) {
                JsonObject delta = choice.getAsJsonObject("delta");
                if (delta.has("content") && !delta.get("content").isJsonNull()) {
                    String piece = delta.get("content").getAsString();
                    if (piece != null && !piece.isEmpty()) {
                        fullAnswer.append(piece);
                        chunkConsumer.accept(piece);
                    }
                }
            } else if (choice.has("message")) {
                JsonObject msgObj = choice.getAsJsonObject("message");
                if (msgObj.has("content") && !msgObj.get("content").isJsonNull()) {
                    String piece = msgObj.get("content").getAsString();
                    if (piece != null && !piece.isEmpty()) {
                        fullAnswer.append(piece);
                        chunkConsumer.accept(piece);
                    }
                }
            }
        } catch (IllegalStateException e) {
            throw e;
        } catch (Exception e) {
            log.debug("跳过无法解析的 SSE 行: {}", dataJson);
        }
    }

    private String escapeJson(String text) {
        if (text == null) {
            return "";
        }
        return text
                .replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n")
                .replace("\r", "\\r");
    }
}
