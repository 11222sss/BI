package com.yupi.springbootinit.utils.bi;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.apache.commons.lang3.StringUtils;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * data_analysis_result.metrics：存 goal、chartType、sourceCsv、execMessage、pipelineStatus（与旧 chart.status 字符串对齐）。
 */
public final class BiChartMetricsJson {

    public static final String KEY_GOAL = "goal";
    public static final String KEY_CHART_TYPE = "chartType";
    public static final String KEY_SOURCE_CSV = "sourceCsv";
    public static final String KEY_EXEC_MESSAGE = "execMessage";
    public static final String KEY_PIPELINE_STATUS = "pipelineStatus";

    private BiChartMetricsJson() {
    }

    private static final com.google.gson.Gson GSON = new com.google.gson.Gson();

    public static String buildWithPipeline(String goal, String chartType, String sourceCsv, String execMessage,
            String pipelineStatus) {
        Map<String, String> m = new LinkedHashMap<>();
        putIfPresent(m, KEY_GOAL, goal);
        putIfPresent(m, KEY_CHART_TYPE, chartType);
        putIfPresent(m, KEY_SOURCE_CSV, sourceCsv);
        putIfPresent(m, KEY_EXEC_MESSAGE, execMessage);
        putIfPresent(m, KEY_PIPELINE_STATUS, pipelineStatus);
        return GSON.toJson(m);
    }

    private static void putIfPresent(Map<String, String> m, String k, String v) {
        if (v != null) {
            m.put(k, v);
        }
    }

    public static Map<String, String> parseToMap(String json) {
        Map<String, String> m = new LinkedHashMap<>();
        if (StringUtils.isBlank(json)) {
            return m;
        }
        try {
            JsonObject o = JsonParser.parseString(json).getAsJsonObject();
            for (String key : o.keySet()) {
                if (o.get(key).isJsonPrimitive()) {
                    m.put(key, o.get(key).getAsString());
                } else {
                    m.put(key, o.get(key).toString());
                }
            }
        } catch (Exception ignored) {
            // ignore
        }
        return m;
    }

    public static String mergePipeline(String existingJson, String pipelineStatus) {
        Map<String, String> m = parseToMap(existingJson);
        if (pipelineStatus != null) {
            m.put(KEY_PIPELINE_STATUS, pipelineStatus);
        }
        return GSON.toJson(m);
    }

    public static String mergeFailure(String existingJson, String pipelineStatus, String execMessage) {
        Map<String, String> m = parseToMap(existingJson);
        if (pipelineStatus != null) {
            m.put(KEY_PIPELINE_STATUS, pipelineStatus);
        }
        if (execMessage != null) {
            m.put(KEY_EXEC_MESSAGE, execMessage);
        }
        return GSON.toJson(m);
    }

    public static String mergeGoalAndChartType(String existingJson, String goal, String chartType) {
        Map<String, String> m = parseToMap(existingJson);
        if (goal != null) {
            m.put(KEY_GOAL, goal);
        }
        if (chartType != null) {
            m.put(KEY_CHART_TYPE, chartType);
        }
        return GSON.toJson(m);
    }

    public static String readGoal(String metricsJson) {
        return parseToMap(metricsJson).get(KEY_GOAL);
    }

    public static String readChartType(String metricsJson) {
        return parseToMap(metricsJson).get(KEY_CHART_TYPE);
    }

    public static String readSourceCsv(String metricsJson) {
        return parseToMap(metricsJson).get(KEY_SOURCE_CSV);
    }

    public static String readExecMessage(String metricsJson) {
        return parseToMap(metricsJson).get(KEY_EXEC_MESSAGE);
    }

    public static String readPipelineStatus(String metricsJson) {
        return parseToMap(metricsJson).get(KEY_PIPELINE_STATUS);
    }
}
