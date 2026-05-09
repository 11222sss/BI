package com.yupi.springbootinit.service.bi.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.yupi.springbootinit.mapper.ChatConversationMapper;
import com.yupi.springbootinit.model.entity.bi.ChatConversationDO;
import com.yupi.springbootinit.service.bi.ChatConversationService;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;

@Service
public class ChatConversationServiceImpl extends ServiceImpl<ChatConversationMapper, ChatConversationDO>
        implements ChatConversationService {

    @Override
    public Long getOrCreateConversation(Long userId, String memoryId) {
        if (userId == null) {
            throw new IllegalArgumentException("userId");
        }
        if (StringUtils.isNotBlank(memoryId)) {
            Long id = parseLong(memoryId.trim());
            if (id != null) {
                ChatConversationDO c = getById(id);
                if (c != null && userId.equals(c.getUserId())) {
                    return id;
                }
            }
        }
        ChatConversationDO row = new ChatConversationDO();
        row.setUserId(userId);
        row.setTitle("新会话");
        row.setFileId(0L);
        row.setStatus(1);
        row.setIsDeleted(0);
        save(row);
        return row.getId();
    }

    private static Long parseLong(String s) {
        try {
            return Long.parseLong(s);
        } catch (Exception e) {
            return null;
        }
    }
}
