package com.yupi.springbootinit.service.agent.toolcalling;

import lombok.Data;

import java.io.Serializable;

/**
 * 工具调用结果封装。
 */
@Data
public class ToolCallResult implements Serializable {

    private static final long serialVersionUID = 1L;

    private String toolCallId;

    private String toolName;

    /**
     * 工具输出（将作为 role=tool 的 content 回注给模型）。
     */
    private String output;
}

