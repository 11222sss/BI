package com.yupi.springbootinit.rag.pipeline.fusion;

import com.yupi.springbootinit.rag.pipeline.config.AgentRetrievalProperties;
import com.yupi.springbootinit.rag.pipeline.model.RetrievedCandidate;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Reciprocal Rank Fusion（RRF）融合器：适合多路召回合并，不依赖分数归一化。
 */
public final class RrfFusion {

    private RrfFusion() {
    }

    public static List<RetrievedCandidate> fuse(List<RetrievedCandidate> all, AgentRetrievalProperties props) {
        if (all == null || all.isEmpty()) {
            return List.of();
        }
        int k = props != null ? props.getRrfK() : 60;
        double wVec = props != null ? props.getWeightVector() : 1.0d;
        double wBm = props != null ? props.getWeightBm25() : 1.0d;
        double wHis = props != null ? props.getWeightHistory() : 0.7d;

        Map<String, RetrievedCandidate> merged = new HashMap<>();
        for (RetrievedCandidate c : all) {
            if (c == null || c.getId() == null) {
                continue;
            }
            merged.putIfAbsent(c.getId(), c);
            RetrievedCandidate m = merged.get(c.getId());
            // 合并多路分数（保留已有字段）
            if (m.getVectorSimilarity() == null) {
                m.setVectorSimilarity(c.getVectorSimilarity());
            }
            if (m.getBm25Score() == null) {
                m.setBm25Score(c.getBm25Score());
            }
            if (m.getMetadata() == null || m.getMetadata().isEmpty()) {
                m.setMetadata(c.getMetadata());
            }
            if (m.getTitle() == null || m.getTitle().isBlank()) {
                m.setTitle(c.getTitle());
            }
            if (m.getText() == null || m.getText().isBlank()) {
                m.setText(c.getText());
            }
        }

        for (RetrievedCandidate c : all) {
            if (c == null || c.getId() == null || c.getRankInSource() == null) {
                continue;
            }
            double w = switch (c.getSource()) {
                case VECTOR_KNOWLEDGE -> wVec;
                case BM25_KNOWLEDGE -> wBm;
                case SIMILAR_HISTORY -> wHis;
            };
            double add = w / (k + c.getRankInSource());
            RetrievedCandidate m = merged.get(c.getId());
            if (m == null) {
                continue;
            }
            double cur = m.getFusedScore() == null ? 0.0d : m.getFusedScore();
            m.setFusedScore(cur + add);
        }

        List<RetrievedCandidate> out = new ArrayList<>(merged.values());
        out.sort(Comparator.comparingDouble((RetrievedCandidate c) ->
                c.getFusedScore() == null ? 0.0d : c.getFusedScore()).reversed());
        return out;
    }
}

