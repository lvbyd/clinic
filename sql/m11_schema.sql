USE clinic;
SET NAMES utf8mb4;

DELIMITER $$
DROP PROCEDURE IF EXISTS add_col_if_missing $$
CREATE PROCEDURE add_col_if_missing(IN p_table_name VARCHAR(64), IN p_column_name VARCHAR(64), IN p_ddl TEXT)
BEGIN
    IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS
                   WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = p_table_name AND COLUMN_NAME = p_column_name) THEN
        SET @sql_text = p_ddl;
        PREPARE stmt FROM @sql_text;
        EXECUTE stmt;
        DEALLOCATE PREPARE stmt;
    END IF;
END $$
DROP PROCEDURE IF EXISTS add_idx_if_missing $$
CREATE PROCEDURE add_idx_if_missing(IN p_table_name VARCHAR(64), IN p_index_name VARCHAR(64), IN p_ddl TEXT)
BEGIN
    IF NOT EXISTS (SELECT 1 FROM information_schema.STATISTICS
                   WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = p_table_name AND INDEX_NAME = p_index_name) THEN
        SET @sql_text = p_ddl;
        PREPARE stmt FROM @sql_text;
        EXECUTE stmt;
        DEALLOCATE PREPARE stmt;
    END IF;
END $$
DELIMITER ;

CREATE TABLE IF NOT EXISTS sys_permission (
    id BIGINT NOT NULL AUTO_INCREMENT,
    perm_code VARCHAR(64) NOT NULL,
    perm_name VARCHAR(64) NOT NULL,
    perm_type TINYINT NOT NULL DEFAULT 3 COMMENT '1菜单 2按钮 3接口',
    parent_id BIGINT DEFAULT NULL,
    path VARCHAR(128) DEFAULT NULL,
    icon VARCHAR(64) DEFAULT NULL,
    sort_no INT NOT NULL DEFAULT 0,
    status TINYINT NOT NULL DEFAULT 1,
    create_time DATETIME DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    create_by VARCHAR(64) DEFAULT 'migration',
    deleted TINYINT NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_perm_code (perm_code),
    KEY idx_parent_id (parent_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='系统权限定义';

CREATE TABLE IF NOT EXISTS sys_role_permission (
    id BIGINT NOT NULL AUTO_INCREMENT,
    role_id BIGINT NOT NULL,
    permission_id BIGINT NOT NULL,
    create_time DATETIME DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    create_by VARCHAR(64) DEFAULT 'migration',
    deleted TINYINT NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_role_permission (role_id, permission_id),
    KEY idx_role_id (role_id),
    KEY idx_permission_id (permission_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='角色权限关联';

CREATE TABLE IF NOT EXISTS medical_record (
    id BIGINT NOT NULL AUTO_INCREMENT,
    reg_id BIGINT NOT NULL,
    patient_id BIGINT NOT NULL,
    doctor_id BIGINT NOT NULL,
    chief_complaint VARCHAR(500) DEFAULT NULL,
    present_illness TEXT,
    past_history TEXT,
    allergy_snapshot VARCHAR(255) DEFAULT NULL,
    physical_exam TEXT,
    temperature DECIMAL(4,1) DEFAULT NULL,
    systolic_bp INT DEFAULT NULL,
    diastolic_bp INT DEFAULT NULL,
    pulse INT DEFAULT NULL,
    respiratory_rate INT DEFAULT NULL,
    height DECIMAL(5,1) DEFAULT NULL,
    weight DECIMAL(5,1) DEFAULT NULL,
    diagnosis VARCHAR(500) DEFAULT NULL,
    diagnosis_code VARCHAR(64) DEFAULT NULL,
    advice VARCHAR(1000) DEFAULT NULL,
    status TINYINT NOT NULL DEFAULT 1 COMMENT '1草稿 2已完成',
    signed_time DATETIME DEFAULT NULL,
    create_time DATETIME DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    create_by VARCHAR(64) DEFAULT NULL,
    deleted TINYINT NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_record_reg (reg_id),
    KEY idx_record_patient (patient_id),
    KEY idx_record_doctor (doctor_id),
    KEY idx_record_status (status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='门诊病历';

CREATE TABLE IF NOT EXISTS exam_item (
    id BIGINT NOT NULL AUTO_INCREMENT,
    item_code VARCHAR(32) NOT NULL,
    item_name VARCHAR(100) NOT NULL,
    category TINYINT NOT NULL COMMENT '1检验 2影像 3心电 4超声',
    dept_id BIGINT DEFAULT NULL,
    price DECIMAL(10,2) NOT NULL DEFAULT 0.00,
    unit VARCHAR(16) DEFAULT NULL,
    reference_range VARCHAR(128) DEFAULT NULL,
    specimen VARCHAR(64) DEFAULT NULL,
    fasting_required TINYINT NOT NULL DEFAULT 0,
    report_hours INT NOT NULL DEFAULT 2,
    status TINYINT NOT NULL DEFAULT 1,
    sort_no INT NOT NULL DEFAULT 0,
    create_time DATETIME DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    create_by VARCHAR(64) DEFAULT 'migration',
    deleted TINYINT NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_exam_item_code (item_code),
    KEY idx_exam_item_category (category)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='检查项目目录';

CREATE TABLE IF NOT EXISTS exam_order (
    id BIGINT NOT NULL AUTO_INCREMENT,
    order_no VARCHAR(32) NOT NULL,
    reg_id BIGINT NOT NULL,
    record_id BIGINT DEFAULT NULL,
    patient_id BIGINT NOT NULL,
    doctor_id BIGINT NOT NULL,
    total_amount DECIMAL(10,2) NOT NULL DEFAULT 0.00,
    status TINYINT NOT NULL DEFAULT 1 COMMENT '1待缴费 2待检查 3检查中 4已出报告 5已取消 6已退费',
    ordered_time DATETIME DEFAULT CURRENT_TIMESTAMP,
    paid_time DATETIME DEFAULT NULL,
    reported_time DATETIME DEFAULT NULL,
    cancel_reason VARCHAR(255) DEFAULT NULL,
    create_time DATETIME DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    create_by VARCHAR(64) DEFAULT NULL,
    deleted TINYINT NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_exam_order_no (order_no),
    KEY idx_exam_patient (patient_id),
    KEY idx_exam_doctor (doctor_id),
    KEY idx_exam_status (status),
    KEY idx_exam_reg (reg_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='检查单';

CREATE TABLE IF NOT EXISTS exam_order_item (
    id BIGINT NOT NULL AUTO_INCREMENT,
    order_id BIGINT NOT NULL,
    item_id BIGINT NOT NULL,
    item_name VARCHAR(100) NOT NULL,
    price DECIMAL(10,2) NOT NULL DEFAULT 0.00,
    unit VARCHAR(16) DEFAULT NULL,
    reference_range VARCHAR(128) DEFAULT NULL,
    result_value VARCHAR(255) DEFAULT NULL,
    result_unit VARCHAR(32) DEFAULT NULL,
    abnormal_flag TINYINT NOT NULL DEFAULT 0 COMMENT '0正常 1偏高 2偏低 3异常',
    conclusion TEXT,
    examiner_id BIGINT DEFAULT NULL,
    examined_time DATETIME DEFAULT NULL,
    reported_time DATETIME DEFAULT NULL,
    status TINYINT NOT NULL DEFAULT 1 COMMENT '1待检查 2已检查 3已报告',
    create_time DATETIME DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    create_by VARCHAR(64) DEFAULT NULL,
    deleted TINYINT NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    KEY idx_exam_item_order (order_id),
    KEY idx_exam_item_item (item_id),
    KEY idx_exam_item_status (status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='检查明细与结果';

CREATE TABLE IF NOT EXISTS payment_transaction (
    id BIGINT NOT NULL AUTO_INCREMENT,
    txn_no VARCHAR(40) NOT NULL,
    charge_id BIGINT NOT NULL,
    patient_id BIGINT NOT NULL,
    amount DECIMAL(10,2) NOT NULL,
    channel TINYINT NOT NULL COMMENT '1现金 2微信 3支付宝 4医保',
    status TINYINT NOT NULL DEFAULT 1 COMMENT '1成功 2失败 3已退款 4退款中',
    third_party_no VARCHAR(128) DEFAULT NULL,
    idempotency_key VARCHAR(128) NOT NULL,
    operator_id BIGINT DEFAULT NULL,
    paid_time DATETIME DEFAULT NULL,
    refund_of_id BIGINT DEFAULT NULL,
    remark VARCHAR(255) DEFAULT NULL,
    create_time DATETIME DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    create_by VARCHAR(64) DEFAULT NULL,
    deleted TINYINT NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_txn_no (txn_no),
    UNIQUE KEY uk_idempotency_key (idempotency_key),
    KEY idx_payment_charge (charge_id),
    KEY idx_payment_patient (patient_id),
    KEY idx_payment_refund_of (refund_of_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='支付与退款流水';

CREATE TABLE IF NOT EXISTS dispense_detail (
    id BIGINT NOT NULL AUTO_INCREMENT,
    prescription_item_id BIGINT NOT NULL,
    medicine_batch_id BIGINT NOT NULL,
    batch_no VARCHAR(64) NOT NULL,
    expire_date DATE NOT NULL,
    quantity INT NOT NULL,
    returned_quantity INT NOT NULL DEFAULT 0,
    status TINYINT NOT NULL DEFAULT 1 COMMENT '1已发药 2部分退药 3已退药',
    dispensed_by BIGINT DEFAULT NULL,
    dispensed_time DATETIME DEFAULT NULL,
    returned_time DATETIME DEFAULT NULL,
    create_time DATETIME DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    create_by VARCHAR(64) DEFAULT NULL,
    deleted TINYINT NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    KEY idx_dispense_item (prescription_item_id),
    KEY idx_dispense_batch_id (medicine_batch_id),
    KEY idx_dispense_batch_no (batch_no)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='发药批次追溯明细';

CALL add_col_if_missing('prescription', 'record_id', 'ALTER TABLE prescription ADD COLUMN record_id BIGINT DEFAULT NULL');
CALL add_idx_if_missing('prescription', 'idx_pres_record', 'ALTER TABLE prescription ADD INDEX idx_pres_record (record_id)');
CALL add_col_if_missing('charge', 'exam_order_id', 'ALTER TABLE charge ADD COLUMN exam_order_id BIGINT DEFAULT NULL');
CALL add_idx_if_missing('charge', 'idx_charge_exam', 'ALTER TABLE charge ADD INDEX idx_charge_exam (exam_order_id)');
CALL add_col_if_missing('charge', 'exam_amount', 'ALTER TABLE charge ADD COLUMN exam_amount DECIMAL(10,2) NOT NULL DEFAULT 0.00');
CALL add_idx_if_missing('charge', 'uk_exam_order_id', 'ALTER TABLE charge ADD UNIQUE KEY uk_exam_order_id (exam_order_id)');

INSERT IGNORE INTO sys_role (role_code, role_name, remark)
VALUES ('admin', '管理员', '系统管理与运营只读'),
       ('doctor', '医生', '接诊与开方'),
       ('pharmacist', '药师', '发药与库存'),
       ('cashier', '挂号收费员', '现场挂号、签到、收费与退费'),
       ('examiner', '检验检查医生', '检查执行与报告'),
       ('registrar', '挂号员', '现场挂号、签到与退号处理');

INSERT IGNORE INTO sys_permission (perm_code, perm_name, perm_type, path, sort_no) VALUES
('menu:dashboard','工作台',1,'/dashboard',1),
('menu:registration','挂号台',1,'/registration',10),('menu:schedule','排班号源',1,'/schedule',20),
('menu:clinic','医生接诊',1,'/clinic/queue',30),('menu:exam','检查工作台',1,'/exam/workbench',35),
('menu:dispense','药房发药',1,'/pharmacy/dispense',40),('menu:stock','药品库存',1,'/pharmacy/stock',50),
('menu:charge','收费结算',1,'/charge',60),('menu:report','统计报表',1,'/report',70),
('menu:audit','操作审计',1,'/audit',80),('menu:hospital','医院信息管理',1,'/hospital',90),
('menu:department','科室管理',1,'/basic/department',100),('menu:employee','职工管理',1,'/basic/employee',101),
('menu:medicine','药品目录',1,'/basic/medicine',102),('menu:patient','患者档案',1,'/basic/patient',103),
('menu:system','系统管理',1,'/system',110),
('menu:patient-home','患者首页',1,'/patient/home',201),('menu:patient-booking','在线挂号',1,'/patient/booking',202),
('menu:patient-appointments','我的挂号',1,'/patient/appointments',203),('menu:patient-prescriptions','缴费取药',1,'/patient/prescriptions',204),
('menu:patient-slips','医生处方单',1,'/patient/slips',205),('menu:patient-exams','检查报告',1,'/patient/exams',206),
('menu:patient-records','我的病历',1,'/patient/records',207),('menu:patient-hospital','医院信息',1,'/patient/hospital',208),
('menu:patient-profile','个人中心',1,'/patient/profile',209);

INSERT IGNORE INTO sys_permission (perm_code, perm_name, perm_type) VALUES
('basic:view','查看基础档案',3),('basic:add','新增基础档案',2),('basic:edit','编辑基础档案',2),('basic:delete','删除基础档案',2),
('schedule:view','查看排班',3),('schedule:add','新增排班',2),('schedule:edit','编辑排班',2),('schedule:delete','删除排班',2),
('reg:view','查看挂号',3),('reg:add','新增挂号',2),('reg:cancel','退号',2),
('clinic:view','查看接诊',3),('clinic:prescribe','接诊开方',2),
('pharmacy:view','查看发药',3),('pharmacy:dispense','发药',2),('stock:view','查看库存',3),('stock:edit','编辑库存',2),('dispense:trace','批次追溯',3),
('charge:view','查看收费',3),('charge:add','收费',2),('charge:refund','退费',2),('payment:view','查看支付流水',3),
('report:view','查看报表',3),('system:view','查看系统管理',3),('system:edit','编辑系统管理',2),('audit:view','查看审计',3),
('hospital:view','查看医院信息',3),('hospital:edit','编辑医院信息',2),('patient:self','患者自助',3),
('exam:view','查看检查',3),('exam:order','开检查单',2),('exam:execute','执行检查',2),('exam:report','出具检查报告',2),
('record:view','查看病历',3),('record:edit','编辑病历',2);
INSERT IGNORE INTO sys_permission (perm_code, perm_name, perm_type)
VALUES ('patient:manage','修改患者档案',2);

INSERT IGNORE INTO sys_role_permission (role_id, permission_id, create_by)
SELECT r.id, p.id, 'migration' FROM sys_role r JOIN sys_permission p
WHERE r.role_code = 'admin'
  AND p.perm_code IN (
      'menu:dashboard','menu:registration','menu:schedule','menu:report','menu:audit',
      'menu:hospital','menu:department','menu:employee','menu:medicine','menu:patient','menu:system',
      'basic:view','basic:add','basic:edit','basic:delete',
      'schedule:view','schedule:add','schedule:edit','schedule:delete',
      'reg:view','report:view','audit:view','hospital:view','hospital:edit',
      'system:view','system:edit','record:view');

INSERT IGNORE INTO sys_role_permission (role_id, permission_id, create_by)
SELECT r.id, p.id, 'migration' FROM sys_role r JOIN sys_permission p
WHERE (r.role_code='doctor' AND (p.perm_code IN ('menu:dashboard','menu:clinic','clinic:view','clinic:prescribe','reg:view','schedule:view','record:view','record:edit','exam:view','exam:order','exam:report')))
   OR (r.role_code='pharmacist' AND p.perm_code IN ('menu:dashboard','menu:dispense','menu:stock','pharmacy:view','pharmacy:dispense','stock:view','stock:edit','dispense:trace'))
   OR (r.role_code='cashier' AND p.perm_code IN ('menu:dashboard','menu:charge','charge:view','charge:add','charge:refund','payment:view'))
   OR (r.role_code='registrar' AND p.perm_code IN ('menu:dashboard','menu:registration','reg:view','reg:add','reg:cancel','schedule:view'))
   OR (r.role_code='examiner' AND p.perm_code IN ('menu:dashboard','menu:exam','exam:view','exam:execute','exam:report','record:view'))
   OR (r.role_code='patient' AND p.perm_code IN ('menu:patient-home','menu:patient-booking','menu:patient-appointments','menu:patient-prescriptions','menu:patient-slips','menu:patient-exams','menu:patient-records','menu:patient-hospital','menu:patient-profile','patient:self'));

DELETE rp FROM sys_role_permission rp
JOIN sys_role r ON r.id=rp.role_id
JOIN sys_permission p ON p.id=rp.permission_id
WHERE r.role_code='doctor' AND p.perm_code='menu:exam';

INSERT IGNORE INTO sys_user (username,password,real_name,phone,role_id,status,create_by,deleted)
SELECT 'registrar','$2a$10$4l6AP/icorq1hAJepnecleA7EKafKDA9tGzGdhiQ427xjAogAmyYC',
       '挂号员','13800000007',r.id,1,'migration',0
FROM sys_role r WHERE r.role_code='registrar';

INSERT IGNORE INTO exam_item (item_code,item_name,category,dept_id,price,unit,reference_range,specimen,fasting_required,report_hours,sort_no)
SELECT x.code,x.name,x.cat,d.id,x.price,x.unit,x.ref_range,x.specimen,x.fasting,x.hours,x.sort
FROM (
 SELECT 'LAB-CBC' code,'血常规' name,1 cat,'YF' dept,25.00 price,'次' unit,'白细胞 3.5-9.5×10^9/L' ref_range,'静脉血' specimen,0 fasting,2 hours,1 sort UNION ALL
 SELECT 'LAB-URINE','尿常规',1,'YF',18.00,'次','阴性/未见异常','中段尿',0,2,2 UNION ALL
 SELECT 'LAB-CRP','C反应蛋白',1,'YF',35.00,'次','0-10 mg/L','静脉血',0,2,3 UNION ALL
 SELECT 'LAB-GLU','空腹血糖',1,'YF',12.00,'次','3.9-6.1 mmol/L','静脉血',1,1,4 UNION ALL
 SELECT 'LAB-LIVER','肝功能',1,'YF',68.00,'次','ALT 7-40 U/L','静脉血',1,4,5 UNION ALL
 SELECT 'ECG-12','心电图',3,'YF',30.00,'次',NULL,'无',0,1,6 UNION ALL
 SELECT 'IMG-CXR','胸部X线',2,'YF',80.00,'次',NULL,'无',0,2,7 UNION ALL
 SELECT 'US-ABD','腹部B超',4,'YF',110.00,'次',NULL,'无',1,2,8
) x LEFT JOIN department d ON d.dept_code=x.dept;

INSERT INTO employee (emp_no,name,gender,title,emp_type,dept_id,specialty,phone,status,deleted)
SELECT 'E001','陈检验',1,'主管检验师',4,(SELECT id FROM department WHERE dept_code='YF'),'临床检验与心电检查','13800000006',1,0
WHERE NOT EXISTS (SELECT 1 FROM employee WHERE emp_no='E001');
INSERT INTO sys_user (username,password,real_name,phone,role_id,status,create_by,deleted)
SELECT 'examiner','$2a$10$4l6AP/icorq1hAJepnecleA7EKafKDA9tGzGdhiQ427xjAogAmyYC','陈检验','13800000006',r.id,1,'migration',0
FROM sys_role r WHERE r.role_code='examiner' AND NOT EXISTS (SELECT 1 FROM sys_user WHERE username='examiner');
UPDATE employee SET user_id=(SELECT id FROM sys_user WHERE username='examiner' LIMIT 1) WHERE emp_no='E001';

-- M11 relative-date demo registrations: one registration per patient per day.
INSERT IGNORE INTO schedule (doctor_id, dept_id, work_date, time_slot, total_num, remain_num, reg_fee, version, status, deleted)
SELECT e.id, e.dept_id, DATE_ADD(CURDATE(), INTERVAL d.offset_day DAY), t.slot, 12,
       GREATEST(12 - (SELECT COUNT(*) FROM registration r JOIN schedule s2 ON s2.id=r.schedule_id
                      WHERE s2.doctor_id=e.id AND s2.work_date=DATE_ADD(CURDATE(), INTERVAL d.offset_day DAY)
                        AND s2.time_slot=t.slot AND r.deleted=0 AND r.visit_status NOT IN (5,6)), 0),
       10.00, 0, 1, 0
FROM employee e
JOIN (SELECT 0 offset_day UNION ALL SELECT 1 UNION ALL SELECT 2) d
JOIN (SELECT '08:00-09:00' slot UNION ALL SELECT '09:00-10:00' UNION ALL SELECT '14:00-15:00') t
WHERE e.emp_no='D001';

SET @s0a=(SELECT id FROM schedule WHERE doctor_id=(SELECT id FROM employee WHERE emp_no='D001')
          AND work_date=CURDATE() AND time_slot='08:00-09:00' LIMIT 1);
SET @s0b=(SELECT id FROM schedule WHERE doctor_id=(SELECT id FROM employee WHERE emp_no='D001')
          AND work_date=CURDATE() AND time_slot='09:00-10:00' LIMIT 1);
SET @s1a=(SELECT id FROM schedule WHERE doctor_id=(SELECT id FROM employee WHERE emp_no='D001')
          AND work_date=DATE_ADD(CURDATE(), INTERVAL 1 DAY) AND time_slot='08:00-09:00' LIMIT 1);
SET @s1b=(SELECT id FROM schedule WHERE doctor_id=(SELECT id FROM employee WHERE emp_no='D001')
          AND work_date=DATE_ADD(CURDATE(), INTERVAL 1 DAY) AND time_slot='09:00-10:00' LIMIT 1);
SET @s1c=(SELECT id FROM schedule WHERE doctor_id=(SELECT id FROM employee WHERE emp_no='D001')
          AND work_date=DATE_ADD(CURDATE(), INTERVAL 1 DAY) AND time_slot='14:00-15:00' LIMIT 1);

INSERT IGNORE INTO registration (reg_no,patient_id,doctor_id,dept_id,schedule_id,reg_fee,source,visit_status,active_flag,reg_time,deleted)
SELECT x.reg_no,p.id,d.doctor_id,d.dept_id,x.schedule_id,x.fee,x.source,x.status,x.active,DATE_SUB(NOW(),INTERVAL x.minutes MINUTE),0
FROM (
 SELECT 'R-DEMO-M11-TODAY-PENDING' reg_no,1 patient_id,0 fee,1 source,1 status,1 active,@s0a schedule_id,15 minutes UNION ALL
 SELECT 'R-DEMO-M11-TODAY-DONE',2,10.00,2,4,1,@s0b,60 UNION ALL
 SELECT 'R-DEMO-M11-TOM-PENDING',1,10.00,2,1,1,@s1a,10 UNION ALL
 SELECT 'R-DEMO-M11-TOM-DONE',2,10.00,1,4,1,@s1b,90 UNION ALL
 SELECT 'R-DEMO-M11-TOM-CANCEL',3,10.00,1,5,NULL,@s1c,30
) x JOIN patient p ON p.id=x.patient_id
JOIN schedule d ON d.id=x.schedule_id
WHERE NOT EXISTS (SELECT 1 FROM registration r WHERE r.reg_no=x.reg_no);

SET @done0=(SELECT id FROM registration WHERE reg_no='R-DEMO-M11-TODAY-DONE' LIMIT 1);
SET @pend1=(SELECT id FROM registration WHERE reg_no='R-DEMO-M11-TOM-PENDING' LIMIT 1);
INSERT IGNORE INTO charge (charge_no,patient_id,reg_id,amount,reg_fee,pres_amount,pay_type,pay_status,cashier_id,pay_time,deleted)
SELECT 'C-DEMO-M11-TODAY-DONE',r.patient_id,r.id,10.00,10.00,0.00,2,2,NULL,NOW(),0
FROM registration r WHERE r.id=@done0;
INSERT IGNORE INTO charge (charge_no,patient_id,reg_id,amount,reg_fee,pres_amount,pay_type,pay_status,cashier_id,pay_time,deleted)
SELECT 'C-DEMO-M11-TOM-PENDING',r.patient_id,r.id,10.00,10.00,0.00,2,2,NULL,NOW(),0
FROM registration r WHERE r.id=@pend1;

UPDATE prescription p JOIN medical_record m ON m.reg_id=p.reg_id SET p.record_id=m.id WHERE p.record_id IS NULL;
INSERT IGNORE INTO medical_record (reg_id,patient_id,doctor_id,diagnosis,advice,status,signed_time,create_time,create_by)
SELECT p.reg_id,p.patient_id,p.doctor_id,p.diagnosis,p.advice,2,p.create_time,p.create_time,'history-backfill' FROM prescription p;
UPDATE prescription p JOIN medical_record m ON m.reg_id=p.reg_id SET p.record_id=m.id WHERE p.record_id IS NULL;

INSERT IGNORE INTO payment_transaction (txn_no,charge_id,patient_id,amount,channel,status,idempotency_key,operator_id,paid_time,remark,create_by)
SELECT CONCAT('HIST-PAY-',c.id),c.id,c.patient_id,c.amount,c.pay_type,2,CONCAT('hist-pay-',c.id),c.cashier_id,c.pay_time,'历史回填','migration'
FROM charge c WHERE c.pay_status IN (2,3);
INSERT IGNORE INTO payment_transaction (txn_no,charge_id,patient_id,amount,channel,status,idempotency_key,operator_id,paid_time,refund_of_id,remark,create_by)
SELECT CONCAT('HIST-REFUND-',c.id),c.id,c.patient_id,c.amount,c.pay_type,3,CONCAT('hist-refund-',c.id),c.refund_by,c.refund_time,p.id,'历史回填','migration'
FROM charge c JOIN payment_transaction p ON p.charge_id=c.id AND p.remark='历史回填' AND p.refund_of_id IS NULL WHERE c.pay_status=3;

DROP PROCEDURE IF EXISTS add_col_if_missing;
DROP PROCEDURE IF EXISTS add_idx_if_missing;
