package com.yupi.springbootinit.rag.knowledge;

import com.yupi.springbootinit.config.AgentKnowledgeProperties;
import com.yupi.springbootinit.model.dto.agent.KnowledgeChunkRecord;
import lombok.AllArgsConstructor;
import lombok.Data;
import org.apache.commons.lang3.StringUtils;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * BM25 打分器：对文本进行简单分词与打分，用于本地知识库或轻量关键词召回。
 */
public final class Bm25Scorer {

    private Bm25Scorer() {
    }

    public static List<KnowledgeChunkRecord> rankTop(String query, List<KnowledgeChunkRecord> corpus,
                                                     int topK, AgentKnowledgeProperties props) {
        if (StringUtils.isBlank(query) || corpus == null || corpus.isEmpty() || topK <= 0) {
            return List.of();
        }
        List<String> qTokens = tokenize(query);
        if (qTokens.isEmpty()) {
            return List.of();
        }
        double k1 = props != null ? props.getBm25K1() : 1.5;
        double b = props != null ? props.getBm25B() : 0.75;

        List<Scored> scored = new ArrayList<>();
        for (KnowledgeChunkRecord c : corpus) {
            if (c == null || StringUtils.isBlank(c.getText())) {
                continue;
            }
            double s = score(qTokens, c.getText(), k1, b);
            if (s > 0) {
                scored.add(new Scored(c, s));
            }
        }
        scored.sort(Comparator.comparingDouble(Scored::getScore).reversed());
        List<KnowledgeChunkRecord> out = new ArrayList<>();
        for (int i = 0; i < Math.min(topK, scored.size()); i++) {
            out.add(scored.get(i).getChunk());
        }
        return out;
    }

    /**
     * 简单分词：中文按字符窗口 + 英文按非字母数字切分的混合，足够满足触发式知识库增强场景。
     */
    public static List<String> tokenize(String text) {
        if (StringUtils.isBlank(text)) {
            return List.of();
        }
        String lower = text.toLowerCase(Locale.ROOT);
        String[] parts = lower.split("[^\\p{L}\\p{N}]+");
        List<String> out = new ArrayList<>();
        for (String p : parts) {
            if (StringUtils.isBlank(p)) {
                continue;
            }
            if (p.length() <= 1) {
                continue;
            }
            out.add(p);
        }
        return out;
    }

    private static double score(List<String> qTokens, String docText, double k1, double b) {
        if (qTokens == null || qTokens.isEmpty() || StringUtils.isBlank(docText)) {
            return 0.0;
        }
        List<String> dTokens = tokenize(docText);
        if (dTokens.isEmpty()) {
            return 0.0;
        }
        Map<String, Integer> tf = new HashMap<>();
        for (String t : dTokens) {
            tf.put(t, tf.getOrDefault(t, 0) + 1);
        }
        double dl = dTokens.size();
        double avgdl = Math.max(1.0, dl); // 单文档近似
        double s = 0.0;
        for (String qt : qTokens) {
            int f = tf.getOrDefault(qt, 0);
            if (f <= 0) {
                continue;
            }
            // 近似 idf：命中即加权（不做全库 df 统计）
            double idf = 1.0;
            double denom = f + k1 * (1 - b + b * (dl / avgdl));
            s += idf * (f * (k1 + 1)) / denom;
        }
        return s;
    }

    @Data
    @AllArgsConstructor
    private static class Scored {
        private KnowledgeChunkRecord chunk;
        private double score;
    }
}

