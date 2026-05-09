package com.yupi.springbootinit.rag.bi;

import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import jakarta.annotation.Resource;
import java.util.List;

/**
 * 启动时将 classpath 知识写入 Milvus（Spring AI MilvusVectorStore）。
 */
@Component
@Order(Ordered.LOWEST_PRECEDENCE)
@Slf4j
public class BiAnalyticsKnowledgeInitializer implements ApplicationRunner {

    @Resource
    private BiRagProperties biRagProperties;

    @Resource
    private BiAnalyticsDocumentLoader documentLoader;

    @Resource
    @Qualifier("biAnalyticsVectorStore")
    private VectorStore biAnalyticsVectorStore;

    @Override
    public void run(ApplicationArguments args) throws Exception {
        if (!biRagProperties.isLoadOnStartup()) {
            return;
        }
        List<Document> docs = documentLoader.loadAll();
        if (docs.isEmpty()) {
            log.warn("BiAnalyticsKnowledgeInitializer: no documents under {}", biRagProperties.getClasspathPattern());
            return;
        }
        biAnalyticsVectorStore.add(docs);
        log.info("BiAnalyticsKnowledgeInitializer: indexed {} chunks into collection {}", docs.size(), biRagProperties.getMilvusCollection());
    }
}
