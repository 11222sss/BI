package com.yupi.springbootinit.rag.pipeline;

import com.yupi.springbootinit.model.entity.User;
import com.yupi.springbootinit.rag.bi.BiRagProperties;
import com.yupi.springbootinit.rag.pipeline.config.AgentRetrievalProperties;
import com.yupi.springbootinit.rag.pipeline.fusion.RrfFusion;
import com.yupi.springbootinit.rag.pipeline.model.RetrievedCandidate;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

/**
 * 多路召回入口：向量 + BM25 + 相似历史，并用 RRF 做融合初排。
 */
@Service
@RequiredArgsConstructor
public class MultiRouteRetriever {

    private final AgentRetrievalProperties retrievalProperties;
    private final BiRagProperties biRagProperties;
    private final VectorKnowledgeRetriever vectorKnowledgeRetriever;
    private final BiAnalyticsBm25Index bm25Index;
    private final SimilarHistoryRetriever similarHistoryRetriever;

    /**
     * @param currentMessageId 允许为空（为空则不排除自身）
     */
    public List<RetrievedCandidate> retrieveAndFuse(User loginUser, Long currentMessageId, String query,
                                                    String domain, String type) {
        if (!retrievalProperties.isEnabled() || StringUtils.isBlank(query)) {
            return List.of();
        }
        List<RetrievedCandidate> all = new ArrayList<>();

        String effectiveDomain = StringUtils.trimToNull(domain);
        String effectiveType = StringUtils.trimToNull(type);
        if (effectiveDomain == null) {
            effectiveDomain = StringUtils.trimToNull(biRagProperties.getDefaultDomain());
        }
        if (effectiveType == null) {
            effectiveType = StringUtils.trimToNull(biRagProperties.getDefaultType());
        }

        all.addAll(vectorKnowledgeRetriever.retrieve(query, retrievalProperties.getVectorTopN(), effectiveDomain, effectiveType));
        all.addAll(bm25Index.retrieve(query, retrievalProperties.getBm25TopN()));
        all.addAll(similarHistoryRetriever.retrieve(loginUser, currentMessageId, query, retrievalProperties.getHistoryTopN()));

        List<RetrievedCandidate> fused = RrfFusion.fuse(all, retrievalProperties);
        int m = retrievalProperties.getFusionTopM();
        if (m <= 0 || fused.size() <= m) {
            return fused;
        }
        return fused.subList(0, m);
    }
}

