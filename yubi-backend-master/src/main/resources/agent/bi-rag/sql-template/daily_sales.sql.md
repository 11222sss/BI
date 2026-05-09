---
domain: sales
type: sql_template
metric: daily_sales
priority: 2
---
## 日销售汇总 SQL 模板（示例）

```sql
SELECT dt, SUM(pay_amount) AS revenue
FROM dwd_order_pay
WHERE dt = '${bizdate}'
GROUP BY dt;
```

说明：`bizdate` 为业务日期参数，需与分区字段类型一致。
