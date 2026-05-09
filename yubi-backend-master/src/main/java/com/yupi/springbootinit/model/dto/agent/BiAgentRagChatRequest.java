package com.yupi.springbootinit.model.dto.agent;

import lombok.Data;

import java.io.Serializable;

/**
 * 纯 RAG 对话请求（与主 Agent 工具链分离）。
 */
@Data
public class BiAgentRagChatRequest implements Serializable {

    private String message;

    /** 会话 ID，用于内存 Advisor */
    private String chatId;

    /** 业务域过滤，可空 */
    private String domain;

    /** 文档类型过滤：metric_definition / sql_template / analysis_method / report_spec，可空 */
    private String type;
}
