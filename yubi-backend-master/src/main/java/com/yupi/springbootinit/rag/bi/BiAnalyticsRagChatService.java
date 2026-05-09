package com.yupi.springbootinit.rag.bi;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.MessageChatMemoryAdvisor;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.memory.InMemoryChatMemoryRepository;
import org.springframework.ai.chat.memory.MessageWindowChatMemory;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

/**
 * 统一 RAG 对话入口（参照 yu-ai-agent {@code doChatWithRag}）。
 */
@Service
public class BiAnalyticsRagChatService {

    private final ChatClient chatClient;
    private final VectorStore biAnalyticsVectorStore;
    private final BiAnalyticsQueryRewriter queryRewriter;

    public BiAnalyticsRagChatService(
            @Autowired(required = false) @Qualifier("biAnalyticsChatModel") ChatModel biAnalyticsChatModel,
            @Qualifier("biAnalyticsVectorStore") VectorStore biAnalyticsVectorStore,
            BiAnalyticsQueryRewriter queryRewriter) {
        this.biAnalyticsVectorStore = biAnalyticsVectorStore;
        this.queryRewriter = queryRewriter;
        if (biAnalyticsChatModel == null) {
            this.chatClient = null;
        } else {
            MessageWindowChatMemory mem = MessageWindowChatMemory.builder()
                    .chatMemoryRepository(new InMemoryChatMemoryRepository())
                    .maxMessages(20)
                    .build();
            this.chatClient = ChatClient.builder(biAnalyticsChatModel)
                    .defaultSystem("你是智能 BI 数据分析助手，结合检索到的指标口径、SQL 模板与分析规范回答用户，"
                            + "不要编造未在上下文中出现的具体数字；若知识不足请简要说明。")
                    .defaultAdvisors(MessageChatMemoryAdvisor.builder(mem).build())
                    .build();
        }
    }

    /**
     * RAG 对话：查询重写 → domain/type 过滤检索 → 上下文增强 → 模型作答。
     */
    public String doChatWithRag(String question, String chatId, String domain, String type) {
        if (chatClient == null) {
            throw new IllegalStateException("未配置 agent.streaming.tencent-api-key，无法使用 doChatWithRag（缺少 biAnalyticsChatModel）");
        }
        String rewritten = queryRewriter.doQueryRewrite(question);
        var ragAdvisor = BiAnalyticsRagCustomAdvisorFactory.create(
                biAnalyticsVectorStore,
                domain,
                type,
                0.5,
                3
        );
        return chatClient.prompt()
                .user(rewritten)
                .advisors(spec -> spec.param(ChatMemory.CONVERSATION_ID, chatId))
                .advisors(ragAdvisor)
                .call()
                .chatResponse()
                .getResult()
                .getOutput()
                .getText();
    }
}
