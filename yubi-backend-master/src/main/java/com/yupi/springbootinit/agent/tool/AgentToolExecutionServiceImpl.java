package com.yupi.springbootinit.agent.tool;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.yupi.springbootinit.agent.tools.BiChartTool;
import com.yupi.springbootinit.model.dto.agent.AgentSessionDiagnostics;
import com.yupi.springbootinit.model.dto.agent.BiAgentToolContext;
import com.yupi.springbootinit.model.entity.User;
import com.yupi.springbootinit.rag.bi.BiRagProperties;
import com.yupi.springbootinit.rag.pipeline.MultiRouteRetrieveAndRerankService;
import com.yupi.springbootinit.agent.memory.AgentSimilarHistoryRetriever;
import com.yupi.springbootinit.agent.core.prompt.ContextSummarizer;
import com.yupi.springbootinit.rag.pipeline.model.RetrievedCandidate;
import com.yupi.springbootinit.utils.agent.PromptTokenLimiter;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import jakarta.annotation.Resource;
import java.util.ArrayList;
import java.util.List;

/**
 * 工具分发：解析 JSON 参数并调用对应 Java 逻辑（与 {@code com.yupi.springbootinit.agent.core.ToolCallingAgent} 的 tools schema 一一对应）。
 *
 * 关键优化：
 * - 工具输出限长统一按 token 预算控制（避免上下文溢出导致偶发失败）
 * - 知识库检索改为多路召回 + 条件 rerank Top3
 * - 溢出内容用摘要压缩兜底
 */
@Service
@Slf4j
public class AgentToolExecutionServiceImpl implements AgentToolExecutionService {

    @Value("${agent.chat.max-similar-context-tokens:320}")
    private int maxSimilarContextTokens;

    @Value("${agent.chat.max-knowledge-total-tokens:480}")
    private int maxKnowledgeTotalTokens;

    @Resource
    private BiChartTool biChartTool;

    @Resource
    private AgentSimilarHistoryRetriever agentSimilarHistoryRetriever;

    @Resource
    private MultiRouteRetrieveAndRerankService retrieveAndRerankService;

    @Resource
    private ContextSummarizer contextSummarizer;

    @Resource
    private BiRagProperties biRagProperties;

    @Override
    public String execute(User loginUser, String toolName, String argumentsJson, BiAgentToolContext ctx) {
        try {
            JsonObject args = JsonParser.parseString(StringUtils.defaultIfBlank(argumentsJson, "{}")).getAsJsonObject();
            Long userId = loginUser.getId();

            if ("queryMilvusSimilarHistory".equals(toolName)) {
                if (ctx == null || ctx.getUserMessageId() == null) {
                    String msg = "（缺少消息上下文，无法检索 Milvus 相似历史）";
                    recordRag(ctx, "milvus_similar_history", "", msg);
                    return msg;
                }
                String q = readQueryArg(args, ctx.getUserMessage());
                String sim = agentSimilarHistoryRetriever.retrieveSimilarContext(loginUser, ctx.getUserMessageId(), q);
                if (StringUtils.isBlank(sim)) {
                    String msg = "（未检索到相似历史对话，或 Milvus 未启用/无向量）";
                    recordRag(ctx, "milvus_similar_history", q, msg);
                    return msg;
                }
                String out = PromptTokenLimiter.truncateToApproxTokens(sim, Math.max(80, maxSimilarContextTokens));
                recordRag(ctx, "milvus_similar_history", q, out);
                return out;
            }

            if ("searchKnowledgeBase".equals(toolName)) {
                if (!biRagProperties.isEnabled()) {
                    String msg = "（知识库未启用）";
                    recordRag(ctx, "knowledge_base", "", msg);
                    return msg;
                }
                String q = readQueryArg(args, ctx != null ? ctx.getUserMessage() : "");
                if (StringUtils.isBlank(q)) {
                    String msg = "（检索语句为空）";
                    recordRag(ctx, "knowledge_base", "", msg);
                    return msg;
                }
                List<RetrievedCandidate> top = retrieveAndRerankService.retrieve(
                        loginUser,
                        ctx != null ? ctx.getUserMessageId() : null,
                        q,
                        null,
                        null
                );
                if (top == null || top.isEmpty()) {
                    String msg = "（知识库未命中相关内容）";
                    recordRag(ctx, "knowledge_base", q, msg);
                    return msg;
                }
                String joined = joinKnowledgeCandidates(top);
                recordRag(ctx, "knowledge_base", q, joined);
                return joined;
            }

            if ("fetchBiChartContext".equals(toolName)) {
                Long chartId = null;
                if (args.has("chartId") && !args.get("chartId").isJsonNull()) {
                    try {
                        chartId = args.get("chartId").getAsLong();
                    } catch (Exception ignored) {
                        chartId = null;
                    }
                }
                if (chartId == null && ctx != null) {
                    chartId = ctx.getChartIdInQuestion();
                }
                String defCtx = biChartTool.buildDefaultChartContextForAgent(loginUser, chartId);
                String um = ctx != null ? ctx.getUserMessage() : "";
                String kwCtx = biChartTool.buildToolContext(loginUser, um, chartId);
                String merged = mergeAgentContext(defCtx, kwCtx);
                return StringUtils.isBlank(merged) ? "（暂无可用图表上下文）" : merged;
            }

            if ("listRecentCharts".equals(toolName)) {
                Integer limit = args.has("limit") && !args.get("limit").isJsonNull() ? args.get("limit").getAsInt() : 5;
                return biChartTool.listRecentCharts(userId, limit);
            }
            if ("summarizeChartStatus".equals(toolName)) {
                return biChartTool.summarizeChartStatus(userId);
            }
            if ("recommendChartType".equals(toolName)) {
                String goal = args.has("goal") && !args.get("goal").isJsonNull() ? args.get("goal").getAsString() : "";
                return biChartTool.recommendChartType(goal);
            }
            if ("queryChartResultTable".equals(toolName)) {
                Long chartId = args.has("chartId") && !args.get("chartId").isJsonNull() ? args.get("chartId").getAsLong() : null;
                return biChartTool.queryChartResultTable(userId, chartId);
            }
            return "未知工具：" + toolName;
        } catch (Exception e) {
            log.warn("tool execution failed, tool={}, err={}", toolName, e.getMessage());
            return "工具执行失败：" + (e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage());
        }
    }

    private static String readQueryArg(JsonObject args, String fallback) {
        if (args != null && args.has("query") && !args.get("query").isJsonNull()) {
            String q = args.get("query").getAsString();
            if (StringUtils.isNotBlank(q)) {
                return q.trim();
            }
        }
        return StringUtils.defaultString(fallback);
    }

    private String joinKnowledgeCandidates(List<RetrievedCandidate> candidates) {
        int budget = Math.max(120, maxKnowledgeTotalTokens);
        int usedTokens = 0;
        List<String> kept = new ArrayList<>();
        List<String> overflow = new ArrayList<>();

        if (candidates != null) {
            for (RetrievedCandidate c : candidates) {
                if (c == null || StringUtils.isBlank(c.getText())) {
                    continue;
                }
                String src = c.getSource() != null ? c.getSource().name() : "KNOWLEDGE";
                String title = StringUtils.defaultString(c.getTitle());
                String block = "【" + src + "】" + title + "\n" + c.getText().trim();
                int tks = PromptTokenLimiter.approxTokens(block);
                if (usedTokens + tks <= budget) {
                    kept.add(block);
                    usedTokens += tks;
                } else {
                    overflow.add(block);
                }
            }
        }

        if (!overflow.isEmpty()) {
            int remain = Math.max(40, budget - usedTokens);
            if (remain > 0) {
                String overflowText = String.join("\n---\n", overflow);
                String summary = contextSummarizer.summarize(overflowText, Math.min(220, remain));
                if (StringUtils.isNotBlank(summary)) {
                    String sumBlock = "【补充上下文摘要（由系统压缩，可能不完整）】\n" + summary.trim();
                    kept.add(PromptTokenLimiter.truncateToApproxTokens(sumBlock, remain));
                }
            }
        }

        if (kept.isEmpty()) {
            return "（知识库内容为空）";
        }
        return PromptTokenLimiter.truncateToApproxTokens(String.join("\n---\n", kept), budget);
    }

    private static String mergeAgentContext(String defaultChartContext, String keywordToolContext) {
        StringBuilder sb = new StringBuilder();
        if (StringUtils.isNotBlank(defaultChartContext)) {
            sb.append(defaultChartContext.trim());
        }
        if (StringUtils.isNotBlank(keywordToolContext)) {
            if (sb.length() > 0) {
                sb.append("\n\n");
            }
            sb.append("【补充查询】\n").append(keywordToolContext.trim());
        }
        return sb.toString();
    }

    private static void recordRag(BiAgentToolContext ctx, String source, String query, String resultPreview) {
        if (ctx == null) {
            return;
        }
        AgentSessionDiagnostics d = ctx.getSessionDiagnostics();
        if (d == null) {
            return;
        }
        d.addRagEvent(source, query, resultPreview);
    }
}

