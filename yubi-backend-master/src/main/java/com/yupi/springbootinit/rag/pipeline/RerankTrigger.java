package com.yupi.springbootinit.rag.pipeline;

import com.yupi.springbootinit.rag.pipeline.config.AgentRetrievalProperties;
import com.yupi.springbootinit.rag.pipeline.model.RetrievedCandidate;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Locale;

/**
 * LLM rerank 条件触发器：候选足够多 / 向量置信度不高 / 命中关键意图。
 */
@Component
public class RerankTrigger {

    private final AgentRetrievalProperties props;

    public RerankTrigger(AgentRetrievalProperties props) {
        this.props = props;
    }

    public boolean shouldRerank(String query, List<RetrievedCandidate> fusedTopM) {
        if (!props.isRerankEnabled()) {
            return false;
        }
        if (fusedTopM == null || fusedTopM.isEmpty()) {
            return false;
        }
        if (fusedTopM.size() >= props.getRerankMinCandidates()) {
            return true;
        }
        if (vectorConfidenceLow(fusedTopM)) {
            return true;
        }
        return hitIntentKeyword(query);
    }

    private boolean vectorConfidenceLow(List<RetrievedCandidate> fused) {
        // 取融合列表中前两条“向量召回”候选的 similarity
        Double top1 = null;
        Double top2 = null;
        for (RetrievedCandidate c : fused) {
            if (c == null || c.getVectorSimilarity() == null) {
                continue;
            }
            if (top1 == null) {
                top1 = c.getVectorSimilarity();
            } else {
                top2 = c.getVectorSimilarity();
                break;
            }
        }
        if (top1 == null) {
            return false;
        }
        if (top1 < props.getRerankSimLowThreshold()) {
            return true;
        }
        if (top2 != null && (top1 - top2) < props.getRerankSimGapThreshold()) {
            return true;
        }
        return false;
    }

    private boolean hitIntentKeyword(String query) {
        if (StringUtils.isBlank(query)) {
            return false;
        }
        List<String> keys = props.getRerankIntentKeywords();
        if (keys == null || keys.isEmpty()) {
            return false;
        }
        String q = query.toLowerCase(Locale.ROOT);
        for (String k : keys) {
            if (StringUtils.isBlank(k)) {
                continue;
            }
            if (q.contains(k.toLowerCase(Locale.ROOT))) {
                return true;
            }
        }
        return false;
    }
}

