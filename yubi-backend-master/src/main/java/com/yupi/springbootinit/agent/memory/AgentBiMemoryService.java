package com.yupi.springbootinit.agent.memory;

import org.springframework.ai.chat.messages.Message;

import java.util.List;

/**
 * 对话短期记忆：Redis 最近 N 轮；miss 时布隆 + MySQL 回写；对话结束后 append 并设 TTL。
 */
public interface AgentBiMemoryService {

    List<Message> getRecentHistory(Long userId, Long conversationId);

    /**
     * 追加本轮 user + assistant，并裁剪为最近 {rounds} 轮。
     */
    void appendTurn(Long userId, Long conversationId, String userText, String assistantText);
}

