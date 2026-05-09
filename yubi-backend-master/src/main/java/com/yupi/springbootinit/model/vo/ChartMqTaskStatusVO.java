package com.yupi.springbootinit.model.vo;

import lombok.Data;

/**
 * MQ 异步图表任务轮询：状态与生成结果（成功时含 genChart/genResult）。
 */
@Data
public class ChartMqTaskStatusVO {

    private Long chartId;

    /**
     * wait / running / succeed / failed
     */
    private String status;

    private String genChart;

    private String genResult;

    private String execMessage;
}
