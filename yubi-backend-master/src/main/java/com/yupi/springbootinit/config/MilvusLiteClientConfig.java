package com.yupi.springbootinit.config;

import io.milvus.client.MilvusServiceClient;
import io.milvus.param.ConnectParam;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Milvus Lite 2.2.x 客户端（直接使用 milvus-sdk-java，不依赖 Spring AI MilvusVectorStore）。
 */
@Configuration
@ConditionalOnProperty(prefix = "milvus", name = "enabled", havingValue = "true", matchIfMissing = true)
public class MilvusLiteClientConfig {

    @Bean
    public MilvusServiceClient milvusServiceClient(MilvusConfig milvusConfig) {
        ConnectParam connectParam = ConnectParam.newBuilder()
                .withHost(milvusConfig.getHost())
                .withPort(milvusConfig.getPort())
                .build();
        return new MilvusServiceClient(connectParam);
    }
}

