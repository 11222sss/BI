package com.yupi.springbootinit.chartresult;

import java.util.regex.Pattern;

/**
 * 动态图表结果表名解析与校验（防止 SQL 注入：仅允许 chart_result_ + 正整数）。
 */
public final class ChartResultTableNaming {

    private static final Pattern SAFE_TABLE = Pattern.compile("^chart_result_\\d+$");

    private ChartResultTableNaming() {
    }

    /**
     * 由图表主键生成结果表物理名，例如 chart_result_1987654321。
     *
     * @param chartId 图表 id，必须为正数
     * @return 表名
     * @throws IllegalArgumentException 非法 id
     */
    public static String tableNameForChartId(long chartId) {
        if (chartId <= 0) {
            throw new IllegalArgumentException("chartId must be positive");
        }
        return "chart_result_" + chartId;
    }

    /**
     * 校验表名是否为本系统约定的结果表名（用于 MyBatis ${tableName} 前的最后一道校验）。
     */
    public static boolean isValidResultTableName(String tableName) {
        return tableName != null && SAFE_TABLE.matcher(tableName).matches();
    }
}
