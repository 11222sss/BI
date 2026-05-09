package com.yupi.springbootinit.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * 本地 Markdown 知识库：加载路径、分块、BM25、触发词、召回条数等（全部可外置配置）。
 */
@Data
@Component
@ConfigurationProperties(prefix = "agent.knowledge")
public class AgentKnowledgeProperties {

    /**
     * 是否启用旧版 BM25 本地索引（默认关闭；主链路已切换为 Milvus BI RAG）
     */
    private boolean bm25Enabled = false;

    /**
     * Spring Resource 通配，默认 classpath 下 agent/knowledge 目录内全部 .md
     */
    private String classpathPattern = "classpath:agent/knowledge/*.md";

    /**
     * 额外监视的磁盘目录（绝对或相对工作目录），.md 变更后热重载索引
     */
    private List<String> watchDirectories = new ArrayList<>();

    /**
     * 是否在未配置 watch 时从 classpath 加载（无热更新）
     */
    private boolean classpathFallback = true;

    /**
     * 文件变更后防抖毫秒，避免编辑器多次写入触发连续重载
     */
    private long reloadDebounceMs = 800L;

    /**
     * 分块重叠比例（0.2 = 20%）
     */
    private double chunkOverlapRatio = 0.2d;

    /**
     * 标题下正文超长时，按该上限切分（字符数）
     */
    private int maxChunkChars = 800;

    /**
     * 单块最小长度下限（与 max 共同约束二次切分窗口）
     */
    private int minChunkChars = 200;

    /**
     * BM25 召回条数（术语/规则增强，不参与事实结论）
     */
    private int retrieveTopK = 2;

    /**
     * 触发本地知识检索的关键词（命中任一才激活 BM25；未命中则直接空结果）
     */
    private List<String> triggerKeywords = new ArrayList<>(Arrays.asList(
            "什么是指标", "指标定义", "口径是什么", "知识库"
    ));

    /** BM25 k1 */
    private double bm25K1 = 1.5d;

    /** BM25 b */
    private double bm25B = 0.75d;

    /**
     * 写入 System Prompt 时块前缀说明（勿写死业务事实）
     */
    private String promptEnhancementLabel = "[术语/规则增强，非事实来源]";

    /**
     * 元数据中「更新时间」展示格式（{@link java.time.format.DateTimeFormatter} 模式）
     */
    private String updatedTimePattern = "yyyy-MM-dd HH:mm";

    /** classpath 资源无文件时间时的展示文案 */
    private String classpathTimeLabel = "classpath";
}
