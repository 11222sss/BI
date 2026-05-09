package com.yupi.springbootinit.service.bi;

import com.baomidou.mybatisplus.extension.service.IService;
import com.yupi.springbootinit.model.entity.bi.ChatConversationDO;

public interface ChatConversationService extends IService<ChatConversationDO> {

    /**
     * memoryId 为空或非法时新建会话；否则校验归属后返回会话 id。
     */
    Long getOrCreateConversation(Long userId, String memoryId);
}
