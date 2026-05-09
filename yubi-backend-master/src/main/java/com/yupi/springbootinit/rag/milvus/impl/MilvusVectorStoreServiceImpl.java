package com.yupi.springbootinit.rag.milvus.impl;

import com.yupi.springbootinit.config.MilvusConfig;
import com.yupi.springbootinit.rag.milvus.MilvusVectorStoreService;
import com.yupi.springbootinit.rag.milvus.model.SimilarVectorHit;
import org.apache.commons.lang3.StringUtils;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import jakarta.annotation.Resource;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 使用 Spring AI {@link MilvusVectorStore}（元数据过滤 + 相似度检索）。
 */
@Service
@ConditionalOnProperty(prefix = "milvus", name = "enabled", havingValue = "true", matchIfMissing = true)
public class MilvusVectorStoreServiceImpl implements MilvusVectorStoreService {

    /** 会话向量集合（Spring AI 自动配置的 {@code vectorStore}），与 BI RAG 的 {@code biAnalyticsVectorStore} 区分 */
    @Resource
    @Qualifier("vectorStore")
    private VectorStore milvusVectorStore;

    @Resource
    private MilvusConfig milvusConfig;

    @Override
    public void upsertMessageEmbedding(Long messageId, Long userId, String memoryId, String role,
                                       String embedText, long expireAtEpochMillis) {
        if (messageId == null || userId == null || StringUtils.isBlank(embedText)) {
            return;
        }
        String id = String.valueOf(messageId);
        milvusVectorStore.delete(List.of(id));
        Map<String, Object> meta = new HashMap<>();
        meta.put("user_id", userId);
        meta.put("memory_id", StringUtils.defaultString(memoryId));
        meta.put("role", StringUtils.defaultString(role));
        meta.put("expire_at", expireAtEpochMillis);
        Document doc = Document.builder()
                .id(id)
                .text(embedText)
                .metadata(meta)
                .build();
        milvusVectorStore.add(List.of(doc));
    }

    @Override
    public List<SimilarVectorHit> searchSimilarMessages(Long userId, String queryText, int topK) {
        if (userId == null || StringUtils.isBlank(queryText)) {
            return new ArrayList<>();
        }
        int k = topK <= 0 ? (milvusConfig.getTopK() == null ? 5 : milvusConfig.getTopK()) : topK;
        float maxDist = milvusConfig.getMaxCosineDistance() == null ? 0.85f : milvusConfig.getMaxCosineDistance();
        double minSimilarity = Math.max(0.0, Math.min(1.0, 1.0 - maxDist));

        SearchRequest request = SearchRequest.builder()
                .query(queryText)
                .topK(k)
                .similarityThreshold(minSimilarity)
                .filterExpression(new FilterExpressionBuilder().eq("user_id", userId).build())
                .build();

        List<Document> docs = milvusVectorStore.similaritySearch(request);
        if (docs == null) {
            return new ArrayList<>();
        }
        List<SimilarVectorHit> hits = new ArrayList<>();
        for (Document doc : docs) {
            if (doc.getId() == null) {
                continue;
            }
            try {
                long mid = Long.parseLong(doc.getId());
                Double score = doc.getScore();
                double sim = score == null ? 0.0 : score;
                float dist = (float) (1.0 - sim);
                hits.add(new SimilarVectorHit(mid, dist));
            } catch (NumberFormatException ignored) {
                // skip
            }
        }
        return hits;
    }

    @Override
    public void deleteVectorsExpiredBefore(long epochMillis) {
        milvusVectorStore.delete(new FilterExpressionBuilder().lt("expire_at", epochMillis).build());
    }
}

