package com.yupi.springbootinit.rag.pipeline.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * 多路召回 + 条件精排（LLM rerank）配置。
 */
@Data
@Component
@ConfigurationProperties(prefix = "agent.retrieval")
public class AgentRetrievalProperties {

    private boolean enabled = true;

    /** 向量召回 topN（融合前） */
    private int vectorTopN = 30;

    /** BM25 召回 topN（融合前） */
    private int bm25TopN = 30;

    /** 相似历史召回 topN（融合前） */
    private int historyTopN = 15;

    /** 融合后进入精排/截断的候选数 */
    private int fusionTopM = 30;

    /** RRF 常量 k */
    private int rrfK = 60;

    private double weightVector = 1.0d;
    private double weightBm25 = 1.0d;
    private double weightHistory = 0.7d;

    /** 是否启用 LLM rerank */
    private boolean rerankEnabled = true;

    /** 最终用于 prompt 注入的 topK（按你要求固定 3） */
    private int rerankTopK = 3;

    /** 候选数达到该阈值才考虑触发 rerank */
    private int rerankMinCandidates = 15;

    /** 向量置信度低阈值（top1 similarity） */
    private double rerankSimLowThreshold = 0.62d;

    /** 向量头部差距阈值（top1-top2） */
    private double rerankSimGapThreshold = 0.05d;

    /** 触发关键意图关键词 */
    private List<String> rerankIntentKeywords = new ArrayList<>(Arrays.asList(
            "口径", "定义", "怎么算", "统计规则", "指标解释",
            "SQL", "取数", "明细", "where", "join",
            "为什么", "原因", "归因", "下降", "提升", "异常"
    ));

    /** rerank 超时（毫秒），超时降级为融合排序 */
    private long rerankTimeoutMs = 1200L;
}

