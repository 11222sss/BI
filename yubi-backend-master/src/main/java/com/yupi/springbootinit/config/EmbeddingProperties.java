package com.yupi.springbootinit.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 语义向量（Embedding）配置：与 Milvus 维度对齐，支持切换模型与兜底策略。
 */
@Data
@Component
@ConfigurationProperties(prefix = "agent.embedding")
public class EmbeddingProperties {

    /**
     * 主链路：tencent（腾讯云 LKEAP GetEmbedding）| hash（仅哈希兜底，用于本地/灾备演练）
     */
    private String provider = "tencent";

    /**
     * 腾讯云 LKEAP 文本向量化模型，需与账号开通能力一致。
     * 常见：bge-base-zh、adp-text-embedding-0.5b 等，以控制台文档为准。
     */
    private String model = "bge-base-zh";

    /**
     * 与 Milvus collection 向量维度一致；请求 API 返回长度不一致时会按策略对齐（截断/补零）。
     */
    private int dimension = 1024;

    /**
     * 单条文本最大字符数（腾讯云接口通常限制 500，超出将截断后再请求）
     */
    private int maxInputChars = 500;

    /**
     * 是否在腾讯云调用失败时自动降级为哈希向量（生产建议 true）
     */
    private boolean fallbackToHashOnError = true;
}
