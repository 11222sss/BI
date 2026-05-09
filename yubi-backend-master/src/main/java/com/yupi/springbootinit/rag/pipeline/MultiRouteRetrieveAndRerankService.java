package com.yupi.springbootinit.rag.pipeline;

import com.yupi.springbootinit.model.entity.User;
import com.yupi.springbootinit.rag.pipeline.model.RetrievedCandidate;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 多路召回 + 条件触发 LLM rerank（TopK=3）的统一入口。
 */
@Service
@RequiredArgsConstructor
public class MultiRouteRetrieveAndRerankService {

    private final MultiRouteRetriever multiRouteRetriever;
    private final RerankTrigger rerankTrigger;
    private final LlmReranker llmReranker;

    public List<RetrievedCandidate> retrieve(User loginUser, Long currentMessageId, String query,
                                             String domain, String type) {
        if (StringUtils.isBlank(query)) {
            return List.of();
        }
        List<RetrievedCandidate> fusedTopM = multiRouteRetriever.retrieveAndFuse(loginUser, currentMessageId, query, domain, type);
        if (rerankTrigger.shouldRerank(query, fusedTopM)) {
            return llmReranker.rerankOrFallback(query, fusedTopM);
        }
        // 不触发则直接取融合 TopK（保持稳定，不额外调用模型）
        return LlmReranker.topKByFusedPublic(fusedTopM, 3);
    }
}

