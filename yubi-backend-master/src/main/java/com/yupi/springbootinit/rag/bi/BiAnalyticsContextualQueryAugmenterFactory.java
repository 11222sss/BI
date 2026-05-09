package com.yupi.springbootinit.rag.bi;

import org.springframework.ai.chat.prompt.PromptTemplate;
import org.springframework.ai.rag.generation.augmentation.ContextualQueryAugmenter;

/**
 * 上下文拼接增强：无检索命中时的提示（参照 yu-ai-agent {@code LoveAppContextualQueryAugmenterFactory}）。
 */
public final class BiAnalyticsContextualQueryAugmenterFactory {

    private BiAnalyticsContextualQueryAugmenterFactory() {
    }

    public static ContextualQueryAugmenter createInstance() {
        PromptTemplate emptyContextPromptTemplate = new PromptTemplate("""
                请直接说明：当前知识库中未找到与问题高度匹配的指标口径或分析规范。
                你可以基于通用数据分析常识简要回答，并建议用户补充业务域、指标名称或更具体的问题。""");
        return ContextualQueryAugmenter.builder()
                .allowEmptyContext(false)
                .emptyContextPromptTemplate(emptyContextPromptTemplate)
                .build();
    }
}
