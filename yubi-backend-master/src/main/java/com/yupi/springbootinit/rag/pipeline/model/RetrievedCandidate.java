package com.yupi.springbootinit.rag.pipeline.model;

import lombok.Builder;
import lombok.Data;

import java.util.Map;

/**
 * 多路召回候选（融合/精排前的统一结构）。
 */
@Data
@Builder
public class RetrievedCandidate {
    /** 去重主键：知识库为 documentId；历史为 messageId */
    private String id;

    private RetrievalSource source;

    /** 展示用标题（章节/来源/role 等） */
    private String title;

    /** 主体文本（可在后续按 token 预算截断/压缩） */
    private String text;

    /** 原始元数据（domain/type/metric/更新时间等） */
    private Map<String, Object> metadata;

    /** 召回路内名次（1-based），用于 RRF */
    private Integer rankInSource;

    /** 向量相似度（0~1），仅 VECTOR_KNOWLEDGE 可能有 */
    private Double vectorSimilarity;

    /** BM25 分数，仅 BM25_KNOWLEDGE 可能有 */
    private Double bm25Score;

    /** 融合分数（RRF） */
    private Double fusedScore;

    /** LLM 精排分（0~100） */
    private Integer rerankScore;
}

