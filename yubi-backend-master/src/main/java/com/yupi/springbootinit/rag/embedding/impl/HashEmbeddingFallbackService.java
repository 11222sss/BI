package com.yupi.springbootinit.rag.embedding.impl;

import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;

/**
 * 哈希兜底向量：确定性、无外部依赖，语义质量弱于真实 Embedding，仅作降级链路。
 */
@Component
public class HashEmbeddingFallbackService {

    /**
     * 将文本映射为指定维度的浮点向量（SHA-256 字节循环映射到 [-1,1]）。
     */
    public List<Float> embed(String text, int dimension) {
        int dim = Math.max(1, dimension);
        byte[] bytes = StringUtils.defaultString(text).getBytes(StandardCharsets.UTF_8);
        byte[] hash = sha256(bytes);
        List<Float> vec = new ArrayList<>(dim);
        for (int i = 0; i < dim; i++) {
            int b = hash[i % hash.length] & 0xff;
            float v = (b / 127.5f) - 1.0f;
            vec.add(v);
        }
        return vec;
    }

    private byte[] sha256(byte[] input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return md.digest(input);
        } catch (Exception e) {
            return new byte[]{0};
        }
    }
}

