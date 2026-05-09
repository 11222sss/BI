package com.yupi.springbootinit.api;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.yupi.springbootinit.common.BaseResponse;
import com.yupi.springbootinit.common.ErrorCode;
import com.yupi.springbootinit.common.ResultUtils;
import com.yupi.springbootinit.exception.BusinessException;
import com.yupi.springbootinit.model.dto.agent.AgentChatRequest;
import com.yupi.springbootinit.model.dto.agent.BiAgentRagChatRequest;
import com.yupi.springbootinit.model.entity.User;
import com.yupi.springbootinit.rag.bi.BiAnalyticsRagChatService;
import com.yupi.springbootinit.service.UserService;
import com.yupi.springbootinit.service.agent.BiAgentService;
import com.yupi.springbootinit.service.bi.ChatConversationService;
import org.apache.commons.lang3.StringUtils;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;

@RestController
@RequestMapping("/agent")
public class AgentController {

    @Resource
    private BiAgentService biAgentService;

    @Resource
    private UserService userService;

    @Resource
    private BiAnalyticsRagChatService biAnalyticsRagChatService;

    @Resource
    private ChatConversationService chatConversationService;

    /**
     * 与前端约定：首次可用任意占位 memoryId；服务端解析/创建会话后通过本头返回真实会话主键，前端应持久化并在后续请求原样传回，否则每轮都是新会话、短期记忆始终为空。
     */
    public static final String HEADER_CONVERSATION_ID = "X-Conversation-Id";

    /**
     * Agent 对话
     */
    @PostMapping("/chat")
    public BaseResponse<String> chat(@RequestBody AgentChatRequest agentChatRequest, HttpServletRequest request,
            HttpServletResponse httpResponse) {
        if (agentChatRequest == null || StringUtils.isBlank(agentChatRequest.getMessage())) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "消息不能为空");
        }
        User loginUser = userService.getLoginUser(request);
        Long conversationId = chatConversationService.getOrCreateConversation(loginUser.getId(), agentChatRequest.getMemoryId());
        httpResponse.setHeader(HEADER_CONVERSATION_ID, String.valueOf(conversationId));
        String answer = biAgentService.chat(
                loginUser,
                String.valueOf(conversationId),
                agentChatRequest.getMessage().trim()
        );
        return ResultUtils.success(extractNaturalLanguage(answer));
    }

    /**
     * Agent 流式对话（标准 SSE）：每段正文包成 data: …\\n\\n，Content-Type 为 text/event-stream。
     * 说明：实际接口为 /api/agent/chat/stream（视网关前缀而定）。
     */
    @PostMapping(value = "/chat/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public ResponseEntity<StreamingResponseBody> chatStream(@RequestBody AgentChatRequest agentChatRequest,
            HttpServletRequest request) {
        if (agentChatRequest == null || StringUtils.isBlank(agentChatRequest.getMessage())) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "消息不能为空");
        }
        User loginUser = userService.getLoginUser(request);
        Long conversationId = chatConversationService.getOrCreateConversation(loginUser.getId(), agentChatRequest.getMemoryId());
        final String resolvedMemoryId = String.valueOf(conversationId);
        final String message = agentChatRequest.getMessage().trim();

        StreamingResponseBody body = outputStream -> {
            try (OutputStreamWriter writer = new OutputStreamWriter(outputStream, StandardCharsets.UTF_8)) {
                biAgentService.chatStream(loginUser, resolvedMemoryId, message, chunk -> {
                    try {
                        if (chunk != null && !chunk.isEmpty()) {
                            writeSseDataEvent(writer, outputStream, chunk);
                        }
                    } catch (Exception ignored) {
                        // 客户端断开等
                    }
                });
            } catch (Exception e) {
                try {
                    String msg = e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName();
                    writeSseDataEvent(
                            new OutputStreamWriter(outputStream, StandardCharsets.UTF_8),
                            outputStream,
                            "\n[服务提示] " + msg + "\n");
                } catch (Exception ignored) {
                    // ignore
                }
            }
        };

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(new MediaType("text", "event-stream", StandardCharsets.UTF_8));
        headers.setCacheControl("no-cache, no-transform");
        headers.add("X-Accel-Buffering", "no");
        headers.add(HEADER_CONVERSATION_ID, String.valueOf(conversationId));
        return ResponseEntity.ok().headers(headers).body(body);
    }

    /**
     * SSE：一个事件内可多行 {@code data: }；正文中的换行拆成多行 data，事件以空行结束。
     */
    private static void writeSseDataEvent(OutputStreamWriter writer, OutputStream rawOut, String payload)
            throws IOException {
        if (payload == null) {
            return;
        }
        String normalized = payload.replace("\r\n", "\n").replace("\r", "\n");
        String[] lines = normalized.split("\n", -1);
        for (String line : lines) {
            writer.write("data: ");
            writer.write(line);
            writer.write("\n");
        }
        writer.write("\n");
        writer.flush();
        rawOut.flush();
    }

    /**
     * BI 分析 RAG 专用对话（Milvus 检索 + 查询重写），不经过图表工具链。
     */
    @PostMapping("/chat/rag")
    public BaseResponse<String> chatRag(@RequestBody BiAgentRagChatRequest request, HttpServletRequest httpRequest) {
        if (request == null || StringUtils.isBlank(request.getMessage())) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "消息不能为空");
        }
        userService.getLoginUser(httpRequest);
        String chatId = StringUtils.isNotBlank(request.getChatId()) ? request.getChatId() : "rag-default";
        String answer = biAnalyticsRagChatService.doChatWithRag(
                request.getMessage().trim(),
                chatId,
                request.getDomain(),
                request.getType());
        return ResultUtils.success(answer);
    }

    private String extractNaturalLanguage(String rawAnswer) {
        if (StringUtils.isBlank(rawAnswer)) {
            return "";
        }
        String text = rawAnswer.trim();
        if (!(text.startsWith("{") && text.endsWith("}"))) {
            return rawAnswer;
        }
        try {
            JsonObject obj = JsonParser.parseString(text).getAsJsonObject();
            if (!obj.has("role") || !obj.has("content") || obj.get("content").isJsonNull()) {
                return rawAnswer;
            }
            if (!"assistant".equalsIgnoreCase(obj.get("role").getAsString())) {
                return rawAnswer;
            }
            return obj.get("content").getAsString();
        } catch (Exception e) {
            return rawAnswer;
        }
    }
}

