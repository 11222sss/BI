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
 * Excel 原始数据行表
 *
 * @TableName data_excel_row
 */
@Data
@TableName("data_excel_row")
public class DataExcelRowDO implements Serializable {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    @TableField("file_id")
    private Long fileId;

    @TableField("user_id")
    private Long userId;

    @TableField("row_num")
    private Integer rowNum;

    /**
     * 行数据 JSON，形如 {列名: 值}
     */
    @TableField("row_data")
    private String rowData;

    @TableField("is_deleted")
    @TableLogic
    private Integer isDeleted;

    @TableField("created_at")
    private Date createdAt;

    @TableField(exist = false)
    private static final long serialVersionUID = 1L;
}
