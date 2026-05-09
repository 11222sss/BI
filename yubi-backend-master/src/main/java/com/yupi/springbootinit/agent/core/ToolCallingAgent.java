package com.yupi.springbootinit.agent.core;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.yupi.springbootinit.common.ErrorCode;
import com.yupi.springbootinit.config.AgentBiFlowProperties;
import com.yupi.springbootinit.exception.BusinessException;
import com.yupi.springbootinit.integration.client.AiManager;
import com.yupi.springbootinit.model.dto.agent.BiAgentToolContext;
import com.yupi.springbootinit.model.entity.User;
import com.yupi.springbootinit.agent.tool.AgentToolExecutionService;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;

import jakarta.annotation.Resource;
import java.util.function.Consumer;

/**
 * 单一 ReAct 循环：OpenAI 兼容 tools/tool_calls，一轮内可交替调用
 * Milvus 相似历史、知识库 RAG、BI 图表上下文，以及原有图表类工具，直到模型不再调用工具或达到轮次上限。
 */
@Component
public class ToolCallingAgent {

    @Resource
    private AgentBiFlowProperties agentBiFlowProperties;

    @Resource
    private AiManager aiManager;

    @Resource
    private AgentToolExecutionService agentToolExecutionService;

    public String chat(User loginUser, String systemPrompt, String userPrompt, BiAgentToolContext ctx) {
        JsonArray messages = new JsonArray();
        messages.add(msg("system", systemPrompt));
        messages.add(msg("user", userPrompt));

        JsonArray tools = buildToolsSchema();
        int maxToolRounds = agentBiFlowProperties.getToolMaxRounds();
        boolean hadToolCalls = false;

        for (int round = 0; round < maxToolRounds; round++) {
            JsonObject assistantMsg = normalizeAssistantMessage(aiManager.doCompatibleChatOnce(messages, tools));
            messages.add(assistantMsg);

            recordAssistantThoughtBeforeTools(assistantMsg, ctx);

            JsonArray toolCalls = assistantMsg.has("tool_calls") ? assistantMsg.getAsJsonArray("tool_calls") : null;
            if (toolCalls == null || toolCalls.size() == 0) {
                String content = assistantMsg.has("content") && !assistantMsg.get("content").isJsonNull()
                        ? assistantMsg.get("content").getAsString()
                        : "";
                if (StringUtils.isNotBlank(content)) {
                    return content;
                }
                if (hadToolCalls) {
                    return forceFinalizeWithoutTools(messages);
                }
                return "";
            }
            hadToolCalls = true;

            for (JsonElement el : toolCalls) {
                if (!el.isJsonObject()) {
                    continue;
                }
                JsonObject call = el.getAsJsonObject();
                String toolCallId = call.has("id") ? call.get("id").getAsString() : "";
                JsonObject fn = call.getAsJsonObject("function");
                if (fn == null) {
                    continue;
                }
                String name = fn.has("name") ? fn.get("name").getAsString() : "";
                String argumentsRaw = fn.has("arguments") ? fn.get("arguments").getAsString() : "{}";
                String output = agentToolExecutionService.execute(loginUser, name, argumentsRaw, ctx);
                if (ctx != null && ctx.getSessionDiagnostics() != null) {
                    ctx.getSessionDiagnostics().addToolRound(round, name, argumentsRaw, output);
                }
                messages.add(toolMsg(toolCallId, output));
            }
        }

        throw new BusinessException(ErrorCode.OPERATION_ERROR, "ReAct 工具循环轮次过多，已中止");
    }

    public String chatStream(User loginUser, String systemPrompt, String userPrompt, BiAgentToolContext ctx,
                             Consumer<String> chunkConsumer) {
        JsonArray messages = new JsonArray();
        messages.add(msg("system", systemPrompt));
        messages.add(msg("user", userPrompt));

        JsonArray tools = buildToolsSchema();
        int maxToolRounds = agentBiFlowProperties.getToolMaxRounds();
        boolean hadToolCalls = false;

        for (int round = 0; round < maxToolRounds; round++) {
            JsonObject assistantMsg = normalizeAssistantMessage(aiManager.doCompatibleChatStreamOnce(messages, tools, chunkConsumer));
            messages.add(assistantMsg);

            recordAssistantThoughtBeforeTools(assistantMsg, ctx);

            JsonArray toolCalls = assistantMsg.has("tool_calls") ? assistantMsg.getAsJsonArray("tool_calls") : null;
            if (toolCalls == null || toolCalls.size() == 0) {
                String content = assistantMsg.has("content") && !assistantMsg.get("content").isJsonNull()
                        ? assistantMsg.get("content").getAsString()
                        : "";
                if (StringUtils.isNotBlank(content)) {
                    return content;
                }
                if (hadToolCalls) {
                    return forceFinalizeWithoutToolsStream(messages, chunkConsumer);
                }
                return "";
            }
            hadToolCalls = true;

            for (JsonElement el : toolCalls) {
                if (!el.isJsonObject()) {
                    continue;
                }
                JsonObject call = el.getAsJsonObject();
                String toolCallId = call.has("id") ? call.get("id").getAsString() : "";
                JsonObject fn = call.getAsJsonObject("function");
                if (fn == null) {
                    continue;
                }
                String name = fn.has("name") ? fn.get("name").getAsString() : "";
                String argumentsRaw = fn.has("arguments") ? fn.get("arguments").getAsString() : "{}";
                String output = agentToolExecutionService.execute(loginUser, name, argumentsRaw, ctx);
                if (ctx != null && ctx.getSessionDiagnostics() != null) {
                    ctx.getSessionDiagnostics().addToolRound(round, name, argumentsRaw, output);
                }
                messages.add(toolMsg(toolCallId, output));
            }
        }

        throw new BusinessException(ErrorCode.OPERATION_ERROR, "ReAct 工具循环轮次过多，已中止");
    }

    /**
     * 兜底：工具执行后模型未给出最终文本时，关闭 tools 再追问一次最终回答。
     */
    private String forceFinalizeWithoutTools(JsonArray messages) {
        JsonArray finalMessages = deepCopy(messages);
        finalMessages.add(msg("user", "请基于以上工具结果直接给出最终回答，不要再调用工具。"));
        JsonObject finalMsg = normalizeAssistantMessage(aiManager.doCompatibleChatOnce(finalMessages, null));
        if (finalMsg != null && finalMsg.has("content") && !finalMsg.get("content").isJsonNull()) {
            String content = finalMsg.get("content").getAsString();
            return StringUtils.defaultString(content);
        }
        return "";
    }

    private String forceFinalizeWithoutToolsStream(JsonArray messages, Consumer<String> chunkConsumer) {
        JsonArray finalMessages = deepCopy(messages);
        finalMessages.add(msg("user", "请基于以上工具结果直接给出最终回答，不要再调用工具。"));
        JsonObject finalMsg = normalizeAssistantMessage(aiManager.doCompatibleChatStreamOnce(finalMessages, null, chunkConsumer));
        if (finalMsg != null && finalMsg.has("content") && !finalMsg.get("content").isJsonNull()) {
            String content = finalMsg.get("content").getAsString();
            return StringUtils.defaultString(content);
        }
        return "";
    }

    private JsonArray deepCopy(JsonArray source) {
        JsonArray target = new JsonArray();
        if (source == null) {
            return target;
        }
        for (JsonElement e : source) {
            target.add(e.deepCopy());
        }
        return target;
    }

    /**
     * 统一解析模型返回的 assistant message：
     * 1) 直接结构化 message（含 tool_calls / content）
     * 2) 或 content 中嵌套的 JSON message（含外层引号与转义）
     */
    private JsonObject normalizeAssistantMessage(JsonObject assistantMsg) {
        if (assistantMsg == null) {
            return msg("assistant", "");
        }
        if (hasToolCalls(assistantMsg)) {
            return assistantMsg;
        }
        if (!assistantMsg.has("content") || assistantMsg.get("content").isJsonNull()) {
            return assistantMsg;
        }
        String rawContent = assistantMsg.get("content").getAsString();
        JsonObject parsed = parseAssistantMessageFromText(rawContent);
        if (parsed == null) {
            return assistantMsg;
        }
        JsonObject normalized = new JsonObject();
        normalized.addProperty("role", "assistant");
        if (parsed.has("content")) {
            normalized.add("content", parsed.get("content"));
        } else {
            normalized.addProperty("content", "");
        }
        if (hasToolCalls(parsed)) {
            normalized.add("tool_calls", parsed.getAsJsonArray("tool_calls"));
        }
        return normalized;
    }

    private boolean hasToolCalls(JsonObject msgObj) {
        return msgObj != null
                && msgObj.has("tool_calls")
                && msgObj.get("tool_calls").isJsonArray()
                && msgObj.getAsJsonArray("tool_calls").size() > 0;
    }

    private JsonObject parseAssistantMessageFromText(String text) {
        if (StringUtils.isBlank(text)) {
            return null;
        }
        String s = text.trim();
        // case 1: 本身就是 JSON 对象
        JsonObject parsed = tryParseAssistantJson(s);
        if (parsed != null) {
            return parsed;
        }
        // case 2: 被包成 JSON 字符串，如 "{\"role\":\"assistant\",...}"
        if (s.startsWith("\"") && s.endsWith("\"")) {
            try {
                String unwrapped = JsonParser.parseString(s).getAsString();
                parsed = tryParseAssistantJson(unwrapped);
                if (parsed != null) {
                    return parsed;
                }
            } catch (Exception ignored) {
                // ignore
            }
        }
        // case 3: 混杂文本，抽取首个 JSON 对象
        int start = s.indexOf('{');
        int end = s.lastIndexOf('}');
        if (start >= 0 && end > start) {
            return tryParseAssistantJson(s.substring(start, end + 1));
        }
        return null;
    }

    private JsonObject tryParseAssistantJson(String text) {
        if (StringUtils.isBlank(text)) {
            return null;
        }
        try {
            JsonObject obj = JsonParser.parseString(text.trim()).getAsJsonObject();
            if (!obj.has("role") || obj.get("role").isJsonNull()) {
                return null;
            }
            if (!"assistant".equalsIgnoreCase(obj.get("role").getAsString())) {
                return null;
            }
            return obj;
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * 带 tool_calls 的轮次中，模型在 content 里给出的推理片段（若有），用于落库 thought。
     */
    private static void recordAssistantThoughtBeforeTools(JsonObject assistantMsg, BiAgentToolContext ctx) {
        if (ctx == null || ctx.getSessionDiagnostics() == null) {
            return;
        }
        JsonArray toolCalls = assistantMsg.has("tool_calls") ? assistantMsg.getAsJsonArray("tool_calls") : null;
        if (toolCalls == null || toolCalls.size() == 0) {
            return;
        }
        if (!assistantMsg.has("content") || assistantMsg.get("content").isJsonNull()) {
            return;
        }
        String c = assistantMsg.get("content").getAsString();
        if (StringUtils.isNotBlank(c)) {
            ctx.getSessionDiagnostics().addThoughtSegment(c.trim());
        }
    }

    private JsonArray buildToolsSchema() {
        JsonArray tools = new JsonArray();
        tools.add(tool("queryMilvusSimilarHistory",
                "从 Milvus 向量库检索与查询语句相似的历史对话片段（用于多轮记忆与指代消解）",
                obj(prop("query", "string", "检索语句；可省略，默认使用用户当前问题"))));
        tools.add(tool("searchKnowledgeBase",
                "从本地知识库检索公司内部术语、指标定义、分析规则等。不要用于：上一问是什么、刚才问了什么、复述/指代对话内容等——这些答案已在用户消息里的「最近对话历史」中，调用本工具反而易误判为未命中。",
                obj(prop("query", "string", "检索语句；可省略，默认使用用户当前问题"))));
        tools.add(tool("fetchBiChartContext",
                "拉取当前用户在智能 BI 中的图表结论、结果表等合并上下文",
                obj(prop("chartId", "integer", "可选图表 ID；可省略，将使用系统从用户问题中解析的 ID"))));
        tools.add(tool("listRecentCharts", "获取当前用户最近图表",
                obj(prop("limit", "integer", "数量上限（1-20）"))));
        tools.add(tool("summarizeChartStatus", "统计当前用户图表任务状态", obj()));
        tools.add(tool("recommendChartType", "根据分析目标推荐图表类型",
                obj(prop("goal", "string", "分析目标"))));
        tools.add(tool("queryChartResultTable", "查询图表结果表最新记录",
                obj(prop("chartId", "integer", "图表ID"))));
        return tools;
    }

    private JsonObject tool(String name, String description, JsonObject parameters) {
        JsonObject fn = new JsonObject();
        fn.addProperty("name", name);
        fn.addProperty("description", description);
        fn.add("parameters", parameters == null ? obj() : parameters);
        JsonObject tool = new JsonObject();
        tool.addProperty("type", "function");
        tool.add("function", fn);
        return tool;
    }

    private JsonObject msg(String role, String content) {
        JsonObject m = new JsonObject();
        m.addProperty("role", role);
        m.addProperty("content", StringUtils.defaultString(content));
        return m;
    }

    private JsonObject toolMsg(String toolCallId, String content) {
        JsonObject m = new JsonObject();
        m.addProperty("role", "tool");
        m.addProperty("tool_call_id", StringUtils.defaultString(toolCallId));
        m.addProperty("content", StringUtils.defaultString(content));
        return m;
    }

    private JsonObject obj(JsonObject... props) {
        JsonObject o = new JsonObject();
        o.addProperty("type", "object");
        JsonObject properties = new JsonObject();
        if (props != null) {
            for (JsonObject p : props) {
                if (p == null) {
                    continue;
                }
                String key = p.get("key").getAsString();
                p.remove("key");
                properties.add(key, p);
            }
        }
        o.add("properties", properties);
        return o;
    }

    private JsonObject prop(String key, String type, String description) {
        JsonObject p = new JsonObject();
        p.addProperty("key", key);
        p.addProperty("type", type);
        p.addProperty("description", description);
        return p;
    }
}

