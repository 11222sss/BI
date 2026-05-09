package com.yupi.springbootinit.service.agent;

import java.util.List;

/**
 * BI 分析 RAG：Milvus 向量检索（指标口径 / SQL 模板 / 分析方法 / 报告规范），用于 System Prompt 增强。
 */
public interface BiAgentRagService {

    /**
     * @param topK 召回条数；≤0 时用 {@code agent.bi-rag.top-k}
     */
    List<String> retrieveTopChunks(String query, int topK);

    /**
     * 按业务域、类型过滤后检索。
     *
     * @param domain 可空：不按 domain 过滤
     * @param type   可空：不按 type 过滤
     */
    List<String> retrieveTopChunks(String query, int topK, String domain, String type);
}
