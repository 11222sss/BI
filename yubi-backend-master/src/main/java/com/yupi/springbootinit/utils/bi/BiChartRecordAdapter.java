package com.yupi.springbootinit.utils.bi;

import com.yupi.springbootinit.model.entity.bi.DataAnalysisResultDO;
import com.yupi.springbootinit.model.entity.bi.DataExcelFileDO;
import com.yupi.springbootinit.model.vo.ChartRecordVO;
import org.apache.commons.lang3.StringUtils;

/**
 * data_excel_file + data_analysis_result → 与旧 Chart 一致的 VO。
 */
public final class BiChartRecordAdapter {

    private BiChartRecordAdapter() {
    }

    public static String toLegacyStatus(DataExcelFileDO file, DataAnalysisResultDO analysis) {
        if (analysis == null) {
            return "unknown";
        }
        String ps = BiChartMetricsJson.readPipelineStatus(analysis.getMetrics());
        if (StringUtils.isNotBlank(ps)) {
            return ps;
        }
        Integer st = analysis.getStatus();
        if (st != null && st == 3) {
            return "failed";
        }
        if (st != null && st == 2) {
            return "succeed";
        }
        if (st != null && st == 1) {
            return "wait";
        }
        return "wait";
    }

    public static ChartRecordVO toVo(DataExcelFileDO file, DataAnalysisResultDO analysis) {
        ChartRecordVO vo = new ChartRecordVO();
        if (file == null) {
            return vo;
        }
        vo.setId(file.getId());
        vo.setUserId(file.getUserId());
        vo.setName(file.getFilename());
        vo.setChartId(String.valueOf(file.getId()));
        String metrics = analysis != null ? analysis.getMetrics() : null;
        vo.setGoal(BiChartMetricsJson.readGoal(metrics));
        vo.setChartType(BiChartMetricsJson.readChartType(metrics));
        vo.setSourceCsv(BiChartMetricsJson.readSourceCsv(metrics));
        if (analysis != null) {
            vo.setGenChart(analysis.getChartConfig());
            vo.setSummary(analysis.getSummary());
            vo.setSuggestions(analysis.getSuggestions());
            vo.setGenResult(StringUtils.defaultIfBlank(analysis.getAnalysis(), analysis.getSuggestions()));
            vo.setExecMessage(BiChartMetricsJson.readExecMessage(metrics));
        }
        vo.setStatus(toLegacyStatus(file, analysis));
        vo.setCreateTime(file.getCreatedAt());
        if (analysis != null && analysis.getUpdatedAt() != null) {
            vo.setUpdateTime(analysis.getUpdatedAt());
        } else {
            vo.setUpdateTime(file.getUpdatedAt());
        }
        vo.setIsDelete(file.getIsDeleted());
        return vo;
    }
}
