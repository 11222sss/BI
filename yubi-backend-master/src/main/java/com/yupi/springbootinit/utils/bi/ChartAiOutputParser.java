package com.yupi.springbootinit.utils.bi;

import com.yupi.springbootinit.common.ErrorCode;
import com.yupi.springbootinit.exception.BusinessException;
import org.apache.commons.lang3.StringUtils;

import lombok.Data;

/**
 * 解析智能图表大模型输出：按「【【【【【」分段。
 * <p>
 * 新格式（5 段）：摘要、建议、ECharts、详细结论；兼容旧格式（3 段）：仅图表+结论。
 */
public final class ChartAiOutputParser {

    private static final String DELIM = "【【【【【";

    private ChartAiOutputParser() {
    }

    @Data
    public static class Parsed {
        /** 数据概览或一句话摘要，旧格式可能为空 */
        private String summary;
        /** 改进建议等，旧格式可能为空 */
        private String suggestions;
        private String genChart;
        private String genResult;
    }

    public static Parsed parse(String raw) {
        if (StringUtils.isBlank(raw)) {
            throw new BusinessException(ErrorCode.OPERATION_ERROR, "AI 返回为空");
        }
        String[] splits = raw.split(DELIM, -1);
        if (splits.length >= 5) {
            Parsed p = new Parsed();
            p.setSummary(trimSeg(splits[1]));
            p.setSuggestions(trimSeg(splits[2]));
            p.setGenChart(trimSeg(splits[3]));
            p.setGenResult(trimSeg(splits[4]));
            return p;
        }
        if (splits.length >= 3) {
            Parsed p = new Parsed();
            p.setSummary(null);
            p.setSuggestions(null);
            p.setGenChart(trimSeg(splits[1]));
            p.setGenResult(trimSeg(splits[2]));
            return p;
        }
        throw new BusinessException(ErrorCode.OPERATION_ERROR, "AI 生成错误：分隔段数不足");
    }

    private static String trimSeg(String s) {
        return s == null ? "" : s.trim();
    }
}
