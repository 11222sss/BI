package com.yupi.springbootinit.agent.memory;

import com.yupi.springbootinit.config.AgentBiFlowProperties;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RBloomFilter;
import org.redisson.api.RedissonClient;
import org.springframework.stereotype.Service;

/**
 * 会话「可能在 MySQL 中存在历史」的布隆过滤器，防 Redis 穿透。
 */
@Service
@Slf4j
public class AgentConversationBloomService {

    private static final long EXPECTED_INSERTIONS = 100_000L;
    private static final double FALSE_PROBABILITY = 0.01;

    @Resource
    private RedissonClient redissonClient;

    @Resource
    private AgentBiFlowProperties agentBiFlowProperties;

    private RBloomFilter<String> bloomFilter;
    private java.util.Set<String> localFallback;

    @PostConstruct
    public void init() {
        try {
            bloomFilter = redissonClient.getBloomFilter(agentBiFlowProperties.getBloomFilterName());
            bloomFilter.tryInit(EXPECTED_INSERTIONS, FALSE_PROBABILITY);
            localFallback = null;
        } catch (Exception e) {
            // 测试/本地未启动 Redis 时降级：避免 Spring Context 无法启动
            log.warn("BloomFilter init skipped (fallback to local set): {}", e.getMessage());
            bloomFilter = null;
            localFallback = java.util.Collections.newSetFromMap(new java.util.concurrent.ConcurrentHashMap<>());
        }
    }

    public boolean mightHaveHistory(Long userId, Long conversationId) {
        if (userId == null || conversationId == null) {
            return false;
        }
        String k = key(userId, conversationId);
        if (bloomFilter != null) {
            return bloomFilter.contains(k);
        }
        // fallback: 没有就认为没有（可能增加一次 MySQL 查询，但不影响正确性）
        return localFallback != null && localFallback.contains(k);
    }

    public void markMayHaveHistory(Long userId, Long conversationId) {
        if (userId == null || conversationId == null) {
            return;
        }
        String k = key(userId, conversationId);
        if (bloomFilter != null) {
            bloomFilter.add(k);
            return;
        }
        if (localFallback != null) {
            localFallback.add(k);
        }
    }

    private static String key(Long userId, Long conversationId) {
        return userId + ":" + conversationId;
    }
}

