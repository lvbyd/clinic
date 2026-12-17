USE clinic;
SET NAMES utf8mb4;

CREATE TABLE IF NOT EXISTS ai_conversation (
    id          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    user_id     BIGINT       NOT NULL COMMENT '患者账号ID',
    patient_id  BIGINT       NOT NULL COMMENT '当前就诊人ID',
    title       VARCHAR(120) NOT NULL COMMENT '会话标题，由首条消息截断生成',
    create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    deleted     TINYINT      NOT NULL DEFAULT 0 COMMENT '逻辑删除：0正常 1已删除',
    PRIMARY KEY (id),
    KEY idx_ai_conversation_owner (user_id, patient_id, deleted),
    KEY idx_ai_conversation_update (user_id, patient_id, update_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='AI健康助手会话';

CREATE TABLE IF NOT EXISTS ai_message (
    id              BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    conversation_id BIGINT       NOT NULL COMMENT '所属会话ID',
    role            VARCHAR(16)  NOT NULL COMMENT 'user/assistant/tool/system',
    content         TEXT         DEFAULT NULL COMMENT '消息正文',
    tool_name       VARCHAR(64)  DEFAULT NULL COMMENT '工具名称',
    tool_result     TEXT         DEFAULT NULL COMMENT '工具执行结果，截断保存',
    tokens          INT          DEFAULT NULL COMMENT '助手消息token用量',
    create_time     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    deleted         TINYINT      NOT NULL DEFAULT 0 COMMENT '逻辑删除：0正常 1已删除',
    PRIMARY KEY (id),
    KEY idx_ai_message_conversation (conversation_id, create_time, id),
    KEY idx_ai_message_role (conversation_id, role)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='AI健康助手消息与工具留痕';
