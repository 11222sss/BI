package com.yupi.springbootinit.rag.bi;

import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.ai.document.Document;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.stereotype.Component;

import jakarta.annotation.Resource;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * 加载 classpath 下 BI 分析知识（指标口径、SQL 模板、分析方法、报告规范），
 * 支持 YAML 风格简单 front matter（domain / type / metric / priority）。
 */
@Component
@Slf4j
public class BiAnalyticsDocumentLoader {

    @Resource
    private BiRagProperties biRagProperties;

    public List<Document> loadAll() throws IOException {
        PathMatchingResourcePatternResolver resolver = new PathMatchingResourcePatternResolver();
        org.springframework.core.io.Resource[] resources =
                resolver.getResources(biRagProperties.getClasspathPattern());
        List<Document> docs = new ArrayList<>();
        for (org.springframework.core.io.Resource resource : resources) {
            if (!resource.isReadable()) {
                continue;
            }
            String filename = resource.getFilename() != null ? resource.getFilename() : "unknown.md";
            byte[] bytes = resource.getInputStream().readAllBytes();
            String raw = new String(bytes, StandardCharsets.UTF_8);
            ParsedDoc parsed = parseFrontMatter(raw, filename);
            Map<String, Object> meta = parsed.metadata();
            meta.put(BiAnalyticsMetadataKeys.DOMAIN,
                    StringUtils.defaultIfBlank((String) meta.get(BiAnalyticsMetadataKeys.DOMAIN), "common"));
            meta.put(BiAnalyticsMetadataKeys.TYPE,
                    StringUtils.defaultIfBlank((String) meta.get(BiAnalyticsMetadataKeys.TYPE), inferTypeFromPath(filename)));
            meta.put(BiAnalyticsMetadataKeys.METRIC,
                    StringUtils.defaultString((String) meta.get(BiAnalyticsMetadataKeys.METRIC)));
            meta.put(BiAnalyticsMetadataKeys.PRIORITY,
                    StringUtils.defaultIfBlank((String) meta.get(BiAnalyticsMetadataKeys.PRIORITY), "0"));
            String baseId = stableId(meta, filename);
            List<Chunk> chunks = splitWithOverlap(parsed.body(), biRagProperties.getMaxChunkChars(),
                    biRagProperties.getMinChunkChars(), biRagProperties.getChunkOverlapRatio());
            for (int i = 0; i < chunks.size(); i++) {
                Chunk c = chunks.get(i);
                Map<String, Object> chunkMeta = new HashMap<>(meta);
                chunkMeta.put("source_file", filename);
                chunkMeta.put("chunk_index", i);
                chunkMeta.put("chunk_start", c.start());
                chunkMeta.put("chunk_end", c.end());
                String id = baseId + ":" + i;
                docs.add(Document.builder()
                        .id(id)
                        .text(c.text())
                        .metadata(chunkMeta)
                        .build());
            }
        }
        log.info("BiAnalyticsDocumentLoader loaded {} documents from {}", docs.size(), biRagProperties.getClasspathPattern());
        return docs;
    }

    private static String inferTypeFromPath(String filename) {
        String f = filename.toLowerCase(Locale.ROOT);
        if (f.contains("sql")) {
            return BiAnalyticsDocumentType.SQL_TEMPLATE.getCode();
        }
        if (f.contains("report")) {
            return BiAnalyticsDocumentType.REPORT_SPEC.getCode();
        }
        if (f.contains("analysis") || f.contains("method")) {
            return BiAnalyticsDocumentType.ANALYSIS_METHOD.getCode();
        }
        return BiAnalyticsDocumentType.METRIC_DEFINITION.getCode();
    }

    private static String stableId(Map<String, Object> meta, String filename) {
        String domain = String.valueOf(meta.getOrDefault(BiAnalyticsMetadataKeys.DOMAIN, ""));
        String type = String.valueOf(meta.getOrDefault(BiAnalyticsMetadataKeys.TYPE, ""));
        String metric = String.valueOf(meta.getOrDefault(BiAnalyticsMetadataKeys.METRIC, ""));
        return UUID.nameUUIDFromBytes((domain + "|" + type + "|" + metric + "|" + filename).getBytes(StandardCharsets.UTF_8)).toString();
    }

    private static List<Chunk> splitWithOverlap(String rawText, int maxChunkChars, int minChunkChars, double overlapRatio) {
        String text = StringUtils.defaultString(rawText).trim();
        if (text.isEmpty()) {
            return List.of();
        }
        int max = Math.max(1, maxChunkChars);
        int min = Math.max(1, Math.min(minChunkChars, max));
        double ratio = overlapRatio;
        if (ratio < 0 || ratio > 0.9d) {
            ratio = 0.2d;
        }
        int overlap = (int) Math.round(max * ratio);
        int step = Math.max(1, max - overlap);
        if (text.length() <= max) {
            return List.of(new Chunk(text, 0, text.length()));
        }
        List<Chunk> out = new ArrayList<>();
        int start = 0;
        while (start < text.length()) {
            int end = Math.min(start + max, text.length());
            // 尾部如果不足 min，则与上一块合并为一个更大的尾块（避免过短碎片）
            if (end < text.length() && (text.length() - end) < min) {
                end = text.length();
            }
            String piece = text.substring(start, end).trim();
            if (StringUtils.isNotBlank(piece)) {
                out.add(new Chunk(piece, start, end));
            }
            if (end >= text.length()) {
                break;
            }
            start = start + step;
        }
        return out;
    }

    private static ParsedDoc parseFrontMatter(String raw, String filename) {
        String text = raw.trim();
        Map<String, Object> meta = new HashMap<>();
        if (!text.startsWith("---")) {
            return new ParsedDoc(meta, text);
        }
        int end = text.indexOf("---", 3);
        if (end <= 0) {
            return new ParsedDoc(meta, text);
        }
        String fm = text.substring(3, end).trim();
        String body = text.substring(end + 3).trim();
        for (String line : fm.split("\n")) {
            int idx = line.indexOf(':');
            if (idx <= 0) {
                continue;
            }
            String key = line.substring(0, idx).trim();
            String val = line.substring(idx + 1).trim();
            if (BiAnalyticsMetadataKeys.DOMAIN.equals(key)
                    || BiAnalyticsMetadataKeys.TYPE.equals(key)
                    || BiAnalyticsMetadataKeys.METRIC.equals(key)
                    || BiAnalyticsMetadataKeys.PRIORITY.equals(key)) {
                meta.put(key, val);
            }
        }
        return new ParsedDoc(meta, body);
    }

    private record ParsedDoc(Map<String, Object> metadata, String body) {
    }

    private record Chunk(String text, int start, int end) {
    }
}
