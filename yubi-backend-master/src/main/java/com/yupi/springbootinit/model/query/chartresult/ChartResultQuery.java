package com.yupi.springbootinit.model.query.chartresult;

import lombok.Data;

import java.io.Serializable;

/**
 * ChartResult 查询条件封装（Query）。
 */
@Data
public class ChartResultQuery implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long chartId;

    private Long userId;
}

