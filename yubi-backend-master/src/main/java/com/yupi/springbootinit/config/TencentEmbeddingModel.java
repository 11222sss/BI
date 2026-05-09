package com.yupi.springbootinit.config;

import com.yupi.springbootinit.rag.embedding.EmbeddingService;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.Embedding;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;

import jakarta.annotation.Resource;
import java.util.ArrayList;
import java.util.List;

/**
 * 将现有 {@link EmbeddingService}（腾讯云 / 哈希兜底）接入 Spring AI {@link EmbeddingModel}，
 * 供 Milvus {@link org.springframework.ai.vectorstore.VectorStore} 写入与检索时生成向量。
 */
@Primary
@Component
public class TencentEmbeddingModel implements EmbeddingModel {

    @Resource
    private EmbeddingService embeddingService;

    @Value("${agent.embedding.dimension:1024}")
    private int dimension;

    @Override
    public float[] embed(Document document) {
        String text = document != null && document.getText() != null ? document.getText() : "";
        List<Float> floats = embeddingService.embed(text, dimension);
        float[] vec = new float[floats.size()];
        for (int j = 0; j < floats.size(); j++) {
            vec[j] = floats.get(j);
        }
        return vec;
    }

    @Override
    public EmbeddingResponse call(EmbeddingRequest request) {
        List<Embedding> out = new ArrayList<>();
        List<String> inputs = request.getInstructions();
        for (int i = 0; i < inputs.size(); i++) {
            String text = inputs.get(i) != null ? inputs.get(i) : "";
            List<Float> floats = embeddingService.embed(text, dimension);
            float[] vec = new float[floats.size()];
            for (int j = 0; j < floats.size(); j++) {
                vec[j] = floats.get(j);
            }
            out.add(new Embedding(vec, i));
        }
        return new EmbeddingResponse(out);
    }
}
