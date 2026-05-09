package com.yupi.springbootinit.rag.bi;

import org.apache.commons.lang3.StringUtils;
import org.springframework.ai.vectorstore.filter.Filter;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;

/**
 * Milvus / Spring AI 元数据过滤：{@link Filter.Expression}（Spring AI 1.x 检索器要求类型化表达式，而非纯字符串）。
 */
public final class BiAnalyticsRagFilterExpressions {

    private BiAnalyticsRagFilterExpressions() {
    }

    public static Filter.Expression buildExpression(String domain, String type) {
        boolean hasDomain = StringUtils.isNotBlank(domain);
        boolean hasType = StringUtils.isNotBlank(type);
        if (!hasDomain && !hasType) {
            return null;
        }
        FilterExpressionBuilder fb = new FilterExpressionBuilder();
        if (hasDomain && hasType) {
            return fb.and(
                    fb.eq(BiAnalyticsMetadataKeys.DOMAIN, domain.trim()),
                    fb.eq(BiAnalyticsMetadataKeys.TYPE, type.trim())
            ).build();
        }
        if (hasDomain) {
            return fb.eq(BiAnalyticsMetadataKeys.DOMAIN, domain.trim()).build();
        }
        return fb.eq(BiAnalyticsMetadataKeys.TYPE, type.trim()).build();
    }
}
