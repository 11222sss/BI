package com.yupi.springbootinit.rag.pipeline;

import com.yupi.springbootinit.config.MilvusConfig;
import com.yupi.springbootinit.model.entity.User;
import com.yupi.springbootinit.model.entity.bi.ChatMessageDO;
import com.yupi.springbootinit.rag.milvus.MilvusVectorStoreService;
import com.yupi.springbootinit.rag.milvus.model.SimilarVectorHit;
import com.yupi.springbootinit.rag.pipeline.model.RetrievedCandidate;
import com.yupi.springbootinit.rag.pipeline.model.RetrievalSource;
import com.yupi.springbootinit.service.bi.ChatMessageService;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 相似历史候选召回（Milvus 会话向量库）。
 */
@Component
@RequiredArgsConstructor
public class SimilarHistoryRetriever {

    private final ChatMessageService chatMessageService;
    private final MilvusVectorStoreService milvusVectorStoreService;
    private final MilvusConfig milvusConfig;

    public List<RetrievedCandidate> retrieve(User loginUser, Long currentMessageId, String queryText, int topN) {
        if (loginUser == null || loginUser.getId() == null || StringUtils.isBlank(queryText) || topN <= 0) {
            return List.of();
        }
        int k = topN > 0 ? topN : (milvusConfig.getTopK() == null ? 5 : milvusConfig.getTopK());
        List<SimilarVectorHit> hits = milvusVectorStoreService.searchSimilarMessages(loginUser.getId(), queryText, k);
        if (hits == null || hits.isEmpty()) {
            return List.of();
        }
        List<Long> ids = hits.stream()
                .filter(h -> h.getMessageId() != null && (currentMessageId == null || !h.getMessageId().equals(currentMessageId)))
                .map(SimilarVectorHit::getMessageId)
                .distinct()
                .limit(k)
                .collect(Collectors.toList());
        if (ids.isEmpty()) {
            return List.of();
        }
        List<ChatMessageDO> rows = chatMessageService.listByIdsOrdered(ids);
        if (rows == null || rows.isEmpty()) {
            return List.of();
        }
        Map<Long, ChatMessageDO> map = rows.stream().collect(Collectors.toMap(ChatMessageDO::getId, r -> r, (a, b) -> a));

        List<RetrievedCandidate> out = new ArrayList<>();
        int rank = 1;
        for (Long id : ids) {
            ChatMessageDO row = map.get(id);
            if (row == null) {
                continue;
            }
            String content = StringUtils.defaultString(row.getContent());
            if (StringUtils.isBlank(content)) {
                continue;
            }
            Map<String, Object> meta = new HashMap<>();
            meta.put("role", StringUtils.defaultString(row.getRole()));
            meta.put("message_id", id);
            out.add(RetrievedCandidate.builder()
                    .id(String.valueOf(id))
                    .source(RetrievalSource.SIMILAR_HISTORY)
                    .title("相似历史: " + meta.get("role"))
                    .text(content)
                    .metadata(meta)
                    .rankInSource(rank++)
                    .build());
            if (rank > k) {
                break;
            }
        }
        return out;
    }
}

