package com.yupi.springbootinit.agent.core.orchestration;

import com.yupi.springbootinit.agent.core.ToolCallingAgent;
import com.yupi.springbootinit.agent.tools.BiChartTool;
import com.yupi.springbootinit.config.AgentBiFlowProperties;
import com.yupi.springbootinit.config.MilvusConfig;
import com.yupi.springbootinit.model.dto.agent.AgentSessionDiagnostics;
import com.yupi.springbootinit.model.dto.agent.BiAgentToolContext;
import com.yupi.springbootinit.model.entity.User;
import com.yupi.springbootinit.agent.memory.AgentBiMemoryService;
import com.yupi.springbootinit.agent.memory.persistence.AgentConversationPersistenceService;
import com.yupi.springbootinit.agent.core.prompt.AgentPromptComposer;
import com.yupi.springbootinit.rag.milvus.MilvusVectorStoreService;
import com.yupi.springbootinit.service.bi.ChatConversationService;
import org.apache.commons.lang3.StringUtils;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.stereotype.Service;

import jakarta.annotation.Resource;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Agent 调度核心：Redis/MySQL 记忆、Prompt、工具循环、同步 Redis 与异步 MySQL、Milvus 关键片段向量。
 */
@Service
public class AgentOrchestrationServiceImpl implements AgentOrchestrationService {

    private static final String NO_CHART_HINT = "您当前还没有可用的图表。请先在智能 BI 中创建并完成图表分析任务后，再来提问；我会根据您最新图表的结论为您解答。";

    private static final Pattern CHART_ID_PATTERN = Pattern.compile("(?:图表\\s*id\\s*[:：]?\\s*|chart[_\\s-]*id\\s*[:：]?\\s*)(\\d+)", Pattern.CASE_INSENSITIVE);
    private static final Pattern PURE_NUMBER_PATTERN = Pattern.compile("\\b(\\d{3,20})\\b");

    @Resource
    private AgentBiMemoryService agentBiMemoryService;

    @Resource
    private ChatConversationService chatConversationService;

    @Resource
    private AgentBiFlowProperties agentBiFlowProperties;

    @Resource
    private BiChartTool biChartTool;

    @Resource
    private ToolCallingAgent toolCallingAgent;

    @Resource
    private MilvusVectorStoreService milvusVectorStoreService;

    @Resource
    private MilvusConfig milvusConfig;

    @Resource
    private AgentPromptComposer agentPromptComposer;

    @Resource
    private AgentConversationPersistenceService agentConversationPersistenceService;

    @Override
    public String chat(User loginUser, String memoryId, String userMessage) {
        Long conversationId = chatConversationService.getOrCreateConversation(loginUser.getId(), memoryId);
        String memoryKey = String.valueOf(conversationId);
        List<Message> prior = new ArrayList<>(agentBiMemoryService.getRecentHistory(loginUser.getId(), conversationId));

        Long userMsgId = agentConversationPersistenceService.persistIfEnabled(loginUser, conversationId, "user", userMessage, null);
        String userVectorText = buildVectorInputForUser(prior, userMessage);
        upsertEmbedding(userMsgId, loginUser, memoryKey, "user", userVectorText);

        if (!biChartTool.hasCharts(loginUser.getId())) {
            List<Message> snapshot = copyMessages(prior);
            String answer = NO_CHART_HINT;
            agentBiMemoryService.appendTurn(loginUser.getId(), conversationId, userMessage, answer);
            Long assistantId = agentConversationPersistenceService.persistIfEnabled(loginUser, conversationId, "assistant", answer, null);
            String assistantVec = buildVectorInputForAssistant(snapshot, userMessage, answer);
            upsertEmbedding(assistantId, loginUser, memoryKey, "assistant", assistantVec);
            return NO_CHART_HINT;
        }

        Long chartIdInQuestion = extractChartId(userMessage);
        AgentSessionDiagnostics diag = new AgentSessionDiagnostics();
        BiAgentToolContext ctx = new BiAgentToolContext(userMsgId, userMessage, chartIdInQuestion);
        ctx.setSessionDiagnostics(diag);

        String systemPromptRaw = agentPromptComposer.buildUnifiedSystemPrompt();
        String userPromptRaw = agentPromptComposer.buildUserPrompt(prior, userMessage);
        String[] budget = agentPromptComposer.composeWithTokenBudget(systemPromptRaw, userPromptRaw);
        String systemPrompt = budget[0];
        String userPrompt = budget[1];

        String answer = StringUtils.defaultString(toolCallingAgent.chat(loginUser, systemPrompt, userPrompt, ctx));
        List<Message> snapshot = copyMessages(prior);
        agentBiMemoryService.appendTurn(loginUser.getId(), conversationId, userMessage, answer);
        Long assistantId = agentConversationPersistenceService.persistIfEnabled(loginUser, conversationId, "assistant", answer,
                diag.toThoughtText(), diag.toToolInfoJson(), diag.toRagInfoJson(), estimateApproxTokens(answer));
        String assistantVec = buildVectorInputForAssistant(snapshot, userMessage, answer);
        upsertEmbedding(assistantId, loginUser, memoryKey, "assistant", assistantVec);
        return answer;
    }

    @Override
    public String chatStream(User loginUser, String memoryId, String userMessage, Consumer<String> chunkConsumer) {
        Long conversationId = chatConversationService.getOrCreateConversation(loginUser.getId(), memoryId);
        String memoryKey = String.valueOf(conversationId);
        List<Message> prior = new ArrayList<>(agentBiMemoryService.getRecentHistory(loginUser.getId(), conversationId));

        Long userMsgId = agentConversationPersistenceService.persistIfEnabled(loginUser, conversationId, "user", userMessage, null);
        String userVectorText = buildVectorInputForUser(prior, userMessage);
        upsertEmbedding(userMsgId, loginUser, memoryKey, "user", userVectorText);

        if (!biChartTool.hasCharts(loginUser.getId())) {
            chunkConsumer.accept(NO_CHART_HINT);
            List<Message> snapshot = copyMessages(prior);
            String answer = NO_CHART_HINT;
            agentBiMemoryService.appendTurn(loginUser.getId(), conversationId, userMessage, answer);
            Long assistantId = agentConversationPersistenceService.persistIfEnabled(loginUser, conversationId, "assistant", answer, null);
            String assistantVec = buildVectorInputForAssistant(snapshot, userMessage, answer);
            upsertEmbedding(assistantId, loginUser, memoryKey, "assistant", assistantVec);
            return NO_CHART_HINT;
        }

        Long chartIdInQuestion = extractChartId(userMessage);
        AgentSessionDiagnostics diag = new AgentSessionDiagnostics();
        BiAgentToolContext ctx = new BiAgentToolContext(userMsgId, userMessage, chartIdInQuestion);
        ctx.setSessionDiagnostics(diag);

        String systemPromptRaw = agentPromptComposer.buildUnifiedSystemPrompt();
        String userPromptRaw = agentPromptComposer.buildUserPrompt(prior, userMessage);
        String[] budget = agentPromptComposer.composeWithTokenBudget(systemPromptRaw, userPromptRaw);
        String systemPrompt = budget[0];
        String userPrompt = budget[1];

        String answer = StringUtils.defaultString(toolCallingAgent.chatStream(loginUser, systemPrompt, userPrompt, ctx, chunkConsumer));
        List<Message> snapshot = copyMessages(prior);
        agentBiMemoryService.appendTurn(loginUser.getId(), conversationId, userMessage, answer);
        Long assistantId = agentConversationPersistenceService.persistIfEnabled(loginUser, conversationId, "assistant", answer,
                diag.toThoughtText(), diag.toToolInfoJson(), diag.toRagInfoJson(), estimateApproxTokens(answer));
        String assistantVec = buildVectorInputForAssistant(snapshot, userMessage, answer);
        upsertEmbedding(assistantId, loginUser, memoryKey, "assistant", assistantVec);
        return answer;
    }

    private void upsertEmbedding(Long messageId, User loginUser, String memoryId, String role, String embedText) {
        if (messageId == null || loginUser == null || loginUser.getId() == null) {
            return;
        }
        String truncated = truncateForMilvusEmbedding(embedText);
        long expireAt = computeExpireAtEpochMillis();
        milvusVectorStoreService.upsertMessageEmbedding(messageId, loginUser.getId(), memoryId, role, truncated, expireAt);
    }

    private String truncateForMilvusEmbedding(String embedText) {
        int max = agentBiFlowProperties.getMilvusEmbedMaxChars();
        if (max <= 0 || embedText == null) {
            return "";
        }
        String s = embedText.trim();
        if (s.length() <= max) {
            return s;
        }
        int keep = Math.max(0, max - 24);
        return s.substring(0, keep) + "\n...(向量摘要已截断)...";
    }

    private long computeExpireAtEpochMillis() {
        int days = milvusConfig.getVectorTtlDays() == null ? 30 : milvusConfig.getVectorTtlDays();
        return System.currentTimeMillis() + Duration.ofDays(days).toMillis();
    }

    private String buildVectorInputForUser(List<Message> history, String userMessage) {
        String ctx = formatLastNRounds(history, 2);
        StringBuilder sb = new StringBuilder();
        if (StringUtils.isNotBlank(ctx)) {
            sb.append(ctx).append("\n");
        }
        sb.append("user: ").append(StringUtils.defaultString(userMessage));
        return sb.toString().trim();
    }

    private String buildVectorInputForAssistant(List<Message> historyBeforeCurrentTurn, String userMessage, String answer) {
        String ctx = formatLastNRounds(historyBeforeCurrentTurn, 2);
        StringBuilder sb = new StringBuilder();
        if (StringUtils.isNotBlank(ctx)) {
            sb.append(ctx).append("\n");
        }
        sb.append("user: ").append(StringUtils.defaultString(userMessage)).append("\n");
        sb.append("assistant: ").append(StringUtils.defaultString(answer));
        return sb.toString().trim();
    }

    private String formatLastNRounds(List<Message> history, int rounds) {
        if (history == null || history.isEmpty() || rounds <= 0) {
            return "";
        }
        int take = Math.min(history.size(), rounds * 2);
        int from = history.size() - take;
        StringBuilder sb = new StringBuilder();
        for (int i = from; i < history.size(); i++) {
            Message it = history.get(i);
            sb.append(roleOf(it)).append(": ").append(textOf(it)).append("\n");
        }
        return sb.toString().trim();
    }

    private static String roleOf(Message m) {
        if (m instanceof UserMessage) {
            return "user";
        }
        if (m instanceof AssistantMessage) {
            return "assistant";
        }
        return "assistant";
    }

    private static String textOf(Message m) {
        if (m instanceof UserMessage u) {
            return u.getText() != null ? u.getText() : "";
        }
        if (m instanceof AssistantMessage a) {
            return a.getText() != null ? a.getText() : "";
        }
        return "";
    }

    private List<Message> copyMessages(List<Message> history) {
        List<Message> copy = new ArrayList<>();
        if (history == null) {
            return copy;
        }
        for (Message h : history) {
            if (h instanceof UserMessage u) {
                copy.add(new UserMessage(u.getText() != null ? u.getText() : ""));
            } else if (h instanceof AssistantMessage a) {
                copy.add(new AssistantMessage(StringUtils.defaultString(a.getText())));
            }
        }
        return copy;
    }

    private Long extractChartId(String text) {
        if (StringUtils.isBlank(text)) {
            return null;
        }
        Matcher matcher = CHART_ID_PATTERN.matcher(text);
        if (matcher.find()) {
            return parseLongSafely(matcher.group(1));
        }
        Matcher pureNumMatcher = PURE_NUMBER_PATTERN.matcher(text);
        if (pureNumMatcher.find()) {
            return parseLongSafely(pureNumMatcher.group(1));
        }
        return null;
    }

    private Long parseLongSafely(String value) {
        try {
            return Long.parseLong(value);
        } catch (Exception e) {
            return null;
        }
    }

    /** 粗略 token 估算（约 4 字符 1 token），用于落库 chat_message.tokens */
    private static Integer estimateApproxTokens(String text) {
        if (text == null) {
            return null;
        }
        int n = Math.max(1, text.length() / 4);
        return n;
    }
}

