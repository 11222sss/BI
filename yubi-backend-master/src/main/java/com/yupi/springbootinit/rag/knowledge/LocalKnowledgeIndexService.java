package com.yupi.springbootinit.rag.knowledge;

import com.yupi.springbootinit.config.AgentKnowledgeProperties;
import com.yupi.springbootinit.model.dto.agent.KnowledgeChunkRecord;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.stereotype.Service;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Collectors;

/**
 * 本地知识库入口：启动全量加载、可选目录 Watch 热更新、BM25 检索与 Prompt 格式化。
 */
@Service
@Slf4j
@ConditionalOnProperty(prefix = "agent.knowledge", name = "bm25-enabled", havingValue = "true")
public class LocalKnowledgeIndexService {

    private final AtomicReference<List<KnowledgeChunkRecord>> corpus =
            new AtomicReference<>(Collections.emptyList());

    @jakarta.annotation.Resource
    private AgentKnowledgeProperties knowledgeProperties;

    @jakarta.annotation.Resource
    private KnowledgeChunkPromptFormatter chunkPromptFormatter;

    private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "agent-knowledge-reload");
        t.setDaemon(true);
        return t;
    });

    private final Map<WatchKey, Path> watchKeyRoots = new ConcurrentHashMap<>();
    private WatchService globalWatchService;
    private volatile boolean watchStarted;

    @PostConstruct
    public void init() {
        try {
            reloadAll();
        } catch (Exception e) {
            log.error("initial knowledge load failed", e);
        }
        try {
            startFileWatchers();
        } catch (Exception e) {
            log.warn("file watcher not started: {}", e.getMessage());
        }
    }

    @PreDestroy
    public void shutdown() {
        watchStarted = false;
        scheduler.shutdownNow();
        if (globalWatchService != null) {
            try {
                globalWatchService.close();
            } catch (IOException e) {
                log.debug("WatchService close: {}", e.getMessage());
            }
        }
    }

    /**
     * 触发词命中任一才允许进入 BM25（与业务「术语/知识」意图对齐）。
     */
    public boolean shouldActivateKnowledgeRetrieval(String userMessage) {
        if (StringUtils.isBlank(userMessage)) {
            return false;
        }
        String lower = userMessage.toLowerCase(Locale.ROOT);
        List<String> keys = knowledgeProperties.getTriggerKeywords();
        if (keys == null || keys.isEmpty()) {
            return false;
        }
        for (String k : keys) {
            if (StringUtils.isNotBlank(k) && lower.contains(k.toLowerCase(Locale.ROOT))) {
                return true;
            }
        }
        return false;
    }

    /**
     * BM25 TopK，返回已格式化的 Prompt 行（含来源、章节、更新时间元数据）。
     */
    public List<String> searchTopForPrompt(String query, int topK) {
        List<KnowledgeChunkRecord> all = corpus.get();
        if (all.isEmpty() || topK <= 0) {
            return Collections.emptyList();
        }
        List<KnowledgeChunkRecord> ranked;
        try {
            ranked = Bm25Scorer.rankTop(query, new ArrayList<>(all), topK, knowledgeProperties);
        } catch (Exception e) {
            log.warn("BM25 rank failed: {}", e.getMessage());
            return Collections.emptyList();
        }
        List<String> lines = new ArrayList<>();
        for (KnowledgeChunkRecord c : ranked) {
            try {
                lines.add(chunkPromptFormatter.format(c));
            } catch (Exception e) {
                log.warn("format knowledge chunk skipped: {}", e.getMessage());
            }
        }
        return lines;
    }

    /**
     * 全量重建内存索引（Watch 防抖或手动调用）。
     */
    public synchronized void reloadAll() {
        List<KnowledgeChunkRecord> next = new ArrayList<>();
        try {
            if (knowledgeProperties.isClasspathFallback()) {
                next.addAll(loadFromClasspathSafe());
            }
            if (knowledgeProperties.getWatchDirectories() != null) {
                for (String dir : knowledgeProperties.getWatchDirectories()) {
                    if (StringUtils.isBlank(dir)) {
                        continue;
                    }
                    Path root = Paths.get(dir).toAbsolutePath().normalize();
                    if (!Files.isDirectory(root)) {
                        log.warn("agent.knowledge watch directory not found: {}", root);
                        continue;
                    }
                    try {
                        next.addAll(loadFromDirectory(root));
                    } catch (IOException e) {
                        log.warn("load knowledge from {} failed: {}", root, e.getMessage());
                    }
                }
            }
            corpus.set(Collections.unmodifiableList(next));
            log.info("local knowledge index reloaded, chunks={}", next.size());
        } catch (Exception e) {
            log.error("reloadAll knowledge failed", e);
        }
    }

    private List<KnowledgeChunkRecord> loadFromClasspathSafe() {
        try {
            return loadFromClasspath();
        } catch (IOException e) {
            log.warn("classpath knowledge load failed: {}", e.getMessage());
            return Collections.emptyList();
        }
    }

    private List<KnowledgeChunkRecord> loadFromClasspath() throws IOException {
        PathMatchingResourcePatternResolver resolver = new PathMatchingResourcePatternResolver();
        String pattern = StringUtils.isNotBlank(knowledgeProperties.getClasspathPattern())
                ? knowledgeProperties.getClasspathPattern()
                : "classpath:agent/knowledge/*.md";
        Resource[] resources;
        try {
            resources = resolver.getResources(pattern);
        } catch (IOException e) {
            throw e;
        }
        List<KnowledgeChunkRecord> list = new ArrayList<>();
        for (Resource resource : resources) {
            if (resource == null || !resource.exists()) {
                continue;
            }
            try {
                String name = resource.getFilename() != null ? resource.getFilename() : "unknown.md";
                byte[] bytes = readAllBytes(resource);
                if (bytes.length == 0) {
                    continue;
                }
                String text = new String(bytes, StandardCharsets.UTF_8);
                list.addAll(MarkdownKnowledgeChunker.chunkDocument(name, text, 0L, knowledgeProperties));
            } catch (Exception e) {
                log.warn("skip classpath resource {}: {}", resource, e.getMessage());
            }
        }
        return list;
    }

    private static byte[] readAllBytes(org.springframework.core.io.Resource resource) throws IOException {
        try (InputStream in = resource.getInputStream();
             java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream()) {
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) != -1) {
                bos.write(buf, 0, n);
            }
            return bos.toByteArray();
        }
    }

    private List<KnowledgeChunkRecord> loadFromDirectory(Path root) throws IOException {
        List<KnowledgeChunkRecord> list = new ArrayList<>();
        try (java.util.stream.Stream<Path> stream = Files.walk(root)) {
            List<Path> files = stream
                    .filter(p -> p.toString().toLowerCase(Locale.ROOT).endsWith(".md"))
                    .collect(Collectors.toList());
            for (Path file : files) {
                try {
                    long lm = Files.getLastModifiedTime(file).toMillis();
                    String text = new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
                    String name = root.relativize(file).toString().replace('\\', '/');
                    list.addAll(MarkdownKnowledgeChunker.chunkDocument(name, text, lm, knowledgeProperties));
                } catch (Exception e) {
                    log.warn("skip file {}: {}", file, e.getMessage());
                }
            }
        }
        return list;
    }

    private void startFileWatchers() {
        if (knowledgeProperties.getWatchDirectories() == null
                || knowledgeProperties.getWatchDirectories().isEmpty()) {
            return;
        }
        try {
            globalWatchService = FileSystems.getDefault().newWatchService();
        } catch (IOException e) {
            log.warn("cannot create WatchService: {}", e.getMessage());
            return;
        }
        for (String dir : knowledgeProperties.getWatchDirectories()) {
            if (StringUtils.isBlank(dir)) {
                continue;
            }
            Path root = Paths.get(dir).toAbsolutePath().normalize();
            if (!Files.isDirectory(root)) {
                continue;
            }
            try {
                WatchKey key = root.register(globalWatchService, StandardWatchEventKinds.ENTRY_MODIFY,
                        StandardWatchEventKinds.ENTRY_CREATE, StandardWatchEventKinds.ENTRY_DELETE);
                watchKeyRoots.put(key, root);
                log.info("watching knowledge directory: {}", root);
            } catch (IOException e) {
                log.warn("register watch failed for {}: {}", root, e.getMessage());
            }
        }
        if (watchKeyRoots.isEmpty()) {
            return;
        }
        watchStarted = true;
        Thread t = new Thread(this::watchLoop, "agent-knowledge-watch");
        t.setDaemon(true);
        t.start();
    }

    private void watchLoop() {
        while (watchStarted && globalWatchService != null) {
            WatchKey key;
            try {
                key = globalWatchService.take();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            } catch (ClosedWatchServiceException e) {
                break;
            }
            Path root = watchKeyRoots.get(key);
            if (root == null) {
                key.cancel();
                continue;
            }
            boolean mdTouched = false;
            for (WatchEvent<?> ev : key.pollEvents()) {
                if (ev.kind() == StandardWatchEventKinds.OVERFLOW) {
                    mdTouched = true;
                    continue;
                }
                @SuppressWarnings("unchecked")
                Path name = (Path) ev.context();
                if (name != null && name.toString().toLowerCase(Locale.ROOT).endsWith(".md")) {
                    mdTouched = true;
                }
            }
            if (!key.reset()) {
                watchKeyRoots.remove(key);
                continue;
            }
            if (mdTouched) {
                long debounce = Math.max(200L, knowledgeProperties.getReloadDebounceMs());
                scheduler.schedule(this::reloadAll, debounce, TimeUnit.MILLISECONDS);
            }
        }
    }
}

