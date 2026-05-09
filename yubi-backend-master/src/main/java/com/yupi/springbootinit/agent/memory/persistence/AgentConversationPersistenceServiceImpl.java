package com.yupi.springbootinit.agent.memory.persistence;

import com.yupi.springbootinit.mq.bi.BiMessageProducer;
import com.yupi.springbootinit.model.dto.agent.AgentChatPersistMessage;
import com.yupi.springbootinit.model.entity.User;
import com.yupi.springbootinit.model.entity.bi.ChatMessageDO;
import com.yupi.springbootinit.service.bi.ChatMessageService;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import jakarta.annotation.Resource;
import java.util.UUID;

@Service
public class AgentConversationPersistenceServiceImpl implements AgentConversationPersistenceService {

    @Resource
    private ChatMessageService chatMessageService;

    @Resource
    private BiMessageProducer biMessageProducer;

    @Value("${agent.chat.persist-to-mysql:true}")
    private boolean persistToMysql;

    @Value("${agent.chat.async-persist-enabled:true}")
    private boolean asyncPersistEnabled;

    @Value("${agent.chat.persist-sync-first:true}")
    private boolean persistSyncFirst;

    @Override
    public Long persistIfEnabled(User loginUser, Long conversationId, String role, String content, String thought,
            String toolInfo, String ragInfo, Integer tokens) {
        if (!persistToMysql) {
            return null;
        }
        if (loginUser == null || loginUser.getId() == null || conversationId == null) {
            return null;
        }
        String msgKey = UUID.randomUUID().toString().replace("-", "");
        ChatMessageDO row = new ChatMessageDO();
        row.setUserId(loginUser.getId());
        row.setConversationId(conversationId);
        row.setFileId(0L);
        row.setRole(role);
        row.setContent(content);
        row.setMsgKey(msgKey);
        row.setStatus(1);
        row.setIsDeleted(0);
        if (StringUtils.isNotBlank(thought)) {
            row.setThought(thought);
        }
        if (StringUtils.isNotBlank(toolInfo)) {
            row.setToolInfo(toolInfo);
        }
        if (StringUtils.isNotBlank(ragInfo)) {
            row.setRagInfo(ragInfo);
        }
        if (tokens != null) {
            row.setTokens(tokens);
        }

        AgentChatPersistMessage message = new AgentChatPersistMessage();
        message.setUserId(loginUser.getId());
        message.setConversationId(conversationId);
        message.setMemoryId(String.valueOf(conversationId));
        message.setRole(role);
        message.setContent(content);
        message.setMsgKey(msgKey);
        if (StringUtils.isNotBlank(thought)) {
            message.setThought(thought);
        }
        message.setToolInfo(toolInfo);
        message.setRagInfo(ragInfo);
        message.setTokens(tokens);

        boolean mq = asyncPersistEnabled;
        boolean sync = !mq || persistSyncFirst;
        if (sync) {
            chatMessageService.saveIfAbsentByMsgKey(row);
        }
        if (mq) {
            biMessageProducer.sendAgentChatPersistMessage(message);
        }
        return row.getId();
    }
}

