package com.yupi.springbootinit.vectorstore;

import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.Filter;

import java.util.Collections;
import java.util.List;

/**
 * 无 Milvus 时的占位 {@link VectorStore}：检索恒为空，写入为 no-op。
 */
public class NoOpVectorStore implements VectorStore {

    @Override
    public void add(List<Document> documents) {
        // no-op
    }

    @Override
    public void delete(List<String> idList) {
        // no-op
    }

    @Override
    public void delete(Filter.Expression filterExpression) {
        // no-op
    }

    @Override
    public List<Document> similaritySearch(SearchRequest request) {
        return Collections.emptyList();
    }
}
