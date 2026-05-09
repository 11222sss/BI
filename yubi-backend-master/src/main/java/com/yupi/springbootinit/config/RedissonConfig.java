package com.yupi.springbootinit.config;

import lombok.Data;
import org.redisson.Redisson;
import org.redisson.api.RedissonClient;
import org.redisson.config.Config;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.util.StringUtils;

@Configuration
@ConfigurationProperties(prefix = "spring.redis")
@Data
public class RedissonConfig {

    private Integer database;

    private String host;

    private Integer port;

    private String password;

    /**
     * 是否在启动时强制连通 Redis（true: 连接失败直接启动失败；false: 降级为 no-op RedissonClient，适合本地/CI 跑测试）。
     */
    private boolean failFast = true;

    @Bean
    public RedissonClient redissonClient() {
        try {
            Config config = new Config();
            var single = config.useSingleServer()
                    .setDatabase(database == null ? 0 : database)
                    .setAddress("redis://" + host + ":" + port);
            if (StringUtils.hasText(password)) {
                single.setPassword(password);
            }
            return Redisson.create(config);
        } catch (Exception e) {
            if (failFast) {
                throw e;
            }
            return (RedissonClient) java.lang.reflect.Proxy.newProxyInstance(
                    RedissonClient.class.getClassLoader(),
                    new Class<?>[]{RedissonClient.class},
                    (proxy, method, args) -> {
                        String name = method != null ? method.getName() : "";
                        if ("shutdown".equals(name) || "close".equals(name)) {
                            return null;
                        }
                        throw new UnsupportedOperationException("Redisson is disabled (spring.redis.fail-fast=false)");
                    });
        }
    }
}
