-- 若线上已有「旧版」chart_result_{id} 表（无 user_id 列），需按表逐个执行类似语句后再由应用 upsert。
-- 请将 chart_result_你的图表ID 替换为实际表名；user_id 请与 chart 表中对应行的 userId 一致。

-- ALTER TABLE chart_result_1234567890123456789
--     ADD COLUMN user_id BIGINT NOT NULL DEFAULT 0 COMMENT '用户id' AFTER id,
--     ADD KEY idx_user_id (user_id);
-- UPDATE chart_result_1234567890123456789 r
-- INNER JOIN chart c ON c.id = r.chart_id
-- SET r.user_id = c.userId
-- WHERE r.user_id = 0;
