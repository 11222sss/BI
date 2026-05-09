package com.yupi.springbootinit.service.bi.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.yupi.springbootinit.mapper.ChatMessageMapper;
import com.yupi.springbootinit.model.entity.bi.ChatMessageDO;
import com.yupi.springbootinit.service.bi.ChatMessageService;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;

import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

@Service
public class ChatMessageServiceImpl extends ServiceImpl<ChatMessageMapper, ChatMessageDO>
        implements ChatMessageService {

    @Override
    public List<ChatMessageDO> listLastForConversation(Long conversationId, Long userId, int limit) {
        if (conversationId == null || userId == null || limit <= 0) {
            return Collections.emptyList();
        }
        List<ChatMessageDO> rows = lambdaQuery()
                .eq(ChatMessageDO::getConversationId, conversationId)
                .eq(ChatMessageDO::getUserId, userId)
                .orderByDesc(ChatMessageDO::getId)
                .last("limit " + limit)
                .list();
        Collections.reverse(rows);
        return rows;
    }

    @Override
    public boolean saveIfAbsentByMsgKey(ChatMessageDO row) {
        if (row == null) {
            return false;
        }
        if (row.getIsDeleted() == null) {
            row.setIsDeleted(0);
        }
        if (StringUtils.isBlank(row.getMsgKey())) {
            save(row);
            return true;
        }
        ChatMessageDO existed = lambdaQuery().eq(ChatMessageDO::getMsgKey, row.getMsgKey()).one();
        if (existed != null) {
            row.setId(existed.getId());
            return false;
        }
        save(row);
        if (row.getId() == null) {
            ChatMessageDO inserted = lambdaQuery().eq(ChatMessageDO::getMsgKey, row.getMsgKey()).one();
            if (inserted != null) {
                row.setId(inserted.getId());
            }
        }
        return true;
    }

    @Override
    public List<ChatMessageDO> listByIdsOrdered(Collection<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return Collections.emptyList();
        }
        List<ChatMessageDO> list = listByIds(ids);
        list.sort(Comparator.comparing(ChatMessageDO::getId, Comparator.nullsLast(Long::compareTo)));
        return list;
    }
}
