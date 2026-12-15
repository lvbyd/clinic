USE clinic;
SET NAMES utf8mb4;

CREATE TABLE IF NOT EXISTS refund_request (
    id              BIGINT        NOT NULL AUTO_INCREMENT COMMENT '主键',
    request_no      VARCHAR(32)   NOT NULL COMMENT '退费申请号',
    charge_id       BIGINT        NOT NULL COMMENT '收费单ID',
    patient_id      BIGINT        NOT NULL COMMENT '患者ID',
    pres_id         BIGINT        NOT NULL COMMENT '处方ID',
    reason          VARCHAR(255)  NOT NULL COMMENT '申请原因',
    status          TINYINT       NOT NULL DEFAULT 1 COMMENT '1待审核 2已通过 3已拒绝',
    active_flag     TINYINT       DEFAULT 1 COMMENT '1占用中 NULL已拒绝，用于允许拒绝后重申',
    applicant_id    BIGINT        DEFAULT NULL COMMENT '申请人账号ID',
    apply_time      DATETIME      NOT NULL COMMENT '申请时间',
    reviewer_id     BIGINT        DEFAULT NULL COMMENT '审核人账号ID',
    reviewer_name   VARCHAR(64)   DEFAULT NULL COMMENT '审核人姓名快照',
    review_time     DATETIME      DEFAULT NULL COMMENT '审核时间',
    review_remark   VARCHAR(255)  DEFAULT NULL COMMENT '审核意见',
    create_time     DATETIME      DEFAULT NULL,
    update_time     DATETIME      DEFAULT NULL,
    create_by       VARCHAR(64)   DEFAULT NULL,
    deleted         TINYINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_refund_request_no (request_no),
    UNIQUE KEY uk_refund_charge_active (charge_id, active_flag),
    KEY idx_refund_patient (patient_id),
    KEY idx_refund_status_time (status, apply_time),
    KEY idx_refund_charge (charge_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '患者退费申请审核表';
