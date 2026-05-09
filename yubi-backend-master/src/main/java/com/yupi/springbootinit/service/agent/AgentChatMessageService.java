package com.yupi.springbootinit.service.agent;

import com.baomidou.mybatisplus.extension.service.IService;
import com.yupi.springbootinit.model.entity.agent.AgentChatMessageDO;

/**
 * Agent 对话消息 Service（MyBatis-Plus）。
 */
public interface AgentChatMessageService extends IService<AgentChatMessageDO> {

    /**
     * 幂等保存：msgKey 已存在则直接返回已存在记录，否则插入新记录。
     */
    AgentChatMessageDO saveIfAbsentByMsgKey(AgentChatMessageDO row);
}

