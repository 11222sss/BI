package com.yupi.springbootinit.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * BI Agent 流程：Redis 轮次、布隆、Token 预算等（见 application.yml agent.bi.*）
 */
@Data
@Component
@ConfigurationProperties(prefix = "agent.bi")
public class AgentBiFlowProperties {

    /**
     * 仅缓存最近 N 轮（user+assistant 为一轮），对应最多 2N 条消息。
     */
    private int rounds = 5;

    /**
     * Redis 会话历史键前缀
     */
    private String memoryRedisKeyPrefix = "agent:bi:conv:hist:";

    /**
     * 布隆过滤器名称（防穿透：Redis 未命中时是否查 MySQL）
     */
    private String bloomFilterName = "agent:bi:conv:may_exist";

    /**
     * 近似 Prompt token 上限（按字符估算，4 字符≈1 token）
     */
    private int maxPromptTokens = 8000;

    /**
     * ReAct 唯一循环：模型 ↔ 工具（含 Milvus / 知识库 / 图表）最大轮次，与 {@code ToolCallingAgent} 对齐
     */
    private int toolMaxRounds = 3;

    /**
     * 写入 Milvus 会话向量的文本最大字符数（仅摘要式关键片段，非完整对话全文）
     */
    private int milvusEmbedMaxChars = 480;
}
