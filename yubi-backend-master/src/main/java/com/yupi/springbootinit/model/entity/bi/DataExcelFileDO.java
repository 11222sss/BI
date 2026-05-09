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
 * Excel 上传文件表
 *
 * @TableName data_excel_file
 */
@Data
@TableName("data_excel_file")
public class DataExcelFileDO implements Serializable {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    @TableField("user_id")
    private Long userId;

    @TableField("conversation_id")
    private Long conversationId;

    private String filename;

    @TableField("file_suffix")
    private String fileSuffix;

    @TableField("file_size")
    private Integer fileSize;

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
