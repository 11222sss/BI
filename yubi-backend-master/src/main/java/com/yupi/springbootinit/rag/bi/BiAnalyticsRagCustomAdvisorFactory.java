package com.yupi.springbootinit.rag.bi;

import org.springframework.ai.chat.client.advisor.api.Advisor;
import org.springframework.ai.rag.advisor.RetrievalAugmentationAdvisor;
import org.springframework.ai.rag.retrieval.search.DocumentRetriever;
import org.springframework.ai.rag.retrieval.search.VectorStoreDocumentRetriever;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.Filter;

/**
 * 自定义检索顾问工厂：按 domain、type 过滤 + 余弦相似度阈值 + TopK（参照 yu-ai-agent）。
 */
public final class BiAnalyticsRagCustomAdvisorFactory {

    private BiAnalyticsRagCustomAdvisorFactory() {
    }

    public static Advisor create(
            VectorStore vectorStore,
            String domain,
            String type,
            double similarityThreshold,
            int topK) {
        VectorStoreDocumentRetriever.Builder b = VectorStoreDocumentRetriever.builder()
                .vectorStore(vectorStore)
                .similarityThreshold(similarityThreshold)
                .topK(topK);
        Filter.Expression fe = BiAnalyticsRagFilterExpressions.buildExpression(domain, type);
        if (fe != null) {
            b.filterExpression(fe);
        }
        DocumentRetriever documentRetriever = b.build();
        return RetrievalAugmentationAdvisor.builder()
                .documentRetriever(documentRetriever)
                .queryAugmenter(BiAnalyticsContextualQueryAugmenterFactory.createInstance())
                .build();
    }
}
