package com.yupi.springbootinit.rag.milvus.impl;

import com.yupi.springbootinit.rag.milvus.MilvusVectorStoreService;
import com.yupi.springbootinit.rag.milvus.model.SimilarVectorHit;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import java.util.Collections;
import java.util.List;

/**
 * 未启用 Milvus 时会话向量链路占位实现。
 */
@Service
@ConditionalOnProperty(prefix = "milvus", name = "enabled", havingValue = "false")
public class NoOpMilvusVectorStoreService implements MilvusVectorStoreService {

    @Override
    public void upsertMessageEmbedding(Long messageId, Long userId, String memoryId, String role,
                                       String embedText, long expireAtEpochMillis) {
        // no-op
    }

    @Override
    public List<SimilarVectorHit> searchSimilarMessages(Long userId, String queryText, int topK) {
        return Collections.emptyList();
    }

    @Override
    public void deleteVectorsExpiredBefore(long epochMillis) {
        // no-op
    }
}

