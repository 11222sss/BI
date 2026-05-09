package com.yupi.springbootinit.mq.bi;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.HashMap;
import java.util.Map;

/**
 * BI 消息队列声明（应用启动自动创建）
 */
@Configuration
public class BiMqConfig {

    private static final int RETRY_DELAY_MS = 10_000;

    @Bean
    public DirectExchange biDirectExchange() {
        return new DirectExchange(BiMqConstant.BI_EXCHANGE_NAME, true, false);
    }

    @Bean
    public Queue biQueue() {
        return new Queue(BiMqConstant.BI_QUEUE_NAME, true, false, false, buildRetryArgs(BiMqConstant.BI_ROUTING_RETRY_KEY));
    }

    @Bean
    public Queue biChartResultQueue() {
        return new Queue(BiMqConstant.BI_CHART_RESULT_QUEUE_NAME, true, false, false, buildRetryArgs(BiMqConstant.BI_CHART_RESULT_RETRY_ROUTING_KEY));
    }

    @Bean
    public Queue agentChatPersistQueue() {
        return new Queue(BiMqConstant.AGENT_CHAT_PERSIST_QUEUE_NAME, true, false, false, buildRetryArgs(BiMqConstant.AGENT_CHAT_PERSIST_RETRY_ROUTING_KEY));
    }

    @Bean
    public Queue biRetryQueue() {
        return new Queue(BiMqConstant.BI_QUEUE_RETRY_NAME, true, false, false, buildDeadLetterBackArgs(BiMqConstant.BI_ROUTING_KEY));
    }

    @Bean
    public Queue biChartResultRetryQueue() {
        return new Queue(BiMqConstant.BI_CHART_RESULT_RETRY_QUEUE_NAME, true, false, false, buildDeadLetterBackArgs(BiMqConstant.BI_CHART_RESULT_ROUTING_KEY));
    }

    @Bean
    public Queue agentChatPersistRetryQueue() {
        return new Queue(BiMqConstant.AGENT_CHAT_PERSIST_RETRY_QUEUE_NAME, true, false, false, buildDeadLetterBackArgs(BiMqConstant.AGENT_CHAT_PERSIST_ROUTING_KEY));
    }

    @Bean
    public Queue biFailQueue() {
        return new Queue(BiMqConstant.BI_QUEUE_FAIL_NAME, true);
    }

    @Bean
    public Queue biChartResultFailQueue() {
        return new Queue(BiMqConstant.BI_CHART_RESULT_FAIL_QUEUE_NAME, true);
    }

    @Bean
    public Queue agentChatPersistFailQueue() {
        return new Queue(BiMqConstant.AGENT_CHAT_PERSIST_FAIL_QUEUE_NAME, true);
    }

    @Bean
    public Binding biQueueBinding(@Qualifier("biQueue") Queue biQueue, DirectExchange biDirectExchange) {
        return BindingBuilder.bind(biQueue).to(biDirectExchange).with(BiMqConstant.BI_ROUTING_KEY);
    }

    @Bean
    public Binding biChartResultQueueBinding(@Qualifier("biChartResultQueue") Queue biChartResultQueue, DirectExchange biDirectExchange) {
        return BindingBuilder.bind(biChartResultQueue).to(biDirectExchange).with(BiMqConstant.BI_CHART_RESULT_ROUTING_KEY);
    }

    @Bean
    public Binding agentChatPersistQueueBinding(@Qualifier("agentChatPersistQueue") Queue queue, DirectExchange biDirectExchange) {
        return BindingBuilder.bind(queue).to(biDirectExchange).with(BiMqConstant.AGENT_CHAT_PERSIST_ROUTING_KEY);
    }

    @Bean
    public Binding biRetryQueueBinding(@Qualifier("biRetryQueue") Queue queue, DirectExchange biDirectExchange) {
        return BindingBuilder.bind(queue).to(biDirectExchange).with(BiMqConstant.BI_ROUTING_RETRY_KEY);
    }

    @Bean
    public Binding biChartResultRetryQueueBinding(@Qualifier("biChartResultRetryQueue") Queue queue, DirectExchange biDirectExchange) {
        return BindingBuilder.bind(queue).to(biDirectExchange).with(BiMqConstant.BI_CHART_RESULT_RETRY_ROUTING_KEY);
    }

    @Bean
    public Binding agentChatPersistRetryQueueBinding(@Qualifier("agentChatPersistRetryQueue") Queue queue, DirectExchange biDirectExchange) {
        return BindingBuilder.bind(queue).to(biDirectExchange).with(BiMqConstant.AGENT_CHAT_PERSIST_RETRY_ROUTING_KEY);
    }

    @Bean
    public Binding biFailQueueBinding(@Qualifier("biFailQueue") Queue queue, DirectExchange biDirectExchange) {
        return BindingBuilder.bind(queue).to(biDirectExchange).with(BiMqConstant.BI_ROUTING_FAIL_KEY);
    }

    @Bean
    public Binding biChartResultFailQueueBinding(@Qualifier("biChartResultFailQueue") Queue queue, DirectExchange biDirectExchange) {
        return BindingBuilder.bind(queue).to(biDirectExchange).with(BiMqConstant.BI_CHART_RESULT_FAIL_ROUTING_KEY);
    }

    @Bean
    public Binding agentChatPersistFailQueueBinding(@Qualifier("agentChatPersistFailQueue") Queue queue, DirectExchange biDirectExchange) {
        return BindingBuilder.bind(queue).to(biDirectExchange).with(BiMqConstant.AGENT_CHAT_PERSIST_FAIL_ROUTING_KEY);
    }

    private Map<String, Object> buildRetryArgs(String retryRoutingKey) {
        Map<String, Object> args = new HashMap<>();
        args.put("x-dead-letter-exchange", BiMqConstant.BI_EXCHANGE_NAME);
        args.put("x-dead-letter-routing-key", retryRoutingKey);
        return args;
    }

    private Map<String, Object> buildDeadLetterBackArgs(String routingKey) {
        Map<String, Object> args = new HashMap<>();
        args.put("x-message-ttl", RETRY_DELAY_MS);
        args.put("x-dead-letter-exchange", BiMqConstant.BI_EXCHANGE_NAME);
        args.put("x-dead-letter-routing-key", routingKey);
        return args;
    }
}

