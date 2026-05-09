package com.yupi.springbootinit.model.dto.chart;

import lombok.Data;

/**
 * MQ 异步任务结果在 Redis 中的缓存结构（轮询优先读此 JSON，键 bi:chart:poll:result:{chartId}）。
 */
@Data
public class ChartMqPendingPayload {

    private Long chartId;

    private Long userId;

    private String genChart;

    private String genResult;
}
