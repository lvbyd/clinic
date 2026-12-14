USE clinic;
SET NAMES utf8mb4;

CREATE TABLE IF NOT EXISTS schedule (
    id          BIGINT        NOT NULL AUTO_INCREMENT COMMENT '主键',
    doctor_id   BIGINT        NOT NULL COMMENT '医生ID',
    dept_id     BIGINT        NOT NULL COMMENT '科室ID',
    work_date   DATE          NOT NULL COMMENT '出诊日期',
    time_slot   VARCHAR(16)   NOT NULL COMMENT '时段，如 08:00-09:00',
    total_num   INT           NOT NULL DEFAULT 0 COMMENT '号源总数',
    remain_num  INT           NOT NULL DEFAULT 0 COMMENT '剩余号源',
    reg_fee     DECIMAL(10, 2) NOT NULL DEFAULT 10.00 COMMENT '挂号费',
    version     INT           NOT NULL DEFAULT 0 COMMENT '乐观锁版本',
    status      TINYINT       NOT NULL DEFAULT 1 COMMENT '1可挂号 2已满 3已停诊',
    create_time DATETIME      DEFAULT NULL,
    update_time DATETIME      DEFAULT NULL,
    create_by   VARCHAR(64)   DEFAULT NULL,
    deleted     TINYINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_doctor_date_slot (doctor_id, work_date, time_slot),
    KEY idx_dept_date (dept_id, work_date),
    KEY idx_work_date (work_date)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '排班号源表';

CREATE TABLE IF NOT EXISTS registration (
    id            BIGINT        NOT NULL AUTO_INCREMENT COMMENT '主键',
    reg_no        VARCHAR(32)   NOT NULL COMMENT '挂号单号',
    patient_id    BIGINT        NOT NULL COMMENT '患者ID',
    doctor_id     BIGINT        NOT NULL COMMENT '医生ID',
    dept_id       BIGINT        NOT NULL COMMENT '科室ID',
    schedule_id   BIGINT        NOT NULL COMMENT '号源ID',
    reg_fee       DECIMAL(10, 2) NOT NULL DEFAULT 0.00 COMMENT '挂号费',
    source        TINYINT       NOT NULL DEFAULT 1 COMMENT '1现场 2AI导诊',
    visit_status  TINYINT       NOT NULL DEFAULT 1 COMMENT '1待接诊 2接诊中 3已开方 4已完成 5已退号',
    active_flag   TINYINT       DEFAULT 1 COMMENT '1有效 NULL已退号',
    reg_time      DATETIME      NOT NULL COMMENT '挂号时间',
    cancel_time   DATETIME      DEFAULT NULL COMMENT '退号时间',
    cancel_reason VARCHAR(255)  DEFAULT NULL COMMENT '退号原因',
    operator_id   BIGINT        DEFAULT NULL COMMENT '操作员ID',
    create_time   DATETIME      DEFAULT NULL,
    update_time   DATETIME      DEFAULT NULL,
    create_by     VARCHAR(64)   DEFAULT NULL,
    deleted       TINYINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_reg_no (reg_no),
    UNIQUE KEY uk_patient_schedule (patient_id, schedule_id, active_flag),
    KEY idx_patient (patient_id),
    KEY idx_doctor_time (doctor_id, reg_time),
    KEY idx_visit_status (visit_status)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '挂号记录表';

INSERT IGNORE INTO schedule (doctor_id, dept_id, work_date, time_slot, total_num, remain_num, reg_fee, version, status, deleted)
SELECT e.id,
       e.dept_id,
       d.work_date,
       s.time_slot,
       10,
       10,
       CASE e.title WHEN '主任医师' THEN 20.00 WHEN '副主任医师' THEN 15.00 ELSE 10.00 END,
       0,
       1,
       0
FROM employee e
         JOIN department dp ON dp.id = e.dept_id AND dp.can_reg = 1
         CROSS JOIN (SELECT CURDATE() AS work_date
                     UNION ALL SELECT CURDATE() + INTERVAL 1 DAY
                     UNION ALL SELECT CURDATE() + INTERVAL 2 DAY) d
         CROSS JOIN (SELECT '08:00-09:00' AS time_slot
                     UNION ALL SELECT '09:00-10:00'
                     UNION ALL SELECT '14:00-15:00') s
WHERE e.emp_type = 1
  AND e.status = 1
  AND e.deleted = 0;
