package com.yupi.springbootinit.model.entity.agent;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.util.Date;

/**
 * Agent 对话消息 DO：持久化用户提问与模型回复（可用于审计、分析、历史会话）。
 */
@Data
@TableName("agent_chat_message")
public class AgentChatMessageDO implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(type = IdType.AUTO)
    private Long id;

    @TableField("user_id")
    private Long userId;

    @TableField("memory_id")
    private String memoryId;

    /**
     * user / assistant / tool
     */
    @TableField("role")
    private String role;

    @TableField("content")
    private String content;

    @TableField("msg_key")
    private String msgKey;

    @TableField("create_time")
    private Date createTime;
}

