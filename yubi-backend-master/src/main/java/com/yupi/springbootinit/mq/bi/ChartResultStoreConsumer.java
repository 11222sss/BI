package com.yupi.springbootinit.mq.bi;

import com.google.gson.Gson;
import com.rabbitmq.client.Channel;
import com.yupi.springbootinit.model.dto.chart.ChartResultStoreMessage;
import com.yupi.springbootinit.model.entity.bi.DataExcelFileDO;
import com.yupi.springbootinit.service.bi.DataExcelFileService;
import com.yupi.springbootinit.service.chartresult.ChartResultStorageService;
import lombok.SneakyThrows;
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
 * 图表结果异步持久化消费者
 */
@Component
@Slf4j
public class ChartResultStoreConsumer {

    @Resource
    private DataExcelFileService dataExcelFileService;

    @Resource
    private ChartResultStorageService chartResultStorageService;

    @Resource
    private BiMessageProducer biMessageProducer;

    @Value("${mq.retry.max-times:3}")
    private int maxRetryTimes;

    private final Gson gson = new Gson();

    @SneakyThrows
    @RabbitListener(queues = {BiMqConstant.BI_CHART_RESULT_QUEUE_NAME}, ackMode = "MANUAL")
    public void receiveMessage(String message, Message amqpMessage, Channel channel, @Header(AmqpHeaders.DELIVERY_TAG) long deliveryTag) {
        log.info("receive chart result store message = {}", message);
        try {
            if (StringUtils.isBlank(message)) {
                channel.basicAck(deliveryTag, false);
                return;
            }
            ChartResultStoreMessage storeMessage = gson.fromJson(message, ChartResultStoreMessage.class);
            if (storeMessage == null || storeMessage.getChartId() == null || storeMessage.getChartId() <= 0
                    || storeMessage.getUserId() == null || StringUtils.isBlank(storeMessage.getGenChart())) {
                channel.basicAck(deliveryTag, false);
                return;
            }
            DataExcelFileDO file = dataExcelFileService.getById(storeMessage.getChartId());
            if (file == null) {
                channel.basicAck(deliveryTag, false);
                return;
            }
            chartResultStorageService.storeChartResult(storeMessage.getChartId(), storeMessage.getUserId(), storeMessage.getGenChart());
            channel.basicAck(deliveryTag, false);
        } catch (Exception e) {
            handleRetryOrFail(message, amqpMessage, channel, deliveryTag, e);
        }
    }

    private void handleRetryOrFail(String payload, Message amqpMessage, Channel channel, long deliveryTag, Exception exception) {
        try {
            int retryTimes = extractRetryTimes(amqpMessage);
            if (retryTimes >= maxRetryTimes) {
                biMessageProducer.sendToFailQueue(BiMqConstant.BI_CHART_RESULT_FAIL_ROUTING_KEY, payload);
                channel.basicAck(deliveryTag, false);
                log.error("chart result consume failed and sent to fail queue, retryTimes={}, payload={}", retryTimes, payload, exception);
                return;
            }
            channel.basicNack(deliveryTag, false, false);
            log.warn("chart result consume failed, waiting retry, retryTimes={}, err={}", retryTimes, exception.getMessage());
        } catch (Exception ackEx) {
            log.error("chart result retry ack handling failed, payload={}", payload, ackEx);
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
            if (queue == null || !String.valueOf(queue).contains(BiMqConstant.BI_CHART_RESULT_QUEUE_NAME)) {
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

