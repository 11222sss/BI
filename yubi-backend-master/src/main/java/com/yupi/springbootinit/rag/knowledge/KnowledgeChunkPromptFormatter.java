package com.yupi.springbootinit.rag.knowledge;

import com.yupi.springbootinit.config.AgentKnowledgeProperties;
import com.yupi.springbootinit.model.dto.agent.KnowledgeChunkRecord;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.Resource;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * 将 {@link KnowledgeChunkRecord} 格式化为 System Prompt 中的增强片段（明确非事实来源）。
 */
@Component
public class KnowledgeChunkPromptFormatter {

    @Resource
    private AgentKnowledgeProperties knowledgeProperties;

    private DateTimeFormatter timeFormatter;

    @PostConstruct
    public void initFormatter() {
        String pattern = StringUtils.isNotBlank(knowledgeProperties.getUpdatedTimePattern())
                ? knowledgeProperties.getUpdatedTimePattern()
                : "yyyy-MM-dd HH:mm";
        try {
            timeFormatter = DateTimeFormatter.ofPattern(pattern, Locale.CHINA).withZone(ZoneId.systemDefault());
        } catch (Exception e) {
            timeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.CHINA).withZone(ZoneId.systemDefault());
        }
    }

    public String format(KnowledgeChunkRecord chunk) {
        if (chunk == null) {
            return "";
        }
        String label = StringUtils.defaultString(knowledgeProperties.getPromptEnhancementLabel());
        String src = StringUtils.defaultString(chunk.getSourceFile());
        String sec = StringUtils.defaultString(chunk.getSectionTitle());
        String timeStr = formatUpdatedTime(chunk.getUpdatedAtMillis());
        return label + " " + sec + "\n"
                + StringUtils.defaultString(chunk.getText()).trim()
                + "\n(来源: " + src + " | 章节: " + sec + " | 更新: " + timeStr + ")";
    }

    private String formatUpdatedTime(long updatedAtMillis) {
        if (updatedAtMillis <= 0) {
            return StringUtils.defaultString(knowledgeProperties.getClasspathTimeLabel());
        }
        try {
            return timeFormatter.format(Instant.ofEpochMilli(updatedAtMillis));
        } catch (Exception e) {
            return String.valueOf(updatedAtMillis);
        }
    }
}

