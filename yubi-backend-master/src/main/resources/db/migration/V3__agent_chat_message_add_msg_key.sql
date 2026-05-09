ALTER TABLE agent_chat_message
    ADD COLUMN msg_key VARCHAR(64) NULL COMMENT '消息幂等键';

CREATE UNIQUE INDEX uk_msg_key ON agent_chat_message (msg_key);
