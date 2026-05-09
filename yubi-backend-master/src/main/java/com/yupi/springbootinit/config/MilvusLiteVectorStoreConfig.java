package com.yupi.springbootinit.config;

import com.yupi.springbootinit.vectorstore.MilvusLiteVectorStore;
import io.milvus.client.MilvusServiceClient;
import io.milvus.param.MetricType;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 会话向量库（替代 Spring AI MilvusVectorStore auto-config 的 vectorStore Bean）。
 */
@Configuration
@ConditionalOnProperty(prefix = "milvus", name = "enabled", havingValue = "true", matchIfMissing = true)
public class MilvusLiteVectorStoreConfig {

    /**
     * 兼容原先 Spring AI 自动配置的 Bean 名称：vectorStore。
     */
    @Bean("vectorStore")
    public VectorStore vectorStore(MilvusServiceClient milvusServiceClient,
                                   EmbeddingModel embeddingModel,
                                   MilvusConfig milvusConfig) {
        return new MilvusLiteVectorStore(
                milvusServiceClient,
                embeddingModel,
                milvusConfig.getCollection(),
                milvusConfig.getDimension(),
                MetricType.IP,
                null,
                null
        );
    }
}

