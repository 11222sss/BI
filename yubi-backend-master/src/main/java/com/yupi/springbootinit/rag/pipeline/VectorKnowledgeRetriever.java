package com.yupi.springbootinit.rag.pipeline;

import com.yupi.springbootinit.rag.bi.BiAnalyticsRagRetriever;
import com.yupi.springbootinit.rag.bi.BiRagProperties;
import com.yupi.springbootinit.rag.pipeline.model.RetrievedCandidate;
import com.yupi.springbootinit.rag.pipeline.model.RetrievalSource;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.ai.document.Document;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 知识库向量召回（Milvus BI RAG）。
 */
@Component
@RequiredArgsConstructor
public class VectorKnowledgeRetriever {

    private final BiAnalyticsRagRetriever biAnalyticsRagRetriever;
    private final BiRagProperties biRagProperties;

    public List<RetrievedCandidate> retrieve(String query, int topN, String domain, String type) {
        if (StringUtils.isBlank(query) || !biRagProperties.isEnabled()) {
            return List.of();
        }
        int k = topN > 0 ? topN : 30;
        List<Document> docs = biAnalyticsRagRetriever.retrieveDocuments(query, k, domain, type);
        if (docs == null || docs.isEmpty()) {
            return List.of();
        }
        List<RetrievedCandidate> out = new ArrayList<>();
        int rank = 1;
        for (Document d : docs) {
            if (d == null) {
                continue;
            }
            String id = d.getId() != null ? d.getId() : ("vector@" + rank);
            String text = StringUtils.defaultString(d.getText());
            if (StringUtils.isBlank(text)) {
                continue;
            }
            Map<String, Object> meta = d.getMetadata() != null ? new HashMap<>(d.getMetadata()) : new HashMap<>();
            Double sim = d.getScore(); // Spring AI Milvus: score 通常为 similarity（0~1）
            String title = buildTitleFromMeta(meta, "BI知识库");
            out.add(RetrievedCandidate.builder()
                    .id(id)
                    .source(RetrievalSource.VECTOR_KNOWLEDGE)
                    .title(title)
                    .text(text)
                    .metadata(meta)
                    .rankInSource(rank)
                    .vectorSimilarity(sim)
                    .build());
            rank++;
            if (rank > k) {
                break;
            }
        }
        return out;
    }

    private static String buildTitleFromMeta(Map<String, Object> meta, String fallback) {
        if (meta == null || meta.isEmpty()) {
            return fallback;
        }
        Object type = meta.get("type");
        Object metric = meta.get("metric");
        String t = type == null ? "" : String.valueOf(type);
        String m = metric == null ? "" : String.valueOf(metric);
        StringBuilder sb = new StringBuilder();
        if (StringUtils.isNotBlank(t)) {
            sb.append(t);
        }
        if (StringUtils.isNotBlank(m)) {
            if (sb.length() > 0) {
                sb.append(" | ");
            }
            sb.append(m);
        }
        return sb.length() == 0 ? fallback : sb.toString();
    }
}

