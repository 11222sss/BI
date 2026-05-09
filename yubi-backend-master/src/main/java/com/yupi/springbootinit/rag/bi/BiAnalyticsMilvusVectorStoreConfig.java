package com.yupi.springbootinit.rag.bi;

import com.yupi.springbootinit.config.MilvusConfig;
import com.yupi.springbootinit.vectorstore.MilvusLiteVectorStore;
import com.yupi.springbootinit.rag.embedding.EmbeddingService;
import io.milvus.client.MilvusServiceClient;
import io.milvus.param.MetricType;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * BI 分析知识库专用 Milvus 集合（1536 维，IP 度量，HNSW），与会话向量库隔离。
 * Bean 类型声明为 {@link VectorStore}，避免与自动配置的 {@link MilvusVectorStore} 会话 Bean 冲突。
 */
@Configuration
@ConditionalOnProperty(prefix = "milvus", name = "enabled", havingValue = "true", matchIfMissing = true)
public class BiAnalyticsMilvusVectorStoreConfig {

    @Bean("biAnalyticsEmbeddingModel")
    public EmbeddingModel biAnalyticsEmbeddingModel(
            EmbeddingService embeddingService,
            BiRagProperties biRagProperties) {
        return new BiAnalyticsEmbeddingModel(
                embeddingService,
                biRagProperties.getSourceEmbeddingDimension(),
                biRagProperties.getEmbeddingDimension());
    }

    @Bean("biAnalyticsVectorStore")
    public VectorStore biAnalyticsVectorStore(
            MilvusServiceClient milvusServiceClient,
            @Qualifier("biAnalyticsEmbeddingModel") EmbeddingModel embeddingModel,
            BiRagProperties biRagProperties,
            MilvusConfig milvusConfig) {
        return new MilvusLiteVectorStore(
                milvusServiceClient,
                embeddingModel,
                biRagProperties.getMilvusCollection(),
                biRagProperties.getEmbeddingDimension(),
                MetricType.IP,
                null,
                null
        );
    }
}
