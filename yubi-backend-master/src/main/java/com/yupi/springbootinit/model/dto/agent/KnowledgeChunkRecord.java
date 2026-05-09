package com.yupi.springbootinit.model.dto.agent;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 本地 Markdown 知识分块（含元数据，不参与事实判定，仅术语/规则增强）。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class KnowledgeChunkRecord {

    private String sourceFile;

    /** 标题层级路径，如「一级标题 > 二级标题」 */
    private String sectionTitle;

    /** 文件最后更新时间（毫秒时间戳） */
    private long updatedAtMillis;

    private String text;
}
