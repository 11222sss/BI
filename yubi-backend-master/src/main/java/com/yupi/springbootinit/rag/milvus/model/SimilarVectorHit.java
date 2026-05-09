package com.yupi.springbootinit.rag.milvus.model;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Milvus 向量检索命中项（COSINE 距离越小越相似，具体语义见 {@link com.yupi.springbootinit.config.MilvusConfig#getMaxCosineDistance()}）。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class SimilarVectorHit {

    private Long messageId;

    /**
     * Milvus 返回的距离值（COSINE 度量下通常为 1 - cos_sim，范围约 [0,2]）
     */
    private float distance;
}

