package com.yupi.springbootinit.rag.pipeline.model;

/**
 * 候选来源：多路召回用。
 */
public enum RetrievalSource {
    VECTOR_KNOWLEDGE,
    BM25_KNOWLEDGE,
    SIMILAR_HISTORY
}

