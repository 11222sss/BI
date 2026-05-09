package com.yupi.springbootinit.agent.memory;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.yupi.springbootinit.config.AgentBiFlowProperties;
import com.yupi.springbootinit.model.entity.bi.ChatMessageDO;
import com.yupi.springbootinit.service.bi.ChatMessageService;
import org.apache.commons.lang3.StringUtils;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import jakarta.annotation.Resource;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

@Service
public class AgentBiMemoryServiceImpl implements AgentBiMemoryService {

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    @Resource
    private ObjectMapper objectMapper;

    @Resource
    private AgentBiFlowProperties agentBiFlowProperties;

    @Resource
    private AgentConversationBloomService agentConversationBloomService;

    @Resource
    private ChatMessageService chatMessageService;

    @Value("${agent.chat.memory.redis.ttl-days:7}")
    private int memoryTtlDays;

    private String redisKey(Long userId, Long conversationId) {
        return agentBiFlowProperties.getMemoryRedisKeyPrefix() + userId + ":" + conversationId;
    }

    @Override
    public List<Message> getRecentHistory(Long userId, Long conversationId) {
        if (userId == null || conversationId == null) {
            return Collections.emptyList();
        }
        String key = redisKey(userId, conversationId);
        String json = stringRedisTemplate.opsForValue().get(key);
        if (StringUtils.isNotBlank(json)) {
            return deserialize(json);
        }
        if (!agentConversationBloomService.mightHaveHistory(userId, conversationId)) {
            return Collections.emptyList();
        }
        int maxMessages = agentBiFlowProperties.getRounds() * 2;
        List<ChatMessageDO> rows = chatMessageService.listLastForConversation(conversationId, userId, maxMessages);
        if (rows == null || rows.isEmpty()) {
            return Collections.emptyList();
        }
        agentConversationBloomService.markMayHaveHistory(userId, conversationId);
        List<Message> messages = convertRows(rows);
        saveRedis(key, messages);
        return messages;
    }

    @Override
    public void appendTurn(Long userId, Long conversationId, String userText, String assistantText) {
        if (userId == null || conversationId == null) {
            return;
        }
        List<Message> cur = new ArrayList<>(getRecentHistory(userId, conversationId));
        cur.add(new UserMessage(StringUtils.defaultString(userText)));
        cur.add(new AssistantMessage(StringUtils.defaultString(assistantText)));
        int maxMessages = agentBiFlowProperties.getRounds() * 2;
        while (cur.size() > maxMessages) {
            cur.remove(0);
        }
        String key = redisKey(userId, conversationId);
        saveRedis(key, cur);
        agentConversationBloomService.markMayHaveHistory(userId, conversationId);
    }

    private List<Message> deserialize(String json) {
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

    private List<Message> convertRows(List<ChatMessageDO> rows) {
        List<Message> out = new ArrayList<>();
        for (ChatMessageDO r : rows) {
            if (r == null || StringUtils.isBlank(r.getRole())) {
                continue;
            }
            String c = StringUtils.defaultString(r.getContent());
            if ("user".equalsIgnoreCase(r.getRole())) {
                out.add(new UserMessage(c));
            } else if ("assistant".equalsIgnoreCase(r.getRole())) {
                out.add(new AssistantMessage(c));
            }
        }
        return out;
    }

    private void saveRedis(String key, List<Message> messages) {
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
            stringRedisTemplate.opsForValue().set(key, json);
            int days = memoryTtlDays;
            if (days > 0) {
                stringRedisTemplate.expire(key, Duration.ofDays(days));
            }
        } catch (Exception e) {
            throw new IllegalStateException("Failed to persist agent memory to Redis", e);
        }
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

