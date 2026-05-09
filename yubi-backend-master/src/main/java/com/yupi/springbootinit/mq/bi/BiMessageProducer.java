package com.yupi.springbootinit.mq.bi;

import com.google.gson.Gson;
import com.yupi.springbootinit.model.dto.agent.AgentChatPersistMessage;
import com.yupi.springbootinit.model.dto.chart.ChartResultStoreMessage;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;

import jakarta.annotation.Resource;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

@Component
public class BiMessageProducer {

    @Resource
    private RabbitTemplate rabbitTemplate;

    private final Gson gson = new Gson();

    /**
     * 发送消息
     * @param message
     */
    public void sendMessage(String message) {
        sendPersistentJson(BiMqConstant.BI_ROUTING_KEY, message);
    }

    /**
     * 发送图表结果异步持久化消息
     */
    public void sendChartResultStoreMessage(Long chartId) {
        ChartResultStoreMessage message = new ChartResultStoreMessage();
        message.setChartId(chartId);
        sendChartResultStoreMessage(message);
    }

    public void sendChartResultStoreMessage(ChartResultStoreMessage message) {
        sendPersistentJson(BiMqConstant.BI_CHART_RESULT_ROUTING_KEY, gson.toJson(message));
    }

    public void sendAgentChatPersistMessage(AgentChatPersistMessage message) {
        sendPersistentJson(BiMqConstant.AGENT_CHAT_PERSIST_ROUTING_KEY, gson.toJson(message));
    }

    public void sendToFailQueue(String routingKey, String payload) {
        sendPersistentJson(routingKey, payload);
    }

    private void sendPersistentJson(String routingKey, String payload) {
        rabbitTemplate.convertAndSend(
                BiMqConstant.BI_EXCHANGE_NAME,
                routingKey,
                payload,
                msg -> {
                    msg.getMessageProperties().setDeliveryMode(MessageDeliveryMode.PERSISTENT);
                    msg.getMessageProperties().setMessageId(UUID.randomUUID().toString());
                    msg.getMessageProperties().setContentType("application/json");
                    msg.getMessageProperties().setContentEncoding(StandardCharsets.UTF_8.name());
                    return msg;
                }
        );
    }

}

