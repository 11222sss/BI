package com.yupi.springbootinit.rag.knowledge;

import com.yupi.springbootinit.config.AgentKnowledgeProperties;
import com.yupi.springbootinit.model.dto.agent.KnowledgeChunkRecord;
import org.apache.commons.lang3.StringUtils;

import java.util.ArrayList;
import java.util.List;

/**
 * Markdown 切片：按标题/段落粗切，再按字符窗控制 chunk 大小，供 BM25/Prompt 增强使用。
 */
public final class MarkdownKnowledgeChunker {

    private MarkdownKnowledgeChunker() {
    }

    public static List<KnowledgeChunkRecord> chunkDocument(String sourceFile, String markdown,
                                                           long updatedAtMillis, AgentKnowledgeProperties props) {
        if (StringUtils.isBlank(markdown)) {
            return List.of();
        }
        int maxChars = props != null ? props.getMaxChunkChars() : 800;
        int minChars = props != null ? props.getMinChunkChars() : 200;
        double overlapRatio = props != null ? props.getChunkOverlapRatio() : 0.2;

        String[] lines = markdown.split("\\r?\\n");
        String currentSection = "";
        StringBuilder buf = new StringBuilder();
        List<KnowledgeChunkRecord> out = new ArrayList<>();

        for (String line : lines) {
            String l = StringUtils.defaultString(line);
            if (l.startsWith("#")) {
                flushSection(out, sourceFile, currentSection, buf.toString(), updatedAtMillis, maxChars, minChars, overlapRatio);
                currentSection = l.replace("#", "").trim();
                buf.setLength(0);
                continue;
            }
            buf.append(l).append("\n");
        }
        flushSection(out, sourceFile, currentSection, buf.toString(), updatedAtMillis, maxChars, minChars, overlapRatio);
        return out;
    }

    private static void flushSection(List<KnowledgeChunkRecord> out, String sourceFile, String section,
                                     String content, long updatedAtMillis,
                                     int maxChars, int minChars, double overlapRatio) {
        String text = StringUtils.defaultString(content).trim();
        if (text.isEmpty()) {
            return;
        }
        List<String> chunks = windowByChars(text, maxChars, minChars, overlapRatio);
        for (String c : chunks) {
            KnowledgeChunkRecord rec = new KnowledgeChunkRecord();
            rec.setSourceFile(StringUtils.defaultString(sourceFile));
            rec.setSectionTitle(StringUtils.defaultString(section));
            rec.setText(c);
            rec.setUpdatedAtMillis(updatedAtMillis);
            out.add(rec);
        }
    }

    private static List<String> windowByChars(String text, int maxChars, int minChars, double overlapRatio) {
        int max = Math.max(80, maxChars);
        int min = Math.max(40, Math.min(minChars, max));
        int overlap = (int) Math.max(0, Math.min(max - 1, Math.floor(max * Math.max(0.0, Math.min(0.9, overlapRatio)))));

        List<String> out = new ArrayList<>();
        String t = text.trim();
        int i = 0;
        while (i < t.length()) {
            int end = Math.min(t.length(), i + max);
            String chunk = t.substring(i, end).trim();
            if (chunk.length() >= min || i == 0) {
                out.add(chunk);
            }
            if (end >= t.length()) {
                break;
            }
            i = Math.max(i + 1, end - overlap);
        }
        return out;
    }
}

