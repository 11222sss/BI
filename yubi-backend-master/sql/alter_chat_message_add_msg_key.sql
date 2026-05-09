-- 为 chat_message 增加 MQ 幂等键（若表已存在可单独执行）
USE BIDB;
ALTER TABLE `chat_message`
    ADD COLUMN `msg_key` VARCHAR(64) NULL COMMENT 'MQ幂等键' AFTER `thought`;
CREATE UNIQUE INDEX `uk_msg_key` ON `chat_message` (`msg_key`);
