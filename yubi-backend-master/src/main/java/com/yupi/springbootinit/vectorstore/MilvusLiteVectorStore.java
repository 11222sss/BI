package com.yupi.springbootinit.vectorstore;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import io.milvus.client.MilvusServiceClient;
import io.milvus.grpc.DataType;
import io.milvus.param.IndexType;
import io.milvus.param.MetricType;
import io.milvus.param.R;
import io.milvus.param.collection.CreateCollectionParam;
import io.milvus.param.collection.FieldType;
import io.milvus.param.collection.HasCollectionParam;
import io.milvus.param.collection.LoadCollectionParam;
import io.milvus.param.dml.DeleteParam;
import io.milvus.param.dml.InsertParam;
import io.milvus.param.dml.SearchParam;
import io.milvus.response.SearchResultsWrapper;
import org.apache.commons.lang3.StringUtils;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.Filter;

import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Milvus Lite 2.2.x 的 VectorStore 实现：直接使用 milvus-sdk-java。
 *
 * <p>Schema（两类集合统一字段名，方便复用过滤表达式）：</p>
 * <ul>
 *     <li>id: VarChar 主键</li>
 *     <li>embedding: FloatVector</li>
 *     <li>text: VarChar</li>
 *     <li>metadata: VarChar（JSON）</li>
 *     <li>domain/type: VarChar（用于 BI 知识库过滤）</li>
 *     <li>user_id/expire_at: Int64（用于会话向量过滤与清理）</li>
 *     <li>memory_id/role: VarChar（会话向量元数据）</li>
 * </ul>
 */
public class MilvusLiteVectorStore implements VectorStore {

    private static final Gson GSON = new Gson();
    private static final Type MAP_TYPE = new TypeToken<Map<String, Object>>() {
    }.getType();

    private final MilvusServiceClient milvus;
    private final EmbeddingModel embeddingModel;
    private final String collectionName;
    private final int embeddingDimension;
    private final MetricType metricType;
    private final IndexType indexType;
    private final String indexParamsJson;
    private volatile boolean initialized;

    public MilvusLiteVectorStore(MilvusServiceClient milvus,
                                 EmbeddingModel embeddingModel,
                                 String collectionName,
                                 int embeddingDimension,
                                 MetricType metricType,
                                 IndexType indexType,
                                 String indexParamsJson) {
        this.milvus = milvus;
        this.embeddingModel = embeddingModel;
        this.collectionName = collectionName;
        this.embeddingDimension = embeddingDimension;
        this.metricType = metricType;
        this.indexType = indexType;
        this.indexParamsJson = indexParamsJson;
    }

    @Override
    public void add(List<Document> documents) {
        if (documents == null || documents.isEmpty()) {
            return;
        }
        ensureInitialized();

        List<String> ids = new ArrayList<>(documents.size());
        List<List<Float>> vectors = new ArrayList<>(documents.size());
        List<String> texts = new ArrayList<>(documents.size());
        List<String> metadataJson = new ArrayList<>(documents.size());
        List<String> domains = new ArrayList<>(documents.size());
        List<String> types = new ArrayList<>(documents.size());
        List<Long> userIds = new ArrayList<>(documents.size());
        List<Long> expireAts = new ArrayList<>(documents.size());
        List<String> memoryIds = new ArrayList<>(documents.size());
        List<String> roles = new ArrayList<>(documents.size());

        for (Document d : documents) {
            if (d == null) {
                continue;
            }
            String id = StringUtils.defaultIfBlank(d.getId(), UUID.randomUUID().toString());
            String text = StringUtils.defaultString(d.getText());
            Map<String, Object> meta = d.getMetadata() != null ? new HashMap<>(d.getMetadata()) : new HashMap<>();

            // 将常用字段冗余为标量字段，便于 Milvus filterExpression（尤其是 domain/type、user_id、expire_at）
            String domain = meta.get("domain") == null ? "" : String.valueOf(meta.get("domain"));
            String type = meta.get("type") == null ? "" : String.valueOf(meta.get("type"));
            Long userId = toLong(meta.get("user_id"));
            Long expireAt = toLong(meta.get("expire_at"));
            String memoryId = meta.get("memory_id") == null ? "" : String.valueOf(meta.get("memory_id"));
            String role = meta.get("role") == null ? "" : String.valueOf(meta.get("role"));

            float[] vec = embeddingModel.embed(Document.builder().text(text).build());
            ids.add(id);
            vectors.add(toFloatList(vec));
            texts.add(text);
            metadataJson.add(GSON.toJson(meta));
            domains.add(domain);
            types.add(type);
            userIds.add(userId == null ? 0L : userId);
            expireAts.add(expireAt == null ? 0L : expireAt);
            memoryIds.add(memoryId);
            roles.add(role);
        }

        if (ids.isEmpty()) {
            return;
        }

        List<InsertParam.Field> fields = new ArrayList<>();
        fields.add(new InsertParam.Field("id", ids));
        fields.add(new InsertParam.Field("embedding", vectors));
        fields.add(new InsertParam.Field("text", texts));
        fields.add(new InsertParam.Field("metadata", metadataJson));
        fields.add(new InsertParam.Field("domain", domains));
        fields.add(new InsertParam.Field("type", types));
        fields.add(new InsertParam.Field("user_id", userIds));
        fields.add(new InsertParam.Field("expire_at", expireAts));
        fields.add(new InsertParam.Field("memory_id", memoryIds));
        fields.add(new InsertParam.Field("role", roles));

        InsertParam insertParam = InsertParam.newBuilder()
                .withCollectionName(collectionName)
                .withFields(fields)
                .build();
        milvus.insert(insertParam);
    }

    @Override
    public void delete(List<String> idList) {
        if (idList == null || idList.isEmpty()) {
            return;
        }
        ensureInitialized();
        List<String> quoted = new ArrayList<>();
        for (String id : idList) {
            if (StringUtils.isBlank(id)) {
                continue;
            }
            quoted.add("\"" + escape(id) + "\"");
        }
        if (quoted.isEmpty()) {
            return;
        }
        String expr = "id in [" + String.join(",", quoted) + "]";
        deleteByExpr(expr);
    }

    @Override
    public void delete(Filter.Expression filterExpression) {
        if (filterExpression == null) {
            return;
        }
        ensureInitialized();
        String expr = renderFilterExpression(filterExpression);
        if (StringUtils.isBlank(expr)) {
            return;
        }
        deleteByExpr(expr);
    }

    @Override
    public List<Document> similaritySearch(SearchRequest request) {
        if (request == null || StringUtils.isBlank(request.getQuery())) {
            return Collections.emptyList();
        }
        ensureInitialized();

        int topK = request.getTopK() <= 0 ? 5 : request.getTopK();
        float[] qvec = embeddingModel.embed(Document.builder().text(request.getQuery()).build());
        List<List<Float>> vectors = List.of(toFloatList(qvec));

        SearchParam.Builder b = SearchParam.newBuilder()
                .withCollectionName(collectionName)
                .withVectorFieldName("embedding")
                .withVectors(vectors)
                .withTopK(topK)
                .withMetricType(metricType)
                .withOutFields(List.of("id", "text", "metadata", "domain", "type", "user_id", "expire_at", "memory_id", "role"));

        if (indexType != null) {
            // 2.2.x: search params 以 JSON 字符串形式传入
            String params = StringUtils.defaultIfBlank(indexParamsJson, "{\"nprobe\":16}");
            b.withParams(params);
        }

        Filter.Expression fe = request.getFilterExpression();
        if (fe != null) {
            String expr = renderFilterExpression(fe);
            if (StringUtils.isNotBlank(expr)) {
                b.withExpr(expr);
            }
        }

        R<io.milvus.grpc.SearchResults> resp = milvus.search(b.build());
        if (resp == null || resp.getData() == null) {
            return Collections.emptyList();
        }

        SearchResultsWrapper wrapper = new SearchResultsWrapper(resp.getData().getResults());
        List<SearchResultsWrapper.IDScore> scores = wrapper.getIDScore(0);
        if (scores == null || scores.isEmpty()) {
            return Collections.emptyList();
        }

        List<?> texts = safeField(wrapper, "text");
        List<?> metas = safeField(wrapper, "metadata");
        List<?> domains = safeField(wrapper, "domain");
        List<?> types = safeField(wrapper, "type");
        List<?> userIds = safeField(wrapper, "user_id");
        List<?> expireAts = safeField(wrapper, "expire_at");
        List<?> memoryIds = safeField(wrapper, "memory_id");
        List<?> roles = safeField(wrapper, "role");

        double threshold = request.getSimilarityThreshold();
        List<Document> out = new ArrayList<>();
        for (int i = 0; i < scores.size(); i++) {
            SearchResultsWrapper.IDScore s = scores.get(i);
            if (s == null) {
                continue;
            }
            String id = s.getStrID() != null ? s.getStrID() : String.valueOf(s.getLongID());
            double score = s.getScore();
            if (threshold > 0 && score < threshold) {
                continue;
            }
            Map<String, Object> meta = new HashMap<>();
            meta.put("score", score);
            String text = valueAt(texts, i);
            String metaJson = valueAt(metas, i);
            if (StringUtils.isNotBlank(metaJson)) {
                try {
                    Map<String, Object> parsed = GSON.fromJson(metaJson, MAP_TYPE);
                    if (parsed != null) {
                        meta.putAll(parsed);
                    }
                } catch (Exception ignored) {
                    // ignore
                }
            }
            putIfNotBlank(meta, "domain", valueAt(domains, i));
            putIfNotBlank(meta, "type", valueAt(types, i));
            putIfNotBlank(meta, "memory_id", valueAt(memoryIds, i));
            putIfNotBlank(meta, "role", valueAt(roles, i));
            Long uid = toLong(valueObjAt(userIds, i));
            Long exp = toLong(valueObjAt(expireAts, i));
            if (uid != null && uid > 0) {
                meta.put("user_id", uid);
            }
            if (exp != null && exp > 0) {
                meta.put("expire_at", exp);
            }

            Document d = Document.builder()
                    .id(id)
                    .text(StringUtils.defaultString(text))
                    .metadata(meta)
                    .build();
            trySetScore(d, score);
            out.add(d);
        }
        return out;
    }

    private void deleteByExpr(String expr) {
        DeleteParam param = DeleteParam.newBuilder()
                .withCollectionName(collectionName)
                .withExpr(expr)
                .build();
        milvus.delete(param);
    }

    private void ensureInitialized() {
        if (initialized) {
            return;
        }
        synchronized (this) {
            if (initialized) {
                return;
            }
            HasCollectionParam has = HasCollectionParam.newBuilder()
                    .withCollectionName(collectionName)
                    .build();
            R<Boolean> hasResp = milvus.hasCollection(has);
            boolean exists = hasResp != null && Boolean.TRUE.equals(hasResp.getData());
            if (!exists) {
                createCollection();
            }
            milvus.loadCollection(LoadCollectionParam.newBuilder().withCollectionName(collectionName).build());
            initialized = true;
        }
    }

    private void createCollection() {
        FieldType id = FieldType.newBuilder()
                .withName("id")
                .withDataType(DataType.VarChar)
                .withMaxLength(128)
                .withPrimaryKey(true)
                .withAutoID(false)
                .build();
        FieldType embedding = FieldType.newBuilder()
                .withName("embedding")
                .withDataType(DataType.FloatVector)
                .withDimension(embeddingDimension)
                .build();
        FieldType text = FieldType.newBuilder()
                .withName("text")
                .withDataType(DataType.VarChar)
                .withMaxLength(65535)
                .build();
        FieldType metadata = FieldType.newBuilder()
                .withName("metadata")
                .withDataType(DataType.VarChar)
                .withMaxLength(65535)
                .build();
        FieldType domain = FieldType.newBuilder()
                .withName("domain")
                .withDataType(DataType.VarChar)
                .withMaxLength(128)
                .build();
        FieldType type = FieldType.newBuilder()
                .withName("type")
                .withDataType(DataType.VarChar)
                .withMaxLength(128)
                .build();
        FieldType userId = FieldType.newBuilder()
                .withName("user_id")
                .withDataType(DataType.Int64)
                .build();
        FieldType expireAt = FieldType.newBuilder()
                .withName("expire_at")
                .withDataType(DataType.Int64)
                .build();
        FieldType memoryId = FieldType.newBuilder()
                .withName("memory_id")
                .withDataType(DataType.VarChar)
                .withMaxLength(128)
                .build();
        FieldType role = FieldType.newBuilder()
                .withName("role")
                .withDataType(DataType.VarChar)
                .withMaxLength(32)
                .build();

        CreateCollectionParam create = CreateCollectionParam.newBuilder()
                .withCollectionName(collectionName)
                .withDescription("yubi vector store (milvus lite 2.2.x)")
                .withShardsNum(2)
                .addFieldType(id)
                .addFieldType(embedding)
                .addFieldType(text)
                .addFieldType(metadata)
                .addFieldType(domain)
                .addFieldType(type)
                .addFieldType(userId)
                .addFieldType(expireAt)
                .addFieldType(memoryId)
                .addFieldType(role)
                .build();
        milvus.createCollection(create);

        // 2.2.x: 不强依赖建索引，避免不同 Lite 发行版 indexType 支持差异导致启动失败
    }

    private static List<Float> toFloatList(float[] vec) {
        if (vec == null || vec.length == 0) {
            return List.of();
        }
        List<Float> out = new ArrayList<>(vec.length);
        for (float v : vec) {
            out.add(v);
        }
        return out;
    }

    private static String renderFilterExpression(Filter.Expression fe) {
        // Spring AI 的 Filter.Expression 在不同版本可能有不同实现；优先使用 toString 的渲染结果
        String s = fe.toString();
        return s == null ? "" : s.trim();
    }

    private static String escape(String s) {
        return s.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    private static Long toLong(Object v) {
        if (v == null) {
            return null;
        }
        if (v instanceof Number n) {
            return n.longValue();
        }
        try {
            return Long.parseLong(String.valueOf(v));
        } catch (Exception e) {
            return null;
        }
    }

    private static void trySetScore(Document d, double score) {
        try {
            // Spring AI Document 在不同版本中 score 的 setter 可能存在也可能不存在
            d.getClass().getMethod("setScore", Double.class).invoke(d, score);
        } catch (Exception ignored) {
            // ignore
        }
    }

    private static List<?> safeField(SearchResultsWrapper wrapper, String name) {
        try {
            return wrapper.getFieldData(name, 0);
        } catch (Exception e) {
            return List.of();
        }
    }

    private static String valueAt(List<?> list, int idx) {
        Object o = valueObjAt(list, idx);
        return o == null ? "" : String.valueOf(o);
    }

    private static Object valueObjAt(List<?> list, int idx) {
        if (list == null || idx < 0 || idx >= list.size()) {
            return null;
        }
        return list.get(idx);
    }

    private static void putIfNotBlank(Map<String, Object> meta, String key, String val) {
        if (meta == null) {
            return;
        }
        if (StringUtils.isNotBlank(val)) {
            meta.put(key, val);
        }
    }
}

