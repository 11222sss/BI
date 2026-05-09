package com.yupi.springbootinit.agent.tools;

import com.yupi.springbootinit.model.entity.User;
import com.yupi.springbootinit.model.entity.bi.DataAnalysisResultDO;
import com.yupi.springbootinit.model.entity.bi.DataExcelFileDO;
import com.yupi.springbootinit.service.bi.DataAnalysisResultService;
import com.yupi.springbootinit.service.bi.DataExcelFileService;
import com.yupi.springbootinit.service.chartresult.ChartResultQueryService;
import com.yupi.springbootinit.utils.bi.BiChartMetricsJson;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;

import jakarta.annotation.Resource;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * BI Agent 可调用的图表相关工具：列表、统计、结果表解读等。
 */
@Component
public class BiChartTool {

    private static final Pattern PURE_NUMBER_PATTERN = Pattern.compile("\\b(\\d{3,20})\\b");

    @Resource
    private DataExcelFileService dataExcelFileService;

    @Resource
    private DataAnalysisResultService dataAnalysisResultService;

    @Resource
    private ChartResultQueryService chartResultQueryService;

    public String listRecentCharts(Long userId, Integer limit) {
        int safeLimit = limit == null ? 5 : Math.max(1, Math.min(limit, 20));
        List<DataExcelFileDO> files = dataExcelFileService.lambdaQuery()
                .eq(DataExcelFileDO::getUserId, userId)
                .orderByDesc(DataExcelFileDO::getCreatedAt)
                .last("limit " + safeLimit)
                .list();
        if (files == null || files.isEmpty()) {
            return "当前用户暂无图表记录。";
        }
        StringBuilder sb = new StringBuilder("最近图表列表：\n");
        for (DataExcelFileDO file : files) {
            DataAnalysisResultDO ar = dataAnalysisResultService.getByFileId(file.getId());
            String type = ar != null ? BiChartMetricsJson.readChartType(ar.getMetrics()) : "";
            String st = ar != null ? StringUtils.defaultString(BiChartMetricsJson.readPipelineStatus(ar.getMetrics())) : "";
            if (StringUtils.isBlank(st) && ar != null && ar.getStatus() != null) {
                Integer s = ar.getStatus();
                if (s == 2) {
                    st = "succeed";
                } else if (s == 3) {
                    st = "failed";
                } else {
                    st = "wait";
                }
            }
            sb.append("- ID=").append(file.getId())
                    .append("，名称=").append(StringUtils.defaultIfBlank(file.getFilename(), "未命名图表"))
                    .append("，类型=").append(StringUtils.defaultIfBlank(type, "未指定"))
                    .append("，状态=").append(StringUtils.defaultIfBlank(st, "unknown"))
                    .append("\n");
        }
        return sb.toString();
    }

    public String summarizeChartStatus(Long userId) {
        Long total = dataExcelFileService.lambdaQuery().eq(DataExcelFileDO::getUserId, userId).count();
        List<DataAnalysisResultDO> list = dataAnalysisResultService.lambdaQuery()
                .eq(DataAnalysisResultDO::getUserId, userId)
                .list();
        long succeed = list.stream().filter(a -> a.getStatus() != null && a.getStatus() == 2).count();
        long failed = list.stream().filter(a -> a.getStatus() != null && a.getStatus() == 3).count();
        long running = list.stream()
                .filter(a -> "running".equalsIgnoreCase(BiChartMetricsJson.readPipelineStatus(a.getMetrics())))
                .count();
        return String.format("图表任务统计：总数=%d，成功=%d，执行中=%d，失败=%d。", total, succeed, running, failed);
    }

    public String recommendChartType(String goal) {
        if (StringUtils.isBlank(goal)) {
            return "无法推荐：分析目标为空。";
        }
        if (containsAny(goal, Arrays.asList("趋势", "变化", "按天", "按月", "时间"))) {
            return "推荐图表类型：折线图（用于时间趋势分析）。";
        }
        if (containsAny(goal, Arrays.asList("占比", "构成", "比例"))) {
            return "推荐图表类型：饼图 / 环形图（用于结构占比分析）。";
        }
        if (containsAny(goal, Arrays.asList("对比", "比较", "排名", "TOP"))) {
            return "推荐图表类型：柱状图 / 条形图（用于分类对比与排名）。";
        }
        if (containsAny(goal, Arrays.asList("相关", "关系", "分布"))) {
            return "推荐图表类型：散点图（用于相关性和分布分析）。";
        }
        return "推荐图表类型：柱状图（通用分类比较场景）。";
    }

    public boolean hasCharts(Long userId) {
        if (userId == null) {
            return false;
        }
        return dataExcelFileService.lambdaQuery()
                .eq(DataExcelFileDO::getUserId, userId)
                .count() > 0;
    }

    public String buildDefaultChartContextForAgent(User user, Long chartIdFromMessage) {
        Long uid = user.getId();
        Long chartId = chartIdFromMessage;
        if (chartId != null) {
            DataExcelFileDO f = dataExcelFileService.getById(chartId);
            if (f == null || !uid.equals(f.getUserId()) || (f.getIsDeleted() != null && f.getIsDeleted() == 1)) {
                chartId = null;
            }
        }
        if (chartId == null) {
            chartId = latestChartId(uid);
        }
        if (chartId == null) {
            return "";
        }
        String line = queryChartResultTable(uid, chartId);
        DataExcelFileDO meta = dataExcelFileService.getById(chartId);
        DataAnalysisResultDO ar = dataAnalysisResultService.getByFileId(chartId);
        String head = "【默认依据图表 id=" + chartId;
        if (meta != null) {
            head += "，名称=" + StringUtils.defaultIfBlank(meta.getFilename(), "未命名");
        }
        head += "】\n";
        if (line.contains("尚未生成结果表") || line.contains("暂无数据")) {
            if (meta != null && ar != null) {
                line = line + " 元信息补充：分析目标=" + StringUtils.defaultString(BiChartMetricsJson.readGoal(ar.getMetrics()))
                        + "；状态=" + StringUtils.defaultIfBlank(BiChartMetricsJson.readPipelineStatus(ar.getMetrics()), "unknown")
                        + "；类型=" + StringUtils.defaultIfBlank(BiChartMetricsJson.readChartType(ar.getMetrics()), "未指定");
            }
        }
        return head + line;
    }

    public String queryChartResultTable(Long userId, Long chartId) {
        if (chartId == null || chartId <= 0) {
            return "未识别到有效图表 id。";
        }
        DataExcelFileDO file = dataExcelFileService.getById(chartId);
        if (file == null || !userId.equals(file.getUserId())) {
            return "未找到该图表，或无访问权限。";
        }
        return chartResultQueryService.buildAgentDescriptionLine(chartId);
    }

    public String buildToolContext(User user, String userMessage, Long chartIdInQuestion) {
        StringBuilder sb = new StringBuilder();
        String lower = userMessage == null ? "" : userMessage.toLowerCase();
        boolean hit = false;
        if (containsAny(lower, Arrays.asList("图表统计", "成功率", "任务状态", "图表状态"))) {
            sb.append("- ").append(summarizeChartStatus(user.getId())).append("\n");
            hit = true;
        }
        if (containsAny(lower, Arrays.asList("最近图表", "我的图表", "图表列表", "最近生成"))) {
            sb.append("- ").append(listRecentCharts(user.getId(), 5)).append("\n");
            hit = true;
        }
        if (containsAny(lower, Arrays.asList("推荐图表", "图表类型", "用什么图", "可视化建议"))) {
            sb.append("- ").append(recommendChartType(userMessage)).append("\n");
            hit = true;
        }
        if (containsAny(lower, Arrays.asList("结果表", "明细表", "chart_result", "查看图表结果", "查图表结果"))) {
            Long finalChartId = chartIdInQuestion;
            if (finalChartId == null) {
                finalChartId = inferChartIdByQuestion(user.getId(), userMessage);
            }
            if (finalChartId == null) {
                sb.append("- 未识别到目标图表，建议补充图表ID或图表名称关键词。\n");
            } else {
                sb.append("- ").append(queryChartResultTable(user.getId(), finalChartId)).append("\n");
            }
            hit = true;
        }
        return hit ? sb.toString() : "";
    }

    private Long inferChartIdByQuestion(Long userId, String question) {
        if (StringUtils.isBlank(question)) {
            return latestChartId(userId);
        }
        Matcher matcher = PURE_NUMBER_PATTERN.matcher(question);
        if (matcher.find()) {
            try {
                return Long.parseLong(matcher.group(1));
            } catch (Exception ignored) {
                // ignore
            }
        }
        List<DataExcelFileDO> files = dataExcelFileService.lambdaQuery()
                .eq(DataExcelFileDO::getUserId, userId)
                .orderByDesc(DataExcelFileDO::getCreatedAt)
                .last("limit 20")
                .list();
        if (files == null || files.isEmpty()) {
            return null;
        }
        final String lower = question.toLowerCase();
        return files.stream()
                .map(f -> {
                    DataAnalysisResultDO ar = dataAnalysisResultService.getByFileId(f.getId());
                    return new ScoredChart(f.getId(), scoreFile(f, ar, lower));
                })
                .max(Comparator.comparingInt(ScoredChart::getScore))
                .filter(scored -> scored.getScore() > 0)
                .map(ScoredChart::getChartId)
                .orElseGet(() -> files.get(0).getId());
    }

    private int scoreFile(DataExcelFileDO file, DataAnalysisResultDO analysis, String questionLower) {
        int score = 0;
        String name = StringUtils.defaultString(file.getFilename()).toLowerCase();
        String goal = analysis != null ? StringUtils.defaultString(BiChartMetricsJson.readGoal(analysis.getMetrics())).toLowerCase() : "";
        String type = analysis != null ? StringUtils.defaultString(BiChartMetricsJson.readChartType(analysis.getMetrics())).toLowerCase() : "";
        if (!name.isEmpty() && questionLower.contains(name)) {
            score += 4;
        }
        if (!type.isEmpty() && questionLower.contains(type)) {
            score += 2;
        }
        String[] tokens = goal.split("[，。；、\\s]+");
        for (String token : tokens) {
            if (token.length() >= 2 && questionLower.contains(token.toLowerCase())) {
                score += 1;
            }
        }
        return score;
    }

    private Long latestChartId(Long userId) {
        DataExcelFileDO latest = dataExcelFileService.lambdaQuery()
                .eq(DataExcelFileDO::getUserId, userId)
                .orderByDesc(DataExcelFileDO::getCreatedAt)
                .last("limit 1")
                .one();
        return latest == null ? null : latest.getId();
    }

    private boolean containsAny(String text, List<String> words) {
        for (String word : words) {
            if (text.contains(word)) {
                return true;
            }
        }
        return false;
    }

    private static class ScoredChart {
        private final Long chartId;
        private final int score;

        ScoredChart(Long chartId, int score) {
            this.chartId = chartId;
            this.score = score;
        }

        public Long getChartId() {
            return chartId;
        }

        public int getScore() {
            return score;
        }
    }
}
