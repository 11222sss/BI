package com.yupi.springbootinit.agent.memory;

import com.yupi.springbootinit.config.MilvusConfig;
import com.yupi.springbootinit.model.entity.User;
import com.yupi.springbootinit.model.entity.bi.ChatMessageDO;
import com.yupi.springbootinit.rag.milvus.MilvusVectorStoreService;
import com.yupi.springbootinit.rag.milvus.model.SimilarVectorHit;
import com.yupi.springbootinit.service.bi.ChatMessageService;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;

import jakarta.annotation.Resource;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Milvus 相似历史对话检索（与 BiAgent 原逻辑一致，供 ReAct 预循环与旧路径复用）。
 */
@Component
public class AgentSimilarHistoryRetriever {

    @Resource
    private ChatMessageService chatMessageService;

    @Resource
    private MilvusVectorStoreService milvusVectorStoreService;

    @Resource
    private MilvusConfig milvusConfig;

    public String retrieveSimilarContext(User loginUser, Long currentMessageId, String queryText) {
        if (loginUser == null || loginUser.getId() == null || StringUtils.isBlank(queryText)) {
            return "";
        }
        int topK = milvusConfig.getTopK() == null ? 5 : milvusConfig.getTopK();
        List<SimilarVectorHit> hits = milvusVectorStoreService.searchSimilarMessages(loginUser.getId(), queryText, topK);
        if (hits == null || hits.isEmpty()) {
            return "";
        }
        List<Long> ids = hits.stream()
                .filter(h -> h.getMessageId() != null && !h.getMessageId().equals(currentMessageId))
                .map(SimilarVectorHit::getMessageId)
                .collect(Collectors.toList());
        if (ids.isEmpty()) {
            return "";
        }
        List<ChatMessageDO> rows = chatMessageService.listByIdsOrdered(ids);
        if (rows == null || rows.isEmpty()) {
            return "";
        }
        Map<Long, ChatMessageDO> map = rows.stream().collect(Collectors.toMap(ChatMessageDO::getId, r -> r, (a, b) -> a));
        StringBuilder sb = new StringBuilder();
        sb.append("【相似历史对话（仅供参考，权威低于图表与知识库；可能与本次问题不完全一致）】\n");
        int n = 0;
        for (Long id : ids) {
            ChatMessageDO row = map.get(id);
            if (row == null) {
                continue;
            }
            String r = StringUtils.defaultString(row.getRole());
            String content = StringUtils.defaultString(row.getContent());
            if (StringUtils.isBlank(content)) {
                continue;
            }
            sb.append("- ").append(r).append(": ").append(content.replace("\n", " ")).append("\n");
            n++;
            if (n >= topK) {
                break;
            }
        }
        return n == 0 ? "" : sb.toString();
    }
}

