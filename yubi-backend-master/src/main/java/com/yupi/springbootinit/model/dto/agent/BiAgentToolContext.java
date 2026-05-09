package com.yupi.springbootinit.model.dto.agent;

import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 单次对话中供 ToolCallingAgent 执行 Milvus/RAG/图表等工具时使用的上下文（userId 来自登录用户，不得由模型传入）。
 */
@Data
@NoArgsConstructor
public class BiAgentToolContext {

    private Long userMessageId;

    private String userMessage;

    /**
     * 从用户问题中解析的图表 ID，可为空
     */
    private Long chartIdInQuestion;

    /**
     * 可选：本请求内写入 tool_info / rag_info / thought（由编排层创建）
     */
    private AgentSessionDiagnostics sessionDiagnostics;

    public BiAgentToolContext(Long userMessageId, String userMessage, Long chartIdInQuestion) {
        this.userMessageId = userMessageId;
        this.userMessage = userMessage;
        this.chartIdInQuestion = chartIdInQuestion;
    }
}
