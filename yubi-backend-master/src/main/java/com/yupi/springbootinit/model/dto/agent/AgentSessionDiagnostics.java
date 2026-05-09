package com.yupi.springbootinit.model.dto.agent;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import org.apache.commons.lang3.StringUtils;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 单次 Agent 对话中收集的工具调用、RAG/Milvus 检索与中间推理，用于落库 chat_message.tool_info / rag_info / thought。
 */
public class AgentSessionDiagnostics {

    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();

    private final List<Map<String, Object>> toolCalls = new ArrayList<>();
    private final List<Map<String, Object>> ragEvents = new ArrayList<>();
    private final List<String> thoughtSegments = new ArrayList<>();

    public void addToolRound(int round, String toolName, String argumentsJson, String outputPreview) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("round", round);
        m.put("tool", toolName);
        m.put("arguments", StringUtils.defaultString(argumentsJson));
        m.put("outputPreview", truncate(outputPreview, 800));
        toolCalls.add(m);
    }

    public void addRagEvent(String source, String query, String resultPreview) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("source", source);
        m.put("query", StringUtils.defaultString(query));
        m.put("resultPreview", truncate(resultPreview, 1200));
        ragEvents.add(m);
    }

    /**
     * 带工具调用的轮次中，模型在 assistant.content 里给出的推理（若有）。
     */
    public void addThoughtSegment(String text) {
        if (StringUtils.isBlank(text)) {
            return;
        }
        thoughtSegments.add(text.trim());
    }

    public String toToolInfoJson() {
        if (toolCalls.isEmpty()) {
            return null;
        }
        return GSON.toJson(toolCalls);
    }

    public String toRagInfoJson() {
        if (ragEvents.isEmpty()) {
            return null;
        }
        return GSON.toJson(ragEvents);
    }

    public String toThoughtText() {
        if (thoughtSegments.isEmpty()) {
            return null;
        }
        return String.join("\n---\n", thoughtSegments);
    }

    public boolean hasAny() {
        return !toolCalls.isEmpty() || !ragEvents.isEmpty() || !thoughtSegments.isEmpty();
    }

    private static String truncate(String s, int max) {
        if (s == null || max <= 0) {
            return "";
        }
        String t = s.trim();
        if (t.length() <= max) {
            return t;
        }
        return t.substring(0, Math.max(0, max - 20)) + "...(截断)";
    }
}
