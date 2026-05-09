package com.yupi.springbootinit.service.chartresult;

import com.yupi.springbootinit.model.entity.bi.DataAnalysisResultDO;

/**
 * 数据分析结果只读查询（供 Agent 等）。
 */
public interface ChartResultQueryService {

    boolean resultTableExists(long fileId);

    DataAnalysisResultDO findLatest(long fileId);

    String buildAgentDescriptionLine(long fileId);
}
