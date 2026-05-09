package com.yupi.springbootinit.rag.bi;

import org.apache.commons.lang3.StringUtils;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.ai.openai.api.OpenAiApi;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * OpenAI 兼容 Chat（与 {@code agent.streaming} 同源端点），供查询重写与纯 RAG 对话使用。
 */
@Configuration
public class BiAnalyticsChatModelConfig {

    @Bean("biAnalyticsChatModel")
    @ConditionalOnProperty(prefix = "agent.streaming", name = "tencent-api-key")
    public ChatModel biAnalyticsChatModel(
            @Value("${agent.streaming.tencent-base-url:https://api.lkeap.cloud.tencent.com/v1}") String baseUrl,
            @Value("${agent.streaming.tencent-api-key:}") String apiKey,
            @Value("${agent.streaming.tencent-model:deepseek-v3}") String model) {
        if (StringUtils.isBlank(apiKey)) {
            throw new IllegalStateException("agent.streaming.tencent-api-key 为空，无法创建 biAnalyticsChatModel");
        }
        String normalized = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        OpenAiApi api = OpenAiApi.builder()
                .baseUrl(normalized)
                .apiKey(apiKey.trim())
                .build();
        return OpenAiChatModel.builder()
                .openAiApi(api)
                .defaultOptions(OpenAiChatOptions.builder().model(model).temperature(0.2).build())
                .build();
    }
}
