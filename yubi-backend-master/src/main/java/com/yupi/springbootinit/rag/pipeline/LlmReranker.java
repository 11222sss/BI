package com.yupi.springbootinit.rag.pipeline;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.yupi.springbootinit.integration.client.AiManager;
import com.yupi.springbootinit.rag.pipeline.config.AgentRetrievalProperties;
import com.yupi.springbootinit.rag.pipeline.model.RetrievedCandidate;
import com.yupi.springbootinit.utils.agent.PromptTokenLimiter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/**
 * LLM rerank：对候选 TopM 打分排序，输出 TopK=3。
 * <p>
 * 降低偶发：超时/解析失败/返回不完整时降级为融合排序。
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class LlmReranker {

    private final AgentRetrievalProperties props;
    private final AiManager aiManager;

    public List<RetrievedCandidate> rerankOrFallback(String query, List<RetrievedCandidate> fusedTopM) {
        if (!props.isRerankEnabled() || fusedTopM == null || fusedTopM.isEmpty()) {
            return topKByFusedPublic(fusedTopM, props.getRerankTopK());
        }
        try {
            List<RetrievedCandidate> reranked = callWithTimeout(query, fusedTopM);
            if (reranked != null && !reranked.isEmpty()) {
                return reranked;
            }
        } catch (Exception e) {
            log.debug("LLM rerank failed: {}", e.getMessage());
        }
        return topKByFusedPublic(fusedTopM, props.getRerankTopK());
    }

    private List<RetrievedCandidate> callWithTimeout(String query, List<RetrievedCandidate> fusedTopM) throws Exception {
        long timeoutMs = Math.max(200L, props.getRerankTimeoutMs());
        CompletableFuture<List<RetrievedCandidate>> fut = CompletableFuture.supplyAsync(() -> doRerankOnce(query, fusedTopM));
        return fut.get(timeoutMs, TimeUnit.MILLISECONDS);
    }

    private List<RetrievedCandidate> doRerankOnce(String query, List<RetrievedCandidate> fusedTopM) {
        String systemPrompt = """
                你是一个检索精排器（reranker）。
                任务：给定用户 query 和候选片段列表 candidates，为每个候选打相关性分数 score（0-100，越大越相关），并返回按 score 降序排序的结果。
                约束：
                - 只输出一个合法 JSON 对象，不要输出任何额外文本、Markdown、代码块。
                - JSON Schema: {"rerank":[{"id":"string","score":number}]}，rerank 数组长度必须等于 candidates 数量。
                - score 必须是 0-100 的整数。
                - 只基于 query 与 candidates 文本判断相关性；不要编造候选不存在的信息。
                """.trim();

        String userPrompt = buildUserPrompt(query, fusedTopM);

        // 降低不确定性：失败重试 1 次（常见是 JSON 不合法）
        for (int attempt = 0; attempt < 2; attempt++) {
            String raw = aiManager.doAgentChat(systemPrompt, userPrompt);
            List<RetrievedCandidate> out = parseAndApply(raw, fusedTopM);
            if (out != null && !out.isEmpty()) {
                return out;
            }
        }
        return List.of();
    }

    private String buildUserPrompt(String query, List<RetrievedCandidate> fusedTopM) {
        StringBuilder sb = new StringBuilder();
        sb.append("query: ").append(StringUtils.defaultString(query)).append("\n");
        sb.append("candidates:\n");
        int idx = 0;
        for (RetrievedCandidate c : fusedTopM) {
            if (c == null || c.getId() == null) {
                continue;
            }
            String text = PromptTokenLimiter.truncateToApproxTokens(StringUtils.defaultString(c.getText()), 220);
            String title = StringUtils.defaultString(c.getTitle());
            sb.append("- id: ").append(c.getId()).append("\n");
            sb.append("  source: ").append(c.getSource() != null ? c.getSource().name() : "").append("\n");
            sb.append("  title: ").append(title.replace("\n", " ")).append("\n");
            sb.append("  text: ").append(text.replace("\n", " ")).append("\n");
            idx++;
            if (idx >= 50) {
                break;
            }
        }
        return sb.toString().trim();
    }

    private List<RetrievedCandidate> parseAndApply(String raw, List<RetrievedCandidate> fusedTopM) {
        String s = StringUtils.defaultString(raw).trim();
        if (s.isEmpty()) {
            return null;
        }
        String extracted = extractJsonObject(s);
        if (StringUtils.isBlank(extracted)) {
            return null;
        }
        try {
            JsonObject obj = JsonParser.parseString(extracted).getAsJsonObject();
            if (!obj.has("rerank") || !obj.get("rerank").isJsonArray()) {
                return null;
            }
            JsonArray arr = obj.getAsJsonArray("rerank");
            Map<String, Integer> scoreMap = new HashMap<>();
            for (JsonElement el : arr) {
                if (!el.isJsonObject()) {
                    continue;
                }
                JsonObject item = el.getAsJsonObject();
                if (!item.has("id") || !item.has("score")) {
                    continue;
                }
                String id = item.get("id").getAsString();
                int score = item.get("score").getAsInt();
                score = Math.max(0, Math.min(100, score));
                scoreMap.put(id, score);
            }
            if (scoreMap.isEmpty()) {
                return null;
            }
            List<RetrievedCandidate> copy = new ArrayList<>();
            for (RetrievedCandidate c : fusedTopM) {
                if (c == null || c.getId() == null) {
                    continue;
                }
                Integer sc = scoreMap.get(c.getId());
                if (sc != null) {
                    c.setRerankScore(sc);
                } else {
                    c.setRerankScore(0);
                }
                copy.add(c);
            }
            copy.sort(Comparator.comparingInt((RetrievedCandidate c) -> c.getRerankScore() == null ? 0 : c.getRerankScore()).reversed());
            return topK(copy, props.getRerankTopK());
        } catch (Exception e) {
            return null;
        }
    }

    private static String extractJsonObject(String text) {
        int start = text.indexOf('{');
        int end = text.lastIndexOf('}');
        if (start < 0 || end <= start) {
            return null;
        }
        return text.substring(start, end + 1);
    }

    public static List<RetrievedCandidate> topKByFusedPublic(List<RetrievedCandidate> fusedTopM, int k) {
        if (fusedTopM == null || fusedTopM.isEmpty()) {
            return List.of();
        }
        List<RetrievedCandidate> copy = new ArrayList<>(fusedTopM);
        copy.sort(Comparator.comparingDouble((RetrievedCandidate c) ->
                c.getFusedScore() == null ? 0.0d : c.getFusedScore()).reversed());
        return topK(copy, k);
    }

    private static List<RetrievedCandidate> topK(List<RetrievedCandidate> list, int k) {
        int kk = k <= 0 ? 3 : k;
        if (list.size() <= kk) {
            return list;
        }
        return list.subList(0, kk);
    }
}

