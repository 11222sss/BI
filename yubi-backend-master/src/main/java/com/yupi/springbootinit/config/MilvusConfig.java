package com.yupi.springbootinit.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * 业务侧 Milvus 检索参数（集合与连接由 Spring AI
 * {@code spring.ai.vectorstore.milvus} 自动配置）。
 */
@Configuration
@ConfigurationProperties(prefix = "milvus")
@Data
public class MilvusConfig {

    /**
     * 为 false 时不连接 Milvus（排除自动配置，会话向量与 BI RAG 检索为空操作），便于本地无向量库时启动。
     */
    private boolean enabled = true;

    private String host = "127.0.0.1";

    private Integer port = 19530;

    /**
     * 与 {@code spring.ai.vectorstore.milvus.collection-name} 保持一致；切换为 Spring AI 后需新建集合。
     */
    private String collection = "agent_chat_embedding_spring_ai";

    private Integer dimension = 1024;

    /** 召回条数上限 */
    private Integer topK = 5;

    /**
     * 会话相似度过滤阈值（历史字段名保留；索引为 IP 时 Spring AI 返回分数语义可能不同，可按召回效果调整）
     */
    private Float maxCosineDistance = 0.85f;

    /** 向量记录 TTL（天），写入 expire_at 用 */
    private Integer vectorTtlDays = 30;

    /** HNSW 建索引参数 M */
    private Integer hnswM = 16;

    /** HNSW 建索引 efConstruction */
    private Integer hnswEfConstruction = 200;

    /** HNSW 查询 ef */
    private Integer hnswSearchEf = 64;

    /**
     * 检索额外参数 JSON（优先级最高）。若旧集合为 IVF 可配置为 {"nprobe":16}
     */
    private String searchExtraParams;

    /** 过期向量清理 cron（默认每小时） */
    private String expireCleanupCron = "0 0 * * * ?";
}
