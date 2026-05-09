package com.yupi.springbootinit.rag.embedding.impl;

import com.tencentcloudapi.lkeap.v20240522.LkeapClient;
import com.tencentcloudapi.lkeap.v20240522.models.EmbeddingObject;
import com.tencentcloudapi.lkeap.v20240522.models.GetEmbeddingRequest;
import com.tencentcloudapi.lkeap.v20240522.models.GetEmbeddingResponse;
import com.yupi.springbootinit.config.EmbeddingProperties;
import com.yupi.springbootinit.rag.embedding.EmbeddingService;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;

import jakarta.annotation.Resource;
import java.util.ArrayList;
import java.util.List;

/**
 * 生产级语义向量：优先调用腾讯云 LKEAP {@code GetEmbedding}，失败或未启用时走哈希兜底。
 * <p>
 * 模型名通过配置 {@code agent.embedding.model} 切换；维度以 {@link #embed(String, int)} 入参为准，
 * 并与 {@code agent.embedding.dimension}、Milvus 配置保持一致。
 */
@Slf4j
@Service
public class SemanticEmbeddingService implements EmbeddingService {

    @Resource
    private LkeapClient deepSeekClient;

    @Resource
    private EmbeddingProperties embeddingProperties;

    @Resource
    private HashEmbeddingFallbackService hashEmbeddingFallbackService;

    @Override
    public List<Float> embed(String text, int dimension) {
        int dim = dimension > 0 ? dimension : embeddingProperties.getDimension();
        if ("hash".equalsIgnoreCase(StringUtils.trimToEmpty(embeddingProperties.getProvider()))) {
            return hashEmbeddingFallbackService.embed(text, dim);
        }
        try {
            return embedViaTencent(text, dim);
        } catch (Exception e) {
            if (embeddingProperties.isFallbackToHashOnError()) {
                log.warn("Tencent GetEmbedding failed, fallback to hash embedding: {}", e.getMessage());
                return hashEmbeddingFallbackService.embed(text, dim);
            }
            throw new IllegalStateException("Tencent GetEmbedding failed", e);
        }
    }

    private List<Float> embedViaTencent(String text, int dimension) throws Exception {
        String input = truncate(text, embeddingProperties.getMaxInputChars());
        GetEmbeddingRequest req = new GetEmbeddingRequest();
        req.setModel(embeddingProperties.getModel());
        req.setInputs(new String[]{input});

        GetEmbeddingResponse resp = deepSeekClient.GetEmbedding(req);
        if (resp == null || resp.getData() == null || resp.getData().length == 0) {
            throw new IllegalStateException("GetEmbedding returned empty data");
        }
        EmbeddingObject first = resp.getData()[0];
        if (first == null) {
            throw new IllegalStateException("GetEmbedding first item is null");
        }
        return alignDimension(toFloatList(first.getEmbedding()), dimension);
    }

    /**
     * 兼容 SDK 返回 Float[] / float[] / Double[] / double[] 等类型。
     */
    private static List<Float> toFloatList(Object embedding) {
        if (embedding == null) {
            return new ArrayList<>();
        }
        if (embedding instanceof Float[]) {
            Float[] arr = (Float[]) embedding;
            List<Float> list = new ArrayList<>(arr.length);
            for (Float f : arr) {
                list.add(f != null ? f : 0f);
            }
            return list;
        }
        if (embedding instanceof float[]) {
            float[] arr = (float[]) embedding;
            List<Float> list = new ArrayList<>(arr.length);
            for (float v : arr) {
                list.add(v);
            }
            return list;
        }
        if (embedding instanceof Double[]) {
            Double[] arr = (Double[]) embedding;
            List<Float> list = new ArrayList<>(arr.length);
            for (Double d : arr) {
                list.add(d != null ? d.floatValue() : 0f);
            }
            return list;
        }
        if (embedding instanceof double[]) {
            double[] arr = (double[]) embedding;
            List<Float> list = new ArrayList<>(arr.length);
            for (double v : arr) {
                list.add((float) v);
            }
            return list;
        }
        throw new IllegalStateException("Unsupported embedding type: " + embedding.getClass().getName());
    }

    /**
     * 将 API 返回维度对齐到 Milvus 所需维度：过长截断，过短末尾补 0。
     */
    private static List<Float> alignDimension(List<Float> raw, int targetDim) {
        if (raw == null) {
            raw = new ArrayList<>();
        }
        if (raw.size() == targetDim) {
            return raw;
        }
        List<Float> out = new ArrayList<>(targetDim);
        for (int i = 0; i < targetDim; i++) {
            if (i < raw.size()) {
                out.add(raw.get(i));
            } else {
                out.add(0f);
            }
        }
        return out;
    }

    private static String truncate(String text, int maxChars) {
        if (maxChars <= 0 || text == null) {
            return "";
        }
        String t = text.trim();
        if (t.length() <= maxChars) {
            return t;
        }
        return t.substring(0, maxChars);
    }
}

