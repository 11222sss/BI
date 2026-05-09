package com.yupi.springbootinit.agent.tool;

import com.yupi.springbootinit.model.dto.agent.BiAgentToolContext;
import com.yupi.springbootinit.model.entity.User;

/**
 * 根据模型返回的 function name + arguments JSON 执行 BI Agent 工具（图表、Milvus 相似历史、知识库 RAG 等）。
 */
public interface AgentToolExecutionService {

    /**
     * @param argumentsJson 模型输出的 JSON 参数字符串
     * @return 写入对话上下文的工具结果文本
     */
    String execute(User loginUser, String toolName, String argumentsJson, BiAgentToolContext ctx);
}

