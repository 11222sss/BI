package com.yupi.springbootinit.model.dto.chart;

import lombok.Data;

import java.io.Serializable;

@Data
public class ChartResultStoreMessage implements Serializable {
    private static final long serialVersionUID = 1L;

    private Long chartId;

    private Long userId;

    private String genChart;

    /**
     * 幂等键，避免重复消费导致重复业务处理
     */
    private String msgKey;
}
