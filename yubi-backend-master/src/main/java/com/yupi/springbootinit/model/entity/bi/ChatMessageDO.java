package com.yupi.springbootinit.model.entity.bi;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.util.Date;

/**
 * 聊天消息表
 *
 * @TableName chat_message
 */
@Data
@TableName("chat_message")
public class ChatMessageDO implements Serializable {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    @TableField("conversation_id")
    private Long conversationId;

    @TableField("user_id")
    private Long userId;

    @TableField("file_id")
    private Long fileId;

    /**
     * user / assistant / system / tool
     */
    private String role;

    private String content;

    @TableField("tool_info")
    private String toolInfo;

    @TableField("rag_info")
    private String ragInfo;

    private String thought;

    @TableField("msg_key")
    private String msgKey;

    private Integer tokens;

    private Integer status;

    @TableField("is_deleted")
    @TableLogic
    private Integer isDeleted;

    @TableField("created_at")
    private Date createdAt;

    @TableField(exist = false)
    private static final long serialVersionUID = 1L;
}
