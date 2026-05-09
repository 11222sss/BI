package com.yupi.springbootinit.model.dto.agent;

import lombok.Data;

import java.io.Serializable;

/**
 * Agent 对话异步持久化消息
 */
@Data
public class AgentChatPersistMessage implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long userId;

    /**
     * 会话 id（chat_conversation.id），与前端 memoryId 数字串一致
     */
    private Long conversationId;

    /**
     * 兼容旧字段：等同 String.valueOf(conversationId)
     */
    private String memoryId;

    private String role;

    private String content;

    private String toolInfo;

    private String ragInfo;

    private String thought;

    private Integer tokens;

    /**
     * 幂等键：同一条消息重试/重复投递时保持不变
     */
    private String msgKey;
}
