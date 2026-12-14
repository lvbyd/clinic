USE clinic;
SET NAMES utf8mb4;

CREATE TABLE IF NOT EXISTS medicine_batch (
    id              BIGINT      NOT NULL AUTO_INCREMENT COMMENT '主键',
    medicine_id     BIGINT      NOT NULL COMMENT '药品ID',
    batch_no        VARCHAR(32) NOT NULL COMMENT '批号',
    production_date DATE        DEFAULT NULL COMMENT '生产日期',
    expire_date     DATE        NOT NULL COMMENT '有效期至',
    quantity        INT         NOT NULL DEFAULT 0 COMMENT '批次剩余数量',
    create_time     DATETIME    DEFAULT NULL,
    update_time     DATETIME    DEFAULT NULL,
    create_by       VARCHAR(64) DEFAULT NULL,
    deleted         TINYINT     NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_medicine_batch (medicine_id, batch_no),
    KEY idx_expire_date (expire_date),
    KEY idx_medicine (medicine_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '药品批次表';

CREATE TABLE IF NOT EXISTS stock_log (
    id          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    medicine_id BIGINT       NOT NULL COMMENT '药品ID',
    batch_id    BIGINT       DEFAULT NULL COMMENT '批次ID',
    type        TINYINT      NOT NULL COMMENT '1入库 2发药 3退药 4报损',
    quantity    INT          NOT NULL COMMENT '变动数量（正数）',
    biz_no      VARCHAR(32)  DEFAULT NULL COMMENT '业务单号（处方号等）',
    operator_id BIGINT       DEFAULT NULL COMMENT '操作员ID',
    remark      VARCHAR(255) DEFAULT NULL,
    create_time DATETIME     DEFAULT NULL,
    deleted     TINYINT      NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    KEY idx_medicine (medicine_id),
    KEY idx_biz_no (biz_no),
    KEY idx_create_time (create_time)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '库存流水表';

INSERT IGNORE INTO medicine_batch (medicine_id, batch_no, production_date, expire_date, quantity, deleted)
VALUES (1, 'AMX20251101', '2025-11-01', '2027-10-31', 120, 0),
       (1, 'AMX20250815', '2025-08-15', '2026-12-31', 60, 0),
       (2, 'IBU20250901', '2025-09-01', '2027-08-31', 80, 0),
       (3, 'GLC20250601', '2025-06-01', '2026-05-31', 0, 0),
       (4, 'SME20251010', '2025-10-10', '2027-09-30', 50, 0);

UPDATE medicine m
SET stock_total = (SELECT IFNULL(SUM(b.quantity), 0)
                   FROM medicine_batch b
                   WHERE b.medicine_id = m.id
                     AND b.deleted = 0)
WHERE EXISTS (SELECT 1 FROM medicine_batch b WHERE b.medicine_id = m.id AND b.deleted = 0);

SET @sid2 = (SELECT id FROM schedule
             WHERE doctor_id = 1 AND work_date = CURDATE() AND time_slot = '09:00-10:00'
             LIMIT 1);

INSERT INTO registration (reg_no, patient_id, doctor_id, dept_id, schedule_id, reg_fee,
                          source, visit_status, active_flag, reg_time, deleted)
SELECT 'R-DEMO-M5-01', 2, s.doctor_id, s.dept_id, s.id, s.reg_fee, 1, 3, 1,
       DATE_SUB(NOW(), INTERVAL 30 MINUTE), 0
FROM schedule s
WHERE s.id = @sid2
  AND NOT EXISTS (SELECT 1 FROM registration r WHERE r.reg_no = 'R-DEMO-M5-01');

SET @regid2 = (SELECT id FROM registration WHERE reg_no = 'R-DEMO-M5-01' LIMIT 1);

INSERT INTO prescription (pres_no, reg_id, patient_id, doctor_id, diagnosis, advice,
                          total_amount, status, deleted)
SELECT 'P-DEMO-M5-01', r.id, r.patient_id, r.doctor_id, '急性胃肠炎', '清淡饮食，多饮水', 28.10, 2, 0
FROM registration r
WHERE r.id = @regid2
  AND NOT EXISTS (SELECT 1 FROM prescription p WHERE p.pres_no = 'P-DEMO-M5-01');

SET @presid2 = (SELECT id FROM prescription WHERE pres_no = 'P-DEMO-M5-01' LIMIT 1);

INSERT INTO prescription_item (pres_id, medicine_id, medicine_name, spec, quantity, unit_price,
                               dosage, frequency, days, subtotal, deleted)
SELECT @presid2, 1, '阿莫西林胶囊', '0.25g*24粒', 1, 12.50, '口服 2 粒', 'tid', 3, 12.50, 0
WHERE @presid2 IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM prescription_item i WHERE i.pres_id = @presid2 AND i.medicine_id = 1);

INSERT INTO prescription_item (pres_id, medicine_id, medicine_name, spec, quantity, unit_price,
                               dosage, frequency, days, subtotal, deleted)
SELECT @presid2, 4, '蒙脱石散', '3g*10袋', 1, 15.60, '口服 1 袋', 'tid', 3, 15.60, 0
WHERE @presid2 IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM prescription_item i WHERE i.pres_id = @presid2 AND i.medicine_id = 4);

UPDATE schedule
SET remain_num = GREATEST(total_num - (SELECT COUNT(*)
                                       FROM registration
                                       WHERE schedule_id = @sid2
                                         AND visit_status < 5), 0),
    status      = 1
WHERE id = @sid2;
