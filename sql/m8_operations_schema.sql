USE clinic;
SET NAMES utf8mb4;

CREATE TABLE IF NOT EXISTS operation_audit_log (
    id            BIGINT        NOT NULL AUTO_INCREMENT COMMENT '主键',
    module_code   VARCHAR(32)   NOT NULL COMMENT '模块：CHARGE/PHARMACY/PATIENT',
    action_code   VARCHAR(32)   NOT NULL COMMENT '动作编码',
    biz_type      VARCHAR(32)   NOT NULL COMMENT '业务对象类型',
    biz_id        BIGINT        DEFAULT NULL COMMENT '业务对象ID',
    biz_no        VARCHAR(64)   DEFAULT NULL COMMENT '业务单号快照',
    operator_id   BIGINT        DEFAULT NULL COMMENT '操作账号ID',
    operator_name VARCHAR(64)   DEFAULT NULL COMMENT '操作人姓名快照',
    summary       VARCHAR(1000) DEFAULT NULL COMMENT '变更摘要',
    before_data   VARCHAR(1000) DEFAULT NULL COMMENT '变更前',
    after_data    VARCHAR(1000) DEFAULT NULL COMMENT '变更后',
    create_time   DATETIME      DEFAULT NULL COMMENT '操作时间',
    deleted       TINYINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    KEY idx_audit_module_time (module_code, create_time),
    KEY idx_audit_action_time (action_code, create_time),
    KEY idx_audit_biz_no (biz_no),
    KEY idx_audit_operator (operator_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '关键业务操作审计日志';
