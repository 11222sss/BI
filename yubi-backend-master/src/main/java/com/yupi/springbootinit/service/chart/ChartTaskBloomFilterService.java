package com.yupi.springbootinit.service.chart;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RBloomFilter;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * 登记通过 MQ 异步接口创建的 chartId，轮询时先过布隆过滤器，避免恶意 id 穿透查库。
 */
@Service
@Slf4j
public class ChartTaskBloomFilterService {

    private static final String BLOOM_NAME = "bi:chart:mq:task:bloom";

    @Resource
    private RedissonClient redissonClient;

    @Value("${chart.bloom.expected-insertions:1000000}")
    private long expectedInsertions;

    @Value("${chart.bloom.false-probability:0.01}")
    private double falseProbability;

    private RBloomFilter<String> bloomFilter;
    private java.util.Set<String> localFallback;

    @PostConstruct
    public void init() {
        try {
            RBloomFilter<String> bf = redissonClient.getBloomFilter(BLOOM_NAME);
            boolean created = bf.tryInit(expectedInsertions, falseProbability);
            this.bloomFilter = bf;
            this.localFallback = null;
            log.info("Chart MQ task bloom filter ready, tryInit={}", created);
        } catch (Exception e) {
            log.warn("Chart MQ bloom init skipped (fallback to local set): {}", e.getMessage());
            this.bloomFilter = null;
            this.localFallback = java.util.Collections.newSetFromMap(new java.util.concurrent.ConcurrentHashMap<>());
        }
    }

    public void addTaskId(long chartId) {
        String id = String.valueOf(chartId);
        if (bloomFilter != null) {
            bloomFilter.add(id);
            return;
        }
        if (localFallback != null) {
            localFallback.add(id);
        }
    }

    public boolean mightContainTaskId(long chartId) {
        String id = String.valueOf(chartId);
        if (bloomFilter != null) {
            return bloomFilter.contains(id);
        }
        return localFallback != null && localFallback.contains(id);
    }
}
