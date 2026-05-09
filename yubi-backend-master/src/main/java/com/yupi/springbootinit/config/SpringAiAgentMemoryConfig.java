package com.yupi.springbootinit.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.yupi.springbootinit.agent.memory.RedisAgentChatMemoryRepository;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.memory.ChatMemoryRepository;
import org.springframework.ai.chat.memory.MessageWindowChatMemory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.time.Duration;

/**
 * BI Agent 短期会话窗口：Spring AI {@link MessageWindowChatMemory} + Redis
 * {@link ChatMemoryRepository}（自定义 {@link RedisAgentChatMemoryRepository}）。
 * 长期对话落库仍由 {@code AgentChatMessageService} → MySQL {@code agent_chat_message}。
 */
@Configuration
public class SpringAiAgentMemoryConfig {

    @Bean
    @Primary
    public ChatMemoryRepository biAgentChatMemoryRepository(
            StringRedisTemplate stringRedisTemplate,
            ObjectMapper objectMapper,
            @Value("${agent.chat.memory.redis.key-prefix:agent:chat:short:}") String keyPrefix,
            @Value("${agent.chat.memory.redis.ttl-days:7}") int ttlDays) {
        Duration ttl = ttlDays > 0 ? Duration.ofDays(ttlDays) : Duration.ZERO;
        return new RedisAgentChatMemoryRepository(stringRedisTemplate, objectMapper, keyPrefix, ttl);
    }

    @Bean
    public ChatMemory biAgentChatMemory(
            ChatMemoryRepository biAgentChatMemoryRepository,
            @Value("${agent.chat.memory-max-messages:6}") int maxMessages) {
        return MessageWindowChatMemory.builder()
                .chatMemoryRepository(biAgentChatMemoryRepository)
                .maxMessages(maxMessages)
                .build();
    }
}
