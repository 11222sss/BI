package com.yupi.springbootinit.agent.core.prompt;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.yupi.springbootinit.integration.client.AiManager;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;

/**
 * 上下文摘要压缩器：用于将超出 token 预算的检索内容压缩成短摘要。
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class ContextSummarizer {

    private final AiManager aiManager;

    /**
     * @param targetTokens 期望摘要 token（近似）
     */
    public String summarize(String contextText, int targetTokens) {
        if (StringUtils.isBlank(contextText) || targetTokens <= 0) {
            return "";
        }
        String systemPrompt = """
                你是检索上下文压缩器。
                任务：把输入的“检索片段集合”压缩成短摘要，便于塞入上下文窗口。
                约束：
                - 只输出一个合法 JSON 对象，不要输出任何额外文本。
                - JSON Schema: {"summary":"string"}
                - summary 必须保留：关键术语、口径/规则、限制条件、公式/阈值（若出现）。
                - 严禁编造输入中不存在的信息；不确定就省略。
                """.trim();
        String userPrompt = "target_tokens: " + targetTokens + "\ncontext:\n" + contextText.trim();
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
                return StringUtils.defaultString(obj.get("summary").getAsString()).trim();
            } catch (Exception e) {
                log.debug("context summarize attempt failed: {}", e.getMessage());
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

