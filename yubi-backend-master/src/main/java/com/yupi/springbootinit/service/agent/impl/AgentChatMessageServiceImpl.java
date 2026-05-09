package com.yupi.springbootinit.service.agent.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.yupi.springbootinit.mapper.AgentChatMessageMapper;
import com.yupi.springbootinit.model.entity.agent.AgentChatMessageDO;
import com.yupi.springbootinit.service.agent.AgentChatMessageService;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;

/**
 * Agent 对话消息 Service 实现。
 */
@Service
public class AgentChatMessageServiceImpl extends ServiceImpl<AgentChatMessageMapper, AgentChatMessageDO>
        implements AgentChatMessageService {

    @Override
    public AgentChatMessageDO saveIfAbsentByMsgKey(AgentChatMessageDO row) {
        if (row == null || StringUtils.isBlank(row.getMsgKey())) {
            save(row);
            return row;
        }
        AgentChatMessageDO existed = lambdaQuery()
                .eq(AgentChatMessageDO::getMsgKey, row.getMsgKey())
                .last("limit 1")
                .one();
        if (existed != null) {
            return existed;
        }
        save(row);
        return row;
    }
}

