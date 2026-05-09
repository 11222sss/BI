-- =============================================================================
-- 新库 BIDB：user 表 + 会话 / Excel 分析五张表（可单独使用本库）
-- 字符集与排序规则与 sql/create_table.sql 中表一致：utf8mb4 + utf8mb4_unicode_ci
-- 说明：未新增任何「列」；仅比最初 DDL 多以下索引/约束（便于列表与去重）：
-- 五张业务表主键 id：Java 侧 MyBatis-Plus IdType.ASSIGN_ID（雪花算法），新数据不再使用 1,2,3 小自增。
--   chat_conversation.idx_user_created (user_id, created_at)
--   chat_message.idx_conv_created (conversation_id, created_at)
--   data_excel_row.uk_file_row UNIQUE (file_id, row_num)
-- =============================================================================

CREATE DATABASE IF NOT EXISTS `BIDB`
    DEFAULT CHARACTER SET utf8mb4
    DEFAULT COLLATE utf8mb4_unicode_ci;

USE `BIDB`;

-- -----------------------------------------------------------------------------
-- 用户表（与 sql/create_table.sql 一致）
-- -----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `user`
(
    `id`           bigint auto_increment comment 'id' primary key,
    `userAccount`  varchar(256)                           not null comment '账号',
    `userPassword` varchar(512)                           not null comment '密码',
    `userName`     varchar(256)                           null comment '用户昵称',
    `userAvatar`   varchar(1024)                          null comment '用户头像',
    `userRole`     varchar(256) default 'user'            not null comment '用户角色：user/admin',
    `createTime`   datetime     default CURRENT_TIMESTAMP not null comment '创建时间',
    `updateTime`   datetime     default CURRENT_TIMESTAMP not null on update CURRENT_TIMESTAMP comment '更新时间',
    `isDelete`     tinyint      default 0                 not null comment '是否删除',
    index idx_userAccount (userAccount)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='用户';

-- -----------------------------------------------------------------------------
-- 用户会话表
-- -----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `chat_conversation`
(
    `id`         bigint unsigned NOT NULL AUTO_INCREMENT COMMENT '会话ID(应用 ASSIGN_ID 雪花)',
    `user_id`    bigint            NOT NULL COMMENT '用户ID',
    `title`      varchar(255)               DEFAULT NULL COMMENT '会话标题',
    `file_id`    bigint                     DEFAULT 0 COMMENT '关联的Excel文件ID，0=无',
    `status`     tinyint           NOT NULL DEFAULT 1 COMMENT '1正常 2禁用',
    `is_deleted` tinyint           NOT NULL DEFAULT 0 COMMENT '0未删除 1已删除',
    `created_at` datetime          NOT NULL DEFAULT CURRENT_TIMESTAMP,
    `updated_at` datetime          NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (`id`),
    KEY `idx_user_id` (`user_id`),
    KEY `idx_file_id` (`file_id`),
    KEY `idx_user_created` (`user_id`, `created_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='用户会话表';

-- -----------------------------------------------------------------------------
-- 聊天消息表
-- -----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `chat_message`
(
    `id`               bigint unsigned NOT NULL AUTO_INCREMENT COMMENT '消息ID(应用 ASSIGN_ID 雪花)',
    `conversation_id`  bigint            NOT NULL COMMENT '会话ID',
    `user_id`          bigint            NOT NULL COMMENT '用户ID',
    `file_id`          bigint                     DEFAULT 0 COMMENT '关联Excel文件ID，0=无',
    `role`             varchar(20)       NOT NULL COMMENT 'user/assistant/system/tool',
    `content`          longtext COMMENT '消息内容',
    `tool_info`        json COMMENT '工具调用信息',
    `rag_info`         json COMMENT 'RAG检索信息',
    `thought`          longtext COMMENT 'AI思考过程(ReAct/CoT)',
    `msg_key`          varchar(64)                DEFAULT NULL COMMENT 'MQ幂等键',
    `tokens`           int                        DEFAULT 0 COMMENT 'token消耗',
    `status`           tinyint           NOT NULL DEFAULT 1 COMMENT '1正常 2失败',
    `is_deleted`       tinyint           NOT NULL DEFAULT 0 COMMENT '0未删除 1已删除',
    `created_at`       datetime          NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (`id`),
    KEY `idx_conversation_id` (`conversation_id`),
    KEY `idx_user_id` (`user_id`),
    KEY `idx_file_id` (`file_id`),
    KEY `idx_conv_created` (`conversation_id`, `created_at`),
    UNIQUE KEY `uk_msg_key` (`msg_key`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='聊天消息表';

-- -----------------------------------------------------------------------------
-- Excel 上传文件表
-- -----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `data_excel_file`
(
    `id`               bigint unsigned NOT NULL AUTO_INCREMENT COMMENT '文件ID(应用 ASSIGN_ID 雪花)',
    `user_id`          bigint            NOT NULL COMMENT '用户ID',
    `conversation_id`  bigint                     DEFAULT 0 COMMENT '所属会话ID',
    `filename`         varchar(255)      NOT NULL COMMENT '原始文件名',
    `file_suffix`      varchar(20)       NOT NULL COMMENT '文件类型xlsx/xls',
    `file_size`        int               NOT NULL DEFAULT 0 COMMENT '文件大小byte',
    `status`           tinyint           NOT NULL DEFAULT 1 COMMENT '1解析中 2已完成 3失败',
    `is_deleted`       tinyint           NOT NULL DEFAULT 0 COMMENT '0未删除 1已删除',
    `created_at`       datetime          NOT NULL DEFAULT CURRENT_TIMESTAMP,
    `updated_at`       datetime          NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (`id`),
    KEY `idx_user_id` (`user_id`),
    KEY `idx_conversation_id` (`conversation_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='Excel上传文件表';

-- -----------------------------------------------------------------------------
-- Excel 原始数据行表
-- -----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `data_excel_row`
(
    `id`         bigint unsigned NOT NULL AUTO_INCREMENT COMMENT 'ID(应用 ASSIGN_ID 雪花)',
    `file_id`    bigint            NOT NULL COMMENT '文件ID',
    `user_id`    bigint            NOT NULL COMMENT '用户ID',
    `row_num`    int               NOT NULL COMMENT '行号',
    `row_data`   json              NOT NULL COMMENT '行数据JSON{列名:值}',
    `is_deleted` tinyint           NOT NULL DEFAULT 0 COMMENT '0未删除 1已删除',
    `created_at` datetime          NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_file_row` (`file_id`, `row_num`),
    KEY `idx_file_id` (`file_id`),
    KEY `idx_user_id` (`user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='Excel原始数据表';

-- -----------------------------------------------------------------------------
-- AI 数据分析结果表
-- -----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `data_analysis_result`
(
    `id`               bigint unsigned NOT NULL AUTO_INCREMENT COMMENT '分析ID(应用 ASSIGN_ID 雪花)',
    `file_id`          bigint            NOT NULL COMMENT '文件ID',
    `user_id`          bigint            NOT NULL COMMENT '用户ID',
    `conversation_id`  bigint                     DEFAULT 0 COMMENT '会话ID',
    `summary`          text COMMENT '数据概览',
    `metrics`          json COMMENT '关键指标',
    `analysis`         longtext COMMENT '详细分析',
    `suggestions`      longtext COMMENT '结论建议',
    `chart_config`     json COMMENT '图表配置',
    `tokens`           int                        DEFAULT 0 COMMENT 'token消耗',
    `status`           tinyint           NOT NULL DEFAULT 1 COMMENT '1分析中 2完成 3失败',
    `is_deleted`       tinyint           NOT NULL DEFAULT 0 COMMENT '0未删除 1已删除',
    `created_at`       datetime          NOT NULL DEFAULT CURRENT_TIMESTAMP,
    `updated_at`       datetime          NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_file_id` (`file_id`),
    KEY `idx_user_id` (`user_id`),
    KEY `idx_conversation_id` (`conversation_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='AI数据分析结果表';

-- -----------------------------------------------------------------------------
-- 可选：已有库若仍依赖 AUTO_INCREMENT 裸插入，可将自增起点抬高（主路径为 Java ASSIGN_ID 显式 id）
-- ALTER TABLE `chat_conversation` AUTO_INCREMENT = 1000000000000000001;
-- ALTER TABLE `chat_message` AUTO_INCREMENT = 1000000000000000001;
-- ALTER TABLE `data_excel_file` AUTO_INCREMENT = 1000000000000000001;
-- ALTER TABLE `data_excel_row` AUTO_INCREMENT = 1000000000000000001;
-- ALTER TABLE `data_analysis_result` AUTO_INCREMENT = 1000000000000000001;
