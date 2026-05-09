package com.yupi.springbootinit.rag.bi;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.rag.Query;
import org.springframework.ai.rag.preretrieval.query.transformation.QueryTransformer;
import org.springframework.ai.rag.preretrieval.query.transformation.RewriteQueryTransformer;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

/**
 * 查询重写（参照 yu-ai-agent {@code QueryRewriter}），无 ChatModel 时原样返回。
 */
@Component
public class BiAnalyticsQueryRewriter {

    private final QueryTransformer queryTransformer;

    public BiAnalyticsQueryRewriter(
            @Autowired(required = false) @Qualifier("biAnalyticsChatModel") ChatModel biAnalyticsChatModel) {
        if (biAnalyticsChatModel == null) {
            this.queryTransformer = null;
        } else {
            ChatClient.Builder builder = ChatClient.builder(biAnalyticsChatModel);
            this.queryTransformer = RewriteQueryTransformer.builder()
                    .chatClientBuilder(builder)
                    .build();
        }
    }

    public String doQueryRewrite(String prompt) {
        if (queryTransformer == null || prompt == null) {
            return prompt;
        }
        Query query = new Query(prompt);
        Query transformed = queryTransformer.transform(query);
        return transformed.text();
    }
}
