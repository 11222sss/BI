CREATE TABLE IF NOT EXISTS agent_chat_message (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY COMMENT '主键',
  user_id BIGINT NOT NULL COMMENT '用户id',
  memory_id VARCHAR(64) NOT NULL COMMENT '会话id',
  role VARCHAR(32) NOT NULL COMMENT '角色(user/assistant/tool)',
  content LONGTEXT NULL COMMENT '消息内容',
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  KEY idx_user_id (user_id),
  KEY idx_memory_id (memory_id),
  KEY idx_create_time (create_time)
) COMMENT='Agent 对话消息表';

