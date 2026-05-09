package com.yupi.springbootinit.config;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.env.EnvironmentPostProcessor;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 当 {@code milvus.enabled=false} 时排除 Spring AI Milvus 自动配置，避免启动期连接 gRPC 超时。
 */
public class MilvusDisabledEnvironmentPostProcessor implements EnvironmentPostProcessor {

    private static final String EXCLUDE =
            "org.springframework.ai.vectorstore.milvus.autoconfigure.MilvusVectorStoreAutoConfiguration";

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        Boolean enabled = environment.getProperty("milvus.enabled", Boolean.class);
        if (enabled == null || enabled) {
            return;
        }
        List<String> excludes = new ArrayList<>();
        Binder.get(environment).bind("spring.autoconfigure.exclude", Bindable.listOf(String.class))
                .ifBound(excludes::addAll);
        if (excludes.stream().noneMatch(s -> s.contains("MilvusVectorStoreAutoConfiguration"))) {
            excludes.add(EXCLUDE);
        }
        Map<String, Object> map = new HashMap<>();
        map.put("spring.autoconfigure.exclude", excludes);
        environment.getPropertySources().addFirst(new MapPropertySource("milvusDisabledAutoExclude", map));
    }
}
