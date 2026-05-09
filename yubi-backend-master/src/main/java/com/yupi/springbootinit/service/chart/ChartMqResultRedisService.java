package com.yupi.springbootinit.service.chart;

import com.google.gson.Gson;
import com.yupi.springbootinit.model.dto.chart.ChartMqPendingPayload;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import jakarta.annotation.Resource;
import java.time.Duration;

/**
 * MQ 消费完成后将结果写入 Redis，轮询优先读缓存，未命中再查库并回写缓存。
 */
@Service
@Slf4j
public class ChartMqResultRedisService {

    public static final String POLL_RESULT_KEY_PREFIX = "bi:chart:poll:result:";

    private final Gson gson = new Gson();

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    @Value("${chart.mq-result-redis-ttl-hours:24}")
    private int ttlHours;

    public void cachePollResult(ChartMqPendingPayload payload) {
        if (payload == null || payload.getChartId() == null) {
            return;
        }
        String json = gson.toJson(payload);
        stringRedisTemplate.opsForValue().set(
                POLL_RESULT_KEY_PREFIX + payload.getChartId(),
                json,
                Duration.ofHours(ttlHours));
    }

    public ChartMqPendingPayload getPollResult(long chartId) {
        String json = stringRedisTemplate.opsForValue().get(POLL_RESULT_KEY_PREFIX + chartId);
        if (StringUtils.isBlank(json)) {
            return null;
        }
        try {
            return gson.fromJson(json, ChartMqPendingPayload.class);
        } catch (Exception e) {
            log.warn("parse chart poll cache json failed chartId={}", chartId, e);
            return null;
        }
    }
}
