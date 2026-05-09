package com.yupi.springbootinit.rag.bi;

import org.apache.commons.lang3.StringUtils;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.Filter;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

import jakarta.annotation.Resource;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 检索：重写问句 →（可选 domain/type 过滤）→ Milvus 余弦相似度 → 阈值与 TopK。
 */
@Service
public class BiAnalyticsRagRetriever {

    @Resource
    private BiAnalyticsQueryRewriter queryRewriter;

    @Resource
    private BiRagProperties biRagProperties;

    @Resource
    @Qualifier("biAnalyticsVectorStore")
    private VectorStore biAnalyticsVectorStore;

    /**
     * @param domain 可空：不按 domain 过滤
     * @param type   可空：不按 type 过滤
     */
    public List<String> retrieve(String query, int topK, String domain, String type) {
        List<Document> docs = retrieveDocuments(query, topK, domain, type);
        if (docs == null || docs.isEmpty()) {
            return List.of();
        }
        return docs.stream()
                .map(Document::getText)
                .filter(StringUtils::isNotBlank)
                .collect(Collectors.toCollection(ArrayList::new));
    }

    /**
     * 返回带 score / metadata 的原始 Document，供多路召回与精排使用。
     *
     * @param domain 可空：不按 domain 过滤
     * @param type   可空：不按 type 过滤
     */
    public List<Document> retrieveDocuments(String query, int topK, String domain, String type) {
        if (StringUtils.isBlank(query)) {
            return List.of();
        }
        String q = queryRewriter.doQueryRewrite(query.trim());
        int k = topK > 0 ? topK : biRagProperties.getTopK();
        double threshold = biRagProperties.getSimilarityThreshold();

        SearchRequest.Builder b = SearchRequest.builder()
                .query(q)
                .topK(k)
                .similarityThreshold(threshold);
        Filter.Expression filter = BiAnalyticsRagFilterExpressions.buildExpression(domain, type);
        if (filter != null) {
            b.filterExpression(filter);
        }
        List<Document> docs = biAnalyticsVectorStore.similaritySearch(b.build());
        if (docs == null || docs.isEmpty()) {
            return List.of();
        }
        return docs;
    }

}
