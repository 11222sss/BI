package com.yupi.springbootinit.mq.bi;

import com.google.gson.Gson;
import com.rabbitmq.client.Channel;
import com.yupi.springbootinit.model.dto.agent.AgentChatPersistMessage;
import com.yupi.springbootinit.model.entity.bi.ChatMessageDO;
import com.yupi.springbootinit.service.bi.ChatMessageService;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.support.AmqpHeaders;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Component;

import jakarta.annotation.Resource;
import java.util.List;
import java.util.Map;

/**
 * Agent 对话长期会话异步持久化消费者（含重试与幂等）
 */
@Component
@Slf4j
public class AgentChatPersistConsumer {

    @Resource
    private ChatMessageService chatMessageService;

    @Resource
    private BiMessageProducer biMessageProducer;

    private final Gson gson = new Gson();

    @Value("${mq.retry.max-times:3}")
    private int maxRetryTimes;

    @RabbitListener(queues = {BiMqConstant.AGENT_CHAT_PERSIST_QUEUE_NAME}, ackMode = "MANUAL")
    public void receiveMessage(String payload, Message amqpMessage, Channel channel, @Header(AmqpHeaders.DELIVERY_TAG) long deliveryTag) {
        try {
            if (StringUtils.isBlank(payload)) {
                channel.basicAck(deliveryTag, false);
                return;
            }
            AgentChatPersistMessage message = gson.fromJson(payload, AgentChatPersistMessage.class);
            if (message == null || message.getUserId() == null || StringUtils.isBlank(message.getRole())
                    || StringUtils.isBlank(message.getMsgKey())) {
                channel.basicAck(deliveryTag, false);
                return;
            }
            Long conversationId = message.getConversationId();
            if (conversationId == null && StringUtils.isNotBlank(message.getMemoryId())) {
                try {
                    conversationId = Long.parseLong(message.getMemoryId().trim());
                } catch (NumberFormatException ignored) {
                    // fall through
                }
            }
            if (conversationId == null) {
                channel.basicAck(deliveryTag, false);
                return;
            }
            ChatMessageDO row = new ChatMessageDO();
            row.setUserId(message.getUserId());
            row.setConversationId(conversationId);
            row.setFileId(0L);
            row.setRole(message.getRole());
            row.setContent(StringUtils.defaultString(message.getContent()));
            row.setToolInfo(message.getToolInfo());
            row.setRagInfo(message.getRagInfo());
            row.setThought(message.getThought());
            row.setTokens(message.getTokens());
            row.setMsgKey(message.getMsgKey());
            row.setStatus(1);
            row.setIsDeleted(0);
            chatMessageService.saveIfAbsentByMsgKey(row);
            channel.basicAck(deliveryTag, false);
        } catch (Exception e) {
            handleRetryOrFail(payload, amqpMessage, channel, deliveryTag, e, BiMqConstant.AGENT_CHAT_PERSIST_RETRY_ROUTING_KEY, BiMqConstant.AGENT_CHAT_PERSIST_FAIL_ROUTING_KEY);
        }
    }

    private void handleRetryOrFail(String payload, Message amqpMessage, Channel channel, long deliveryTag,
                                   Exception exception, String retryRoutingKey, String failRoutingKey) {
        try {
            int retryTimes = extractRetryTimes(amqpMessage);
            if (retryTimes >= maxRetryTimes) {
                biMessageProducer.sendToFailQueue(failRoutingKey, payload);
                channel.basicAck(deliveryTag, false);
                log.error("agent chat persist consume failed and sent to fail queue, retryTimes={}, payload={}", retryTimes, payload, exception);
                return;
            }
            channel.basicNack(deliveryTag, false, false);
            log.warn("agent chat persist consume failed, waiting retry, retryTimes={}, routing={}, err={}",
                    retryTimes, retryRoutingKey, exception.getMessage());
        } catch (Exception ackEx) {
            log.error("agent chat persist retry ack handling failed, payload={}", payload, ackEx);
        }
    }

    @SuppressWarnings("unchecked")
    private int extractRetryTimes(Message amqpMessage) {
        if (amqpMessage == null || amqpMessage.getMessageProperties() == null) {
            return 0;
        }
        Object xDeathObj = amqpMessage.getMessageProperties().getHeaders().get("x-death");
        if (!(xDeathObj instanceof List)) {
            return 0;
        }
        long count = 0L;
        for (Object item : (List<?>) xDeathObj) {
            if (!(item instanceof Map)) {
                continue;
            }
            Map<String, Object> death = (Map<String, Object>) item;
            Object queue = death.get("queue");
            if (queue == null || !String.valueOf(queue).contains(BiMqConstant.AGENT_CHAT_PERSIST_QUEUE_NAME)) {
                continue;
            }
            Object c = death.get("count");
            if (c instanceof Long) {
                count = Math.max(count, (Long) c);
            } else if (c instanceof Integer) {
                count = Math.max(count, ((Integer) c).longValue());
            }
        }
        return (int) count;
    }
}

