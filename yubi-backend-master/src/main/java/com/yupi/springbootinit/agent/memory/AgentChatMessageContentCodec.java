package com.yupi.springbootinit.agent.memory;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.apache.commons.lang3.StringUtils;

/**
 * MySQL content 列：Spring AI 风格 JSON（role + content），兼容历史 LangChain4j 序列化行与纯文本。
 */
public final class AgentChatMessageContentCodec {

    private AgentChatMessageContentCodec() {
    }

    public static String toJsonContent(String role, String plainText) {
        JsonObject o = new JsonObject();
        o.addProperty("role", StringUtils.trimToEmpty(role));
        o.addProperty("content", StringUtils.defaultString(plainText));
        return o.toString();
    }

    public static String toPlainText(String stored) {
        if (StringUtils.isBlank(stored)) {
            return "";
        }
        String s = stored.trim();
        try {
            if (s.startsWith("{")) {
                JsonObject o = JsonParser.parseString(s).getAsJsonObject();
                if (o.has("content") && !o.get("content").isJsonNull()) {
                    return o.get("content").getAsString();
                }
            }
        } catch (RuntimeException ignored) {
            // 非 JSON
        }
        try {
            JsonObject o = JsonParser.parseString(s).getAsJsonObject();
            if (o.has("text")) {
                return o.get("text").getAsString();
            }
        } catch (RuntimeException ignored) {
            // 历史 LangChain4j 或其它格式
        }
        return stored;
    }
}

