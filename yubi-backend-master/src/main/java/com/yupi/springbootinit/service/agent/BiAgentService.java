package com.yupi.springbootinit.service.agent;

import com.yupi.springbootinit.model.entity.User;

import java.util.function.Consumer;

/**
 * BI Agent 编排服务（记忆 + RAG + tools）
 */
public interface BiAgentService {

    String chat(User loginUser, String memoryId, String userMessage);

    String chatStream(User loginUser, String memoryId, String userMessage, Consumer<String> chunkConsumer);
}
