package com.yupi.springbootinit.rag.embedding;

import java.util.List;

/**
 * 文本向量化服务。默认实现为 {@link com.yupi.springbootinit.rag.embedding.impl.SemanticEmbeddingService}
 *（腾讯云 LKEAP + 哈希兜底）；可通过 {@code agent.embedding.provider} / {@code agent.embedding.model} 切换链路。
 */
public interface EmbeddingService {

    /**
     * 将文本编码为浮点向量。
     *
     * @param text      输入文本（通常已由调用方控制业务含义）
     * @param dimension 目标维度，应与 Milvus collection 及 {@code milvus.dimension} 一致（如 1024）
     * @return 长度等于 dimension 的向量
     */
    List<Float> embed(String text, int dimension);
}

