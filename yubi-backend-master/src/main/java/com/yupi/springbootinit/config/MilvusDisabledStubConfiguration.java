package com.yupi.springbootinit.config;

import com.yupi.springbootinit.vectorstore.NoOpVectorStore;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * {@code milvus.enabled=false} 时提供 BI RAG 所需的 {@code biAnalyticsVectorStore} 占位 Bean。
 */
@Configuration
@ConditionalOnProperty(prefix = "milvus", name = "enabled", havingValue = "false")
public class MilvusDisabledStubConfiguration {

    @Bean("biAnalyticsVectorStore")
    public VectorStore biAnalyticsVectorStore() {
        return new NoOpVectorStore();
    }
}
