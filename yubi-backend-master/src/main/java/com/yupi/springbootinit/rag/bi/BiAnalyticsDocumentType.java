package com.yupi.springbootinit.rag.bi;

/**
 * 知识库文档类型（写入元数据 {@link BiAnalyticsMetadataKeys#TYPE}）。
 */
public enum BiAnalyticsDocumentType {

    METRIC_DEFINITION("metric_definition"),
    SQL_TEMPLATE("sql_template"),
    ANALYSIS_METHOD("analysis_method"),
    REPORT_SPEC("report_spec");

    private final String code;

    BiAnalyticsDocumentType(String code) {
        this.code = code;
    }

    public String getCode() {
        return code;
    }
}
