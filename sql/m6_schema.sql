USE clinic;
SET NAMES utf8mb4;

CREATE TABLE IF NOT EXISTS charge (
    id            BIGINT        NOT NULL AUTO_INCREMENT COMMENT '主键',
    charge_no     VARCHAR(32)   NOT NULL COMMENT '收费单号',
    patient_id    BIGINT        NOT NULL COMMENT '患者ID',
    reg_id        BIGINT        NOT NULL COMMENT '挂号ID',
    pres_id       BIGINT        DEFAULT NULL COMMENT '处方ID',
    amount        DECIMAL(10, 2) NOT NULL DEFAULT 0.00 COMMENT '应收合计',
    reg_fee       DECIMAL(10, 2) NOT NULL DEFAULT 0.00 COMMENT '挂号费',
    pres_amount   DECIMAL(10, 2) NOT NULL DEFAULT 0.00 COMMENT '处方金额',
    pay_type      TINYINT       NOT NULL DEFAULT 1 COMMENT '1现金 2微信 3支付宝 4医保',
    pay_status    TINYINT       NOT NULL DEFAULT 2 COMMENT '1未支付 2已支付 3已退款',
    cashier_id    BIGINT        DEFAULT NULL COMMENT '收费员ID',
    pay_time      DATETIME      DEFAULT NULL COMMENT '收费时间',
    refund_time   DATETIME      DEFAULT NULL COMMENT '退费时间',
    refund_reason VARCHAR(255)  DEFAULT NULL COMMENT '退费原因',
    refund_by     BIGINT        DEFAULT NULL COMMENT '退费操作员',
    create_time   DATETIME      DEFAULT NULL,
    update_time   DATETIME      DEFAULT NULL,
    create_by     VARCHAR(64)   DEFAULT NULL,
    deleted       TINYINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_charge_no (charge_no),
    UNIQUE KEY uk_pres_id (pres_id),
    KEY idx_patient (patient_id),
    KEY idx_pay_time (pay_time),
    KEY idx_pay_status (pay_status)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '收费单表';

SET @sid3 = (SELECT id FROM schedule
             WHERE doctor_id = 1 AND work_date = CURDATE() AND time_slot = '14:00-15:00'
             LIMIT 1);

INSERT INTO registration (reg_no, patient_id, doctor_id, dept_id, schedule_id, reg_fee,
                          source, visit_status, active_flag, reg_time, deleted)
SELECT 'R-DEMO-M6-01', 1, s.doctor_id, s.dept_id, s.id, s.reg_fee, 1, 3, 1,
       DATE_SUB(NOW(), INTERVAL 20 MINUTE), 0
FROM schedule s
WHERE s.id = @sid3
  AND NOT EXISTS (SELECT 1 FROM registration r WHERE r.reg_no = 'R-DEMO-M6-01');

SET @regid3 = (SELECT id FROM registration WHERE reg_no = 'R-DEMO-M6-01' LIMIT 1);

INSERT INTO prescription (pres_no, reg_id, patient_id, doctor_id, diagnosis, advice,
                          total_amount, status, deleted)
SELECT 'P-DEMO-M6-01', r.id, r.patient_id, r.doctor_id, '高血压 2 级', '低盐饮食，监测血压，两周后复诊', 43.00, 1, 0
FROM registration r
WHERE r.id = @regid3
  AND NOT EXISTS (SELECT 1 FROM prescription p WHERE p.pres_no = 'P-DEMO-M6-01');

SET @presid3 = (SELECT id FROM prescription WHERE pres_no = 'P-DEMO-M6-01' LIMIT 1);

INSERT INTO prescription_item (pres_id, medicine_id, medicine_name, spec, quantity, unit_price,
                               dosage, frequency, days, subtotal, deleted)
SELECT @presid3, 1, '阿莫西林胶囊', '0.25g*24粒', 2, 12.50, '口服 2 粒', 'tid', 5, 25.00, 0
WHERE @presid3 IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM prescription_item i WHERE i.pres_id = @presid3 AND i.medicine_id = 1);

INSERT INTO prescription_item (pres_id, medicine_id, medicine_name, spec, quantity, unit_price,
                               dosage, frequency, days, subtotal, deleted)
SELECT @presid3, 2, '布洛芬缓释胶囊', '0.3g*20粒', 1, 18.00, '口服 1 粒', 'bid', 3, 18.00, 0
WHERE @presid3 IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM prescription_item i WHERE i.pres_id = @presid3 AND i.medicine_id = 2);

UPDATE schedule
SET remain_num = GREATEST(total_num - (SELECT COUNT(*)
                                       FROM registration
                                       WHERE schedule_id = @sid3
                                         AND visit_status < 5), 0),
    status      = 1
WHERE id = @sid3;
