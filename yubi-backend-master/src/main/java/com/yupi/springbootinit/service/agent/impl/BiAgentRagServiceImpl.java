package com.yupi.springbootinit.service.agent.impl;

import com.yupi.springbootinit.rag.bi.BiAnalyticsRagRetriever;
import com.yupi.springbootinit.rag.bi.BiRagProperties;
import com.yupi.springbootinit.service.agent.BiAgentRagService;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;

import jakarta.annotation.Resource;
import java.util.ArrayList;
import java.util.List;

/**
 * BI 分析 RAG 实现：Milvus + 元数据过滤 + 查询重写 + 相似度阈值。
 */
@Service
public class BiAgentRagServiceImpl implements BiAgentRagService {

    @Resource
    private BiAnalyticsRagRetriever biAnalyticsRagRetriever;

    @Resource
    private BiRagProperties biRagProperties;

    @Override
    public List<String> retrieveTopChunks(String query, int topK) {
        String domain = StringUtils.trimToNull(biRagProperties.getDefaultDomain());
        String type = StringUtils.trimToNull(biRagProperties.getDefaultType());
        return retrieveTopChunks(query, topK, domain, type);
    }

    @Override
    public List<String> retrieveTopChunks(String query, int topK, String domain, String type) {
        if (!biRagProperties.isEnabled()) {
            return new ArrayList<>();
        }
        return biAnalyticsRagRetriever.retrieve(query, topK, domain, type);
    }
}
