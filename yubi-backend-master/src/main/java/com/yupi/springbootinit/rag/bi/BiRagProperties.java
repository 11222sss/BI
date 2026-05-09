package com.yupi.springbootinit.rag.bi;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * BI 分析 RAG（Milvus 知识库 + 检索参数）。
 */
@ConfigurationProperties(prefix = "agent.bi-rag")
@Data
public class BiRagProperties {

    /** 是否参与主对话链路中的知识召回 */
    private boolean enabled = true;

    /** 启动时是否将 classpath 文档写入 Milvus */
    private boolean loadOnStartup = true;

    private String classpathPattern = "classpath*:agent/bi-rag/**/*.md";

    /** 与 {@link BiAnalyticsMilvusVectorStoreConfig} 中集合名一致 */
    private String milvusCollection = "bi_analytics_knowledge";

    /** Milvus 与 Embedding 目标维度（余弦；与向量模型一致） */
    private int embeddingDimension = 1536;

    /** 底层腾讯云/哈希 embedding 输出维度，将零填充至 embeddingDimension */
    private int sourceEmbeddingDimension = 1024;

    /** 相似度阈值（余弦相似度，越大越相似） */
    private double similarityThreshold = 0.5;

    private int topK = 3;

    /** 未指定 domain/type 时可选默认过滤（留空表示不按该维度过滤） */
    private String defaultDomain;

    private String defaultType;

    /**
     * 入库前分块：最大块长度（字符数）。超过则按滑动窗口切分。
     */
    private int maxChunkChars = 900;

    /**
     * 入库前分块：最小块长度下限（字符数）。
     */
    private int minChunkChars = 200;

    /**
     * 入库前分块：相邻块重叠比例（0.2 = 20%）。
     */
    private double chunkOverlapRatio = 0.2d;
}
