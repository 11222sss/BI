package com.yupi.springbootinit.utils.agent;

import org.apache.commons.lang3.StringUtils;

/**
 * 按近似 token 数截断（1 token ≈ 4 英文字符，中文略短，仅作预算控制）。
 */
public final class PromptTokenLimiter {

    private PromptTokenLimiter() {
    }

    public static String truncateToApproxTokens(String text, int maxTokens) {
        if (maxTokens <= 0 || StringUtils.isBlank(text)) {
            return "";
        }
        int maxChars = maxTokens * 4;
        String s = text.trim();
        if (s.length() <= maxChars) {
            return s;
        }
        int keep = Math.max(0, maxChars - 30);
        return s.substring(0, keep) + "\n...(已按 token 预算截断)...";
    }

    public static int approxTokens(String text) {
        if (StringUtils.isBlank(text)) {
            return 0;
        }
        return (text.length() + 3) / 4;
    }
}
