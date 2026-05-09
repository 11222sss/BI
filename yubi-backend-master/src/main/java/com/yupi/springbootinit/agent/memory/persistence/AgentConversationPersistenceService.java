package com.yupi.springbootinit.agent.memory.persistence;

import com.yupi.springbootinit.model.entity.User;

/**
 * 对话消息落库：可选同步写 MySQL + RabbitMQ 异步幂等补写（见 application.yml agent.chat.*）。
 */
public interface AgentConversationPersistenceService {

    /**
     * @param thought 可选，带工具轮次的推理摘要
     * @param toolInfo 可选，JSON 数组：每轮工具名、参数、输出预览
     * @param ragInfo 可选，JSON 数组：Milvus 相似历史 / 知识库检索摘要
     * @param tokens 可选，近似 token 数
     * @return 若写库成功则返回消息主键，否则可能为 null
     */
    Long persistIfEnabled(User loginUser, Long conversationId, String role, String content, String thought,
            String toolInfo, String ragInfo, Integer tokens);

    /**
     * 无扩展字段时的便捷方法
     */
    default Long persistIfEnabled(User loginUser, Long conversationId, String role, String content, String thought) {
        return persistIfEnabled(loginUser, conversationId, role, content, thought, null, null, null);
    }
}

