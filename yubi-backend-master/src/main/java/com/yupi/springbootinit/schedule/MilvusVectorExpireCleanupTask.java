package com.yupi.springbootinit.schedule;

import com.yupi.springbootinit.rag.milvus.MilvusVectorStoreService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import jakarta.annotation.Resource;

/**
 * 定时清理 Milvus 中已过期的对话向量，避免无限增长。
 */
@Component
@Slf4j
public class MilvusVectorExpireCleanupTask {

    @Resource
    private MilvusVectorStoreService milvusVectorStoreService;

    /**
     * 每小时执行一次物理删除
     */
    @Scheduled(cron = "${milvus.expire-cleanup-cron:0 0 * * * ?}")
    public void purgeExpired() {
        try {
            long now = System.currentTimeMillis();
            milvusVectorStoreService.deleteVectorsExpiredBefore(now);
        } catch (Exception e) {
            log.warn("Milvus expire cleanup skipped: {}", e.getMessage());
        }
    }
}
