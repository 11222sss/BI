package com.yupi.springbootinit.service.bi;

import com.baomidou.mybatisplus.extension.service.IService;
import com.yupi.springbootinit.model.entity.bi.ChatMessageDO;

import java.util.Collection;
import java.util.List;

public interface ChatMessageService extends IService<ChatMessageDO> {

    List<ChatMessageDO> listLastForConversation(Long conversationId, Long userId, int limit);

    /**
     * 幂等插入（msg_key 已存在则跳过）
     */
    boolean saveIfAbsentByMsgKey(ChatMessageDO row);

    List<ChatMessageDO> listByIdsOrdered(Collection<Long> ids);
}
