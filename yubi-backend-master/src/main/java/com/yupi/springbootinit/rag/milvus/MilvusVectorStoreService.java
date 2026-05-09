package com.yupi.springbootinit.rag.milvus;

import com.yupi.springbootinit.rag.milvus.model.SimilarVectorHit;

import java.util.List;

/**
 * Milvus 向量存储：按用户隔离、相似度检索、过期清理（Spring AI {@link org.springframework.ai.vectorstore.VectorStore}）。
 */
public interface MilvusVectorStoreService {

    /**
     * 写入或更新一条消息的向量（主键为 message_id；业务侧保证与 MySQL 一致）。
     * 文本将经 {@link org.springframework.ai.embedding.EmbeddingModel} 嵌入，与检索 query 一致。
     *
     * @param expireAtEpochMillis 过期时间（Unix 毫秒），到期后可被清理任务删除
     */
    void upsertMessageEmbedding(Long messageId, Long userId, String memoryId, String role,
                                String embedText, long expireAtEpochMillis);

    /**
     * 相似检索：仅返回指定 userId 下的向量；结果已按距离过滤并截断 TopK。
     */
    List<SimilarVectorHit> searchSimilarMessages(Long userId, String queryText, int topK);

    /**
     * 物理删除过期向量（expire_at &lt; 给定时间）。
     */
    void deleteVectorsExpiredBefore(long epochMillis);
}

