package com.yupi.springbootinit.service.agent.impl;

import com.yupi.springbootinit.model.entity.User;
import com.yupi.springbootinit.service.agent.BiAgentService;
import com.yupi.springbootinit.agent.core.orchestration.AgentOrchestrationService;
import org.springframework.stereotype.Service;

import jakarta.annotation.Resource;
import java.util.function.Consumer;

/**
 * BI Agent 入口：委托 {@link AgentOrchestrationService}（记忆、Prompt、工具循环、持久化、向量）。
 */
@Service
public class BiAgentServiceImpl implements BiAgentService {

    @Resource
    private AgentOrchestrationService agentOrchestrationService;

    @Override
    public String chat(User loginUser, String memoryId, String userMessage) {
        return agentOrchestrationService.chat(loginUser, memoryId, userMessage);
    }

    @Override
    public String chatStream(User loginUser, String memoryId, String userMessage, Consumer<String> chunkConsumer) {
        return agentOrchestrationService.chatStream(loginUser, memoryId, userMessage, chunkConsumer);
    }
}
