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
 * AI 数据分析结果表
 *
 * @TableName data_analysis_result
 */
@Data
@TableName("data_analysis_result")
public class DataAnalysisResultDO implements Serializable {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    @TableField("file_id")
    private Long fileId;

    @TableField("user_id")
    private Long userId;

    @TableField("conversation_id")
    private Long conversationId;

    private String summary;

    private String metrics;

    private String analysis;

    private String suggestions;

    @TableField("chart_config")
    private String chartConfig;

    private Integer tokens;

    private Integer status;

    @TableField("is_deleted")
    @TableLogic
    private Integer isDeleted;

    @TableField("created_at")
    private Date createdAt;

    @TableField("updated_at")
    private Date updatedAt;

    @TableField(exist = false)
    private static final long serialVersionUID = 1L;
}
