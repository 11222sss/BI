package com.yupi.springbootinit.rag.bi;

import com.yupi.springbootinit.rag.embedding.EmbeddingService;
import org.springframework.ai.embedding.Embedding;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;

import java.util.ArrayList;
import java.util.List;

/**
 * BI 知识库专用 {@link EmbeddingModel}：在现有 {@link EmbeddingService} 向量后零填充至目标维度（如 1536），
 * 余弦相似度与仅用前 N 维一致。
 */
public class BiAnalyticsEmbeddingModel implements EmbeddingModel {

    private final EmbeddingService embeddingService;
    private final int sourceDimension;
    private final int targetDimension;

    public BiAnalyticsEmbeddingModel(EmbeddingService embeddingService, int sourceDimension, int targetDimension) {
        this.embeddingService = embeddingService;
        this.sourceDimension = sourceDimension;
        this.targetDimension = targetDimension;
    }

    @Override
    public float[] embed(org.springframework.ai.document.Document document) {
        String text = document != null && document.getText() != null ? document.getText() : "";
        List<Float> floats = embeddingService.embed(text, sourceDimension);
        return padToDimension(floats, targetDimension);
    }

    @Override
    public EmbeddingResponse call(EmbeddingRequest request) {
        List<Embedding> out = new ArrayList<>();
        List<String> inputs = request.getInstructions();
        for (int i = 0; i < inputs.size(); i++) {
            String text = inputs.get(i) != null ? inputs.get(i) : "";
            List<Float> floats = embeddingService.embed(text, sourceDimension);
            float[] vec = padToDimension(floats, targetDimension);
            out.add(new Embedding(vec, i));
        }
        return new EmbeddingResponse(out);
    }

    private static float[] padToDimension(List<Float> floats, int dim) {
        float[] vec = new float[dim];
        int n = Math.min(floats.size(), dim);
        for (int j = 0; j < n; j++) {
            vec[j] = floats.get(j);
        }
        return vec;
    }
}
