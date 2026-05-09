package com.yupi.springbootinit.agent.core.orchestration;

import com.yupi.springbootinit.model.entity.User;

import java.util.function.Consumer;

/**
 * BI Agent 调度：记忆加载、Prompt、工具循环、Redis 同步、MySQL/MQ 持久化、Milvus 向量摘要。
 */
public interface AgentOrchestrationService {

    String chat(User loginUser, String memoryId, String userMessage);

    String chatStream(User loginUser, String memoryId, String userMessage, Consumer<String> chunkConsumer);
}

