package com.yupi.springbootinit.service.chartresult.impl;

import com.yupi.springbootinit.model.entity.bi.DataAnalysisResultDO;
import com.yupi.springbootinit.service.bi.DataAnalysisResultService;
import com.yupi.springbootinit.service.chartresult.ChartResultQueryService;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;

import jakarta.annotation.Resource;

@Service
public class ChartResultQueryServiceImpl implements ChartResultQueryService {

    @Resource
    private DataAnalysisResultService analysisResultService;

    @Override
    public boolean resultTableExists(long fileId) {
        return true;
    }

    @Override
    public DataAnalysisResultDO findLatest(long fileId) {
        return analysisResultService.getByFileId(fileId);
    }

    @Override
    public String buildAgentDescriptionLine(long fileId) {
        DataAnalysisResultDO row = findLatest(fileId);
        if (row == null) {
            return "结果表暂无数据。";
        }
        return "图表结果表查询成功：chartId=" + fileId
                + "；渲染内容长度=" + StringUtils.length(row.getChartConfig());
    }
}
