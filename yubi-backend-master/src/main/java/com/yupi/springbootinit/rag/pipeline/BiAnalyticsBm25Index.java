package com.yupi.springbootinit.rag.pipeline;

import com.yupi.springbootinit.rag.bi.BiAnalyticsDocumentLoader;
import com.yupi.springbootinit.rag.knowledge.Bm25Scorer;
import com.yupi.springbootinit.rag.pipeline.model.RetrievedCandidate;
import com.yupi.springbootinit.rag.pipeline.model.RetrievalSource;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.ai.document.Document;
import org.springframework.stereotype.Component;

import jakarta.annotation.PostConstruct;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

/**
 * BI 知识库 BM25 关键词召回索引（与 Milvus 知识同源，做多路召回用）。
 * <p>
 * 轻量实现：启动时从 classpath 加载 chunk，内存 BM25 打分。
 */
@Component
@Slf4j
public class BiAnalyticsBm25Index {

    private final BiAnalyticsDocumentLoader documentLoader;

    private final AtomicReference<List<Document>> corpus = new AtomicReference<>(Collections.emptyList());

    public BiAnalyticsBm25Index(BiAnalyticsDocumentLoader documentLoader) {
        this.documentLoader = documentLoader;
    }

    @PostConstruct
    public void init() {
        try {
            List<Document> docs = documentLoader.loadAll();
            corpus.set(Collections.unmodifiableList(docs));
            log.info("BiAnalyticsBm25Index loaded {} chunks", docs.size());
        } catch (Exception e) {
            log.warn("BiAnalyticsBm25Index init failed: {}", e.getMessage());
            corpus.set(Collections.emptyList());
        }
    }

    public List<RetrievedCandidate> retrieve(String query, int topN) {
        if (StringUtils.isBlank(query) || topN <= 0) {
            return List.of();
        }
        List<Document> docs = corpus.get();
        if (docs.isEmpty()) {
            return List.of();
        }
        List<String> qTokens = Bm25Scorer.tokenize(query);
        if (qTokens.isEmpty()) {
            return List.of();
        }

        // 轻量 BM25：复用 tokenize 规则，按文本直接算分（不做全量预计算，降低复杂度）
        List<ScoredDoc> scored = new ArrayList<>();
        int rank = 1;
        for (Document d : docs) {
            if (d == null || StringUtils.isBlank(d.getText())) {
                continue;
            }
            double s = bm25ScoreApprox(qTokens, d.getText());
            if (s > 0) {
                scored.add(new ScoredDoc(d, s));
            }
        }
        scored.sort(Comparator.comparingDouble(ScoredDoc::score).reversed());

        List<RetrievedCandidate> out = new ArrayList<>();
        for (int i = 0; i < Math.min(topN, scored.size()); i++) {
            Document d = scored.get(i).doc();
            double s = scored.get(i).score();
            Map<String, Object> meta = d.getMetadata() != null ? new HashMap<>(d.getMetadata()) : new HashMap<>();
            String title = "BM25关键词";
            out.add(RetrievedCandidate.builder()
                    .id(d.getId() != null ? d.getId() : ("bm25@" + i))
                    .source(RetrievalSource.BM25_KNOWLEDGE)
                    .title(title)
                    .text(d.getText())
                    .metadata(meta)
                    .rankInSource(rank++)
                    .bm25Score(s)
                    .build());
        }
        return out;
    }

    /**
     * 近似 BM25：为避免重实现完整 docFreq/avgdl，这里采用“关键词命中加权”的轻量打分。
     * <p>
     * 目的：作为“多路召回”的补充候选池，后续会被 RRF + LLM rerank 修正。
     */
    private static double bm25ScoreApprox(List<String> qTokens, String docText) {
        if (qTokens == null || qTokens.isEmpty() || StringUtils.isBlank(docText)) {
            return 0.0;
        }
        String lower = docText.toLowerCase();
        double s = 0.0;
        for (String qt : qTokens) {
            if (StringUtils.isBlank(qt)) {
                continue;
            }
            int idx = lower.indexOf(qt);
            if (idx >= 0) {
                // 简单：命中 +1，且越靠前略加成
                s += idx < 200 ? 1.2 : 1.0;
            }
        }
        return s;
    }

    private record ScoredDoc(Document doc, double score) {
    }
}

