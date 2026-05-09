package com.yupi.springbootinit.service.chartresult.impl;

import com.yupi.springbootinit.model.entity.bi.DataAnalysisResultDO;
import com.yupi.springbootinit.service.bi.DataAnalysisResultService;
import com.yupi.springbootinit.service.chartresult.ChartResultStorageService;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;

import jakarta.annotation.Resource;

/**
 * 写入 data_analysis_result.chart_config。
 */
@Service
@Slf4j
public class ChartResultStorageServiceImpl implements ChartResultStorageService {

    @Resource
    private DataAnalysisResultService analysisResultService;

    @Override
    public void storeChartResult(long fileId, long userId, String genChart) {
        if (fileId <= 0 || StringUtils.isBlank(genChart)) {
            log.warn("skip chart result store: fileId={}, genChart blank={}", fileId, StringUtils.isBlank(genChart));
            return;
        }
        DataAnalysisResultDO existed = analysisResultService.getByFileId(fileId);
        if (existed == null) {
            DataAnalysisResultDO row = new DataAnalysisResultDO();
            row.setFileId(fileId);
            row.setUserId(userId);
            row.setConversationId(0L);
            row.setChartConfig(genChart);
            row.setStatus(1);
            analysisResultService.save(row);
        } else {
            DataAnalysisResultDO u = new DataAnalysisResultDO();
            u.setId(existed.getId());
            u.setUserId(userId);
            u.setChartConfig(genChart);
            analysisResultService.updateById(u);
        }
        log.info("chart result stored, table=data_analysis_result, fileId={}, userId={}", fileId, userId);
    }
}
