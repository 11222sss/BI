package com.yupi.springbootinit.model.dto.agent;

import lombok.Data;

import java.io.Serializable;

/**
 * Agent 对话请求
 */
@Data
public class AgentChatRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 会话 id：须为服务端返回的会话主键（见响应头 X-Conversation-Id）。占位符或随机串会导致每次请求新建会话，短期记忆无法连续。
     */
    private String memoryId;

    /**
     * 用户输入
     */
    private String message;
}
