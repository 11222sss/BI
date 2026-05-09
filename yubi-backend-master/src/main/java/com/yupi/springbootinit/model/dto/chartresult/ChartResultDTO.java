package com.yupi.springbootinit.model.dto.chartresult;

import lombok.Data;

import java.io.Serializable;

/**
 * ChartResult 数据传输对象（DTO）：用于服务间/接口传输，不直接作为数据库映射。
 */
@Data
public class ChartResultDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long chartId;

    private Long userId;

    private String genChart;
}

