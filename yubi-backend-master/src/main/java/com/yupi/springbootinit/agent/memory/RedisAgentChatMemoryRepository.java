package com.yupi.springbootinit.agent.memory;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.ai.chat.memory.ChatMemoryRepository;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * BI Agent 短期会话窗口：{@link ChatMemoryRepository} 的 Redis 实现（仅 user/assistant 文本轮次）。
 * 长期审计与全量会话由 MySQL {@code agent_chat_message} 承担。
 */
public class RedisAgentChatMemoryRepository implements ChatMemoryRepository {

    private final StringRedisTemplate redis;
    private final ObjectMapper objectMapper;
    private final String keyPrefix;
    private final Duration ttl;

    public RedisAgentChatMemoryRepository(
            StringRedisTemplate redis,
            ObjectMapper objectMapper,
            String keyPrefix,
            Duration ttl) {
        this.redis = redis;
        this.objectMapper = objectMapper;
        this.keyPrefix = keyPrefix;
        this.ttl = ttl;
    }

    private String key(String conversationId) {
        return keyPrefix + conversationId;
    }

    @Override
    public List<String> findConversationIds() {
        Set<String> keys = redis.keys(keyPrefix + "*");
        if (keys == null || keys.isEmpty()) {
            return Collections.emptyList();
        }
        int pl = keyPrefix.length();
        return keys.stream().map(k -> k.length() > pl ? k.substring(pl) : "").filter(s -> !s.isEmpty()).collect(Collectors.toList());
    }

    @Override
    public List<Message> findByConversationId(String conversationId) {
        String json = redis.opsForValue().get(key(conversationId));
        if (json == null || json.isEmpty()) {
            return Collections.emptyList();
        }
        try {
            List<StoredMsg> stored = objectMapper.readValue(json, new TypeReference<>() {});
            List<Message> out = new ArrayList<>();
            for (StoredMsg s : stored) {
                if (s == null || s.role == null) {
                    continue;
                }
                if ("user".equals(s.role)) {
                    out.add(new UserMessage(Objects.toString(s.text, "")));
                } else if ("assistant".equals(s.role)) {
                    out.add(new AssistantMessage(Objects.toString(s.text, "")));
                }
            }
            return out;
        } catch (Exception e) {
            return Collections.emptyList();
        }
    }

    @Override
    public void saveAll(String conversationId, List<Message> messages) {
        List<StoredMsg> stored = new ArrayList<>();
        for (Message m : messages) {
            if (m instanceof UserMessage u) {
                stored.add(new StoredMsg("user", u.getText() != null ? u.getText() : ""));
            } else if (m instanceof AssistantMessage a) {
                stored.add(new StoredMsg("assistant", a.getText() != null ? a.getText() : ""));
            }
        }
        try {
            String json = objectMapper.writeValueAsString(stored);
            redis.opsForValue().set(key(conversationId), json);
            if (ttl != null && !ttl.isZero() && !ttl.isNegative()) {
                redis.expire(key(conversationId), ttl);
            }
        } catch (Exception e) {
            throw new IllegalStateException("Failed to persist chat memory to Redis", e);
        }
    }

    @Override
    public void deleteByConversationId(String conversationId) {
        redis.delete(key(conversationId));
    }

    private static final class StoredMsg {
        public String role;
        public String text;

        @SuppressWarnings("unused")
        StoredMsg() {
        }

        StoredMsg(String role, String text) {
            this.role = role;
            this.text = text;
        }
    }
}

