USE clinic;
SET NAMES utf8mb4;

CREATE TABLE IF NOT EXISTS prescription (
    id           BIGINT        NOT NULL AUTO_INCREMENT COMMENT '主键',
    pres_no      VARCHAR(32)   NOT NULL COMMENT '处方号',
    reg_id       BIGINT        NOT NULL COMMENT '挂号ID',
    patient_id   BIGINT        NOT NULL COMMENT '患者ID',
    doctor_id    BIGINT        NOT NULL COMMENT '医生ID',
    diagnosis    VARCHAR(255)  NOT NULL COMMENT '诊断',
    advice       VARCHAR(500)  DEFAULT NULL COMMENT '医嘱',
    total_amount DECIMAL(10, 2) NOT NULL DEFAULT 0.00 COMMENT '处方金额',
    status       TINYINT       NOT NULL DEFAULT 1 COMMENT '1待缴费 2已缴费 3已发药 4已退药',
    create_time  DATETIME      DEFAULT NULL,
    update_time  DATETIME      DEFAULT NULL,
    create_by    VARCHAR(64)   DEFAULT NULL,
    deleted      TINYINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_pres_no (pres_no),
    UNIQUE KEY uk_reg_id (reg_id),
    KEY idx_patient (patient_id),
    KEY idx_doctor (doctor_id),
    KEY idx_status (status)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '处方表';

CREATE TABLE IF NOT EXISTS prescription_item (
    id            BIGINT        NOT NULL AUTO_INCREMENT COMMENT '主键',
    pres_id       BIGINT        NOT NULL COMMENT '处方ID',
    medicine_id   BIGINT        NOT NULL COMMENT '药品ID',
    medicine_name VARCHAR(64)   NOT NULL COMMENT '药品名称快照',
    spec          VARCHAR(64)   DEFAULT NULL COMMENT '规格快照',
    quantity      INT           NOT NULL DEFAULT 1 COMMENT '数量',
    unit_price    DECIMAL(10, 2) NOT NULL DEFAULT 0.00 COMMENT '单价快照',
    dosage        VARCHAR(64)   DEFAULT NULL COMMENT '用法用量',
    frequency     VARCHAR(32)   DEFAULT NULL COMMENT '频次',
    days          INT           DEFAULT NULL COMMENT '天数',
    subtotal      DECIMAL(10, 2) NOT NULL DEFAULT 0.00 COMMENT '小计',
    create_time   DATETIME      DEFAULT NULL,
    deleted       TINYINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    KEY idx_pres_id (pres_id),
    KEY idx_medicine (medicine_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '处方明细表';

CREATE TABLE IF NOT EXISTS prescription_audit (
    id         BIGINT        NOT NULL AUTO_INCREMENT COMMENT '主键',
    pres_id    BIGINT        NOT NULL COMMENT '处方ID',
    risk_level TINYINT       NOT NULL DEFAULT 1 COMMENT '1低 2中 3高',
    risk_items TEXT          DEFAULT NULL COMMENT '风险项 JSON',
    ai_suggest VARCHAR(1000) DEFAULT NULL COMMENT 'AI 建议',
    auditor_id BIGINT        DEFAULT NULL COMMENT '审核药师ID',
    result     TINYINT       DEFAULT NULL COMMENT '1通过 2退回',
    audit_time DATETIME      DEFAULT NULL,
    create_time DATETIME     DEFAULT NULL,
    deleted    TINYINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    KEY idx_pres_id (pres_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '处方审核记录表';

UPDATE employee
SET user_id = (SELECT id FROM sys_user WHERE username = 'doctor' LIMIT 1)
WHERE emp_no = 'D001';

SET @sid = (SELECT id FROM schedule
            WHERE doctor_id = 1 AND work_date = CURDATE() AND time_slot = '08:00-09:00'
            LIMIT 1);

INSERT INTO registration (reg_no, patient_id, doctor_id, dept_id, schedule_id, reg_fee,
                          source, visit_status, active_flag, reg_time, deleted)
SELECT CONCAT('R', DATE_FORMAT(CURDATE(), '%Y%m%d'), '9900', LPAD(p.id, 2, '0')),
       p.id, s.doctor_id, s.dept_id, s.id, s.reg_fee, 1, 1, 1, NOW(), 0
FROM patient p
         JOIN schedule s ON s.id = @sid
WHERE p.id IN (1, 2)
  AND NOT EXISTS (SELECT 1 FROM registration r
                  WHERE r.patient_id = p.id AND r.schedule_id = @sid);

UPDATE schedule
SET remain_num = GREATEST(total_num - (SELECT COUNT(*)
                                       FROM registration
                                       WHERE schedule_id = @sid
                                         AND visit_status < 5), 0)
WHERE id = @sid;
