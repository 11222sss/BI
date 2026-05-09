package com.yupi.springbootinit.model.vo;

import lombok.Data;

import java.io.Serializable;
import java.util.Date;

/**
 * 智能图表任务对外展示结构（原 chart 表字段语义，数据来自 data_excel_file + data_analysis_result）。
 */
@Data
public class ChartRecordVO implements Serializable {

    private Long id;

    private String name;

    private String goal;

    private String chartId;

    private String sourceCsv;

    private String chartType;

    private String genChart;

    private String genResult;

    /** 数据特征与核心发现摘要（data_analysis_result.summary） */
    private String summary;

    /** 后续分析或业务建议（data_analysis_result.suggestions） */
    private String suggestions;

    private String status;

    private String execMessage;

    private Long userId;

    private Date createTime;

    private Date updateTime;

    private Integer isDelete;

    private static final long serialVersionUID = 1L;
}
