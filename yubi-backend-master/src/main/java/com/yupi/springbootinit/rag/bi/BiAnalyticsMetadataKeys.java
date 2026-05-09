package com.yupi.springbootinit.rag.bi;

/**
 * BI 分析知识库文档元数据字段（与 Milvus metadata 一致，供过滤与展示）。
 */
public final class BiAnalyticsMetadataKeys {

    public static final String DOMAIN = "domain";
    public static final String TYPE = "type";
    public static final String METRIC = "metric";
    public static final String PRIORITY = "priority";

    private BiAnalyticsMetadataKeys() {
    }
}
