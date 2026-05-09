package com.yupi.springbootinit.agent.core.prompt;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.yupi.springbootinit.integration.client.AiManager;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;

/**
 * 对话摘要压缩：当历史对话超出 token 预算时，将旧对话压缩为“摘要记忆块”。
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class ConversationSummarizer {

    private final AiManager aiManager;

    /**
     * @return 摘要文本（非 JSON），用于直接拼入 userPrompt
     */
    public String summarize(String historyText, int targetTokens) {
        if (StringUtils.isBlank(historyText) || targetTokens <= 0) {
            return "";
        }
        String systemPrompt = """
                你是对话压缩器。
                任务：把给定的历史对话压缩成可复用的“记忆摘要”，用于后续继续对话。
                约束：
                - 只输出一个合法 JSON 对象，不要输出任何额外文本。
                - JSON Schema: {"summary":"string"}
                - summary 必须简短、信息密度高，保留：关键事实、用户偏好/约束、已确认结论、未解决问题。
                - 严禁编造历史对话中不存在的内容。
                """.trim();
        String userPrompt = "target_tokens: " + targetTokens + "\nhistory:\n" + historyText.trim();
        for (int attempt = 0; attempt < 2; attempt++) {
            try {
                String raw = aiManager.doAgentChat(systemPrompt, userPrompt);
                String json = extractJson(raw);
                if (StringUtils.isBlank(json)) {
                    continue;
                }
                JsonObject obj = JsonParser.parseString(json).getAsJsonObject();
                if (!obj.has("summary") || obj.get("summary").isJsonNull()) {
                    continue;
                }
                String s = obj.get("summary").getAsString();
                return StringUtils.defaultString(s).trim();
            } catch (Exception e) {
                log.debug("summarize attempt failed: {}", e.getMessage());
            }
        }
        return "";
    }

    private static String extractJson(String text) {
        String s = StringUtils.defaultString(text).trim();
        int start = s.indexOf('{');
        int end = s.lastIndexOf('}');
        if (start < 0 || end <= start) {
            return null;
        }
        return s.substring(start, end + 1);
    }
}

