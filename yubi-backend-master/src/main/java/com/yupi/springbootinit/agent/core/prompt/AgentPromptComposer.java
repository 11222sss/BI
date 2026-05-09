package com.yupi.springbootinit.agent.core.prompt;

import com.yupi.springbootinit.config.AgentBiFlowProperties;
import com.yupi.springbootinit.utils.agent.PromptTokenLimiter;
import org.apache.commons.lang3.StringUtils;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import org.springframework.util.StreamUtils;

import jakarta.annotation.Resource;
import java.nio.charset.StandardCharsets;

/**
 * 组装系统提示词、用户侧 Prompt（含历史），并按近似 token 预算截断。
 */
@Component
public class AgentPromptComposer {

    @Resource
    private AgentBiFlowProperties agentBiFlowProperties;

    @Value("${agent.chat.max-user-prompt-chars:1500}")
    private int maxUserPromptChars;

    @Value("${agent.chat.history.max-tokens:1200}")
    private int historyMaxTokens;

    @Value("${agent.chat.history.keep-last-rounds:2}")
    private int historyKeepLastRounds;

    @Value("${agent.chat.history.summary-tokens:260}")
    private int historySummaryTokens;

    @Resource
    private ConversationSummarizer conversationSummarizer;

    /**
     * classpath:agent/bi-react-preface-system.md + 智能 BI 顾问约束（RAG/Milvus 正文由模型在循环内调工具拉取）。
     * 每次调用重新读取，避免仅改 md 未重启时仍用内存缓存旧文案。
     */
    public String buildUnifiedSystemPrompt() {
        String md = loadReactSystemMd();
        String base = buildBaseBiAdvisorPrompt();
        if (StringUtils.isBlank(md)) {
            return base;
        }
        return md.trim() + "\n\n" + base;
    }

    public String buildBaseBiAdvisorPrompt() {
        StringBuilder sb = new StringBuilder();
        sb.append("你是智能 BI 产品中的 AI 分析顾问。");
        sb.append("信息权威顺序为：图表与工具返回的数据 > 本地知识库术语/规则 > 相似历史对话。不得用知识库或历史对话中的数字覆盖图表中的事实数据。");
        sb.append("工具返回的图表结论与数据是你作答的主要事实来源；不得编造其中不存在的数字或字段。");
        sb.append("面向用户的回答应像对话：先给简短结论，再必要时用两三句话解释；总篇幅宜短。");
        sb.append("严禁向用户展示你的内部推理过程，包括但不限于：SQL 或 SQL 模板、ETL/取数步骤、图表类型/可视化选型建议、指标字典式罗列、分步「分析框架」、Markdown 多级标题堆砌。");
        sb.append("若用户明确索要 SQL、图表类型或详细方法论，再单独简要给出，否则一律不写。");
        sb.append("若上下文中图表仍在生成或尚无结果表，用一两句话说明状态并提示用户稍后重试或检查任务，不要展开教程。");
        sb.append("遵守 Chat Completions 语义：需要调用工具时用 tool_calls（content 为 null）；直接回答用户时只用 content 写中文正文，不要在 content 里输出整段 JSON 或自造 message 包裹格式。");
        return sb.toString();
    }

    public String buildUserPrompt(java.util.List<Message> history, String userMessage) {
        String historyText = formatHistoryWithCompression(history);
        StringBuilder sb = new StringBuilder();
        if (StringUtils.isNotBlank(historyText)) {
            sb.append(historyText).append("\n");
        }
        // 与「上文 user」区分，避免模型把「本轮输入」误当成「上一问」
        sb.append("本轮新消息：").append(userMessage);
        return sb.toString().trim();
    }

    private String formatHistoryWithCompression(java.util.List<Message> history) {
        if (history == null || history.isEmpty()) {
            return "";
        }
        String full = formatAllHistory(history);
        int max = Math.max(200, historyMaxTokens);
        if (PromptTokenLimiter.approxTokens(full) <= max) {
            return "以下是最近对话历史：\n" + full.trim();
        }
        int keepRounds = Math.max(1, historyKeepLastRounds);
        String kept = formatLastNRounds(history, keepRounds);
        String older = formatAllHistory(history.subList(0, Math.max(0, history.size() - keepRounds * 2)));
        String summary = conversationSummarizer.summarize(older, Math.max(120, historySummaryTokens));
        StringBuilder sb = new StringBuilder();
        sb.append("以下是最近对话历史（已按 token 预算压缩）：\n");
        if (StringUtils.isNotBlank(summary)) {
            sb.append("【历史摘要记忆】\n").append(summary.trim()).append("\n");
        }
        sb.append("【最近对话原文】\n").append(kept.trim());
        String out = sb.toString().trim();
        // 再兜底截断，防止 summary 偶发过长
        return PromptTokenLimiter.truncateToApproxTokens(out, max);
    }

    private String formatAllHistory(java.util.List<Message> history) {
        StringBuilder sb = new StringBuilder();
        for (Message item : history) {
            sb.append(roleOf(item)).append(": ").append(textOf(item)).append("\n");
        }
        return sb.toString().trim();
    }

    private String formatLastNRounds(java.util.List<Message> history, int rounds) {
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

    /**
     * @return [0]=systemPrompt, [1]=userPrompt（已按 token 预算截断）
     */
    public String[] composeWithTokenBudget(String systemPromptRaw, String userPromptRaw) {
        String userPromptRaw2 = truncateForPrompt(userPromptRaw, maxUserPromptChars);
        int maxTokens = agentBiFlowProperties.getMaxPromptTokens();
        String systemPrompt = PromptTokenLimiter.truncateToApproxTokens(systemPromptRaw, Math.max(400, maxTokens * 2 / 3));
        String userPrompt = PromptTokenLimiter.truncateToApproxTokens(userPromptRaw2, Math.max(200, maxTokens - maxTokens * 2 / 3));
        return new String[] { systemPrompt, userPrompt };
    }

    public String truncateForPrompt(String text, int maxChars) {
        if (maxChars <= 0) {
            return "";
        }
        if (text == null) {
            return "";
        }
        String s = text.trim();
        if (s.length() <= maxChars) {
            return s;
        }
        int keep = Math.max(0, maxChars - 20);
        return s.substring(0, keep) + "\n...(内容过长已截断)...";
    }

    private String loadReactSystemMd() {
        try {
            ClassPathResource res = new ClassPathResource("agent/bi-react-preface-system.md");
            if (res.exists()) {
                return StreamUtils.copyToString(res.getInputStream(), StandardCharsets.UTF_8);
            }
        } catch (Exception ignored) {
            // fall through
        }
        return "";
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
}

