package com.yupi.springbootinit.service.chartresult;

/**
 * 图表渲染结果写入 data_analysis_result.chart_config（原 chart_result 单表）。
 */
public interface ChartResultStorageService {

    /**
     * 按文件 id 写入或更新图表配置（ECharts option 等）。
     */
    void storeChartResult(long fileId, long userId, String genChart);
}
