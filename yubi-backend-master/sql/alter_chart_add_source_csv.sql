-- 异步图表（MQ）需在库中保存原始 CSV，原 chartId(varchar 32) 无法容纳
use yubi;
ALTER TABLE chart
    ADD COLUMN source_csv LONGTEXT NULL COMMENT 'Excel 转 CSV 原始数据，供 MQ 消费重建分析输入' AFTER chartId;
