USE clinic;
SET NAMES utf8mb4;

DELIMITER $$
DROP PROCEDURE IF EXISTS m13_add_column $$
CREATE PROCEDURE m13_add_column(IN p_table VARCHAR(64), IN p_column VARCHAR(64), IN p_ddl TEXT)
BEGIN
    IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS
                   WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = p_table AND COLUMN_NAME = p_column) THEN
        SET @m13_sql = p_ddl;
        PREPARE m13_stmt FROM @m13_sql;
        EXECUTE m13_stmt;
        DEALLOCATE PREPARE m13_stmt;
    END IF;
END $$
DROP PROCEDURE IF EXISTS m13_add_index $$
CREATE PROCEDURE m13_add_index(IN p_table VARCHAR(64), IN p_index VARCHAR(64), IN p_ddl TEXT)
BEGIN
    IF NOT EXISTS (SELECT 1 FROM information_schema.STATISTICS
                   WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = p_table AND INDEX_NAME = p_index) THEN
        SET @m13_sql = p_ddl;
        PREPARE m13_stmt FROM @m13_sql;
        EXECUTE m13_stmt;
        DEALLOCATE PREPARE m13_stmt;
    END IF;
END $$
DELIMITER ;

-- 就诊人、电子卡与候诊
CREATE TABLE IF NOT EXISTS patient_family (
    id BIGINT NOT NULL AUTO_INCREMENT,
    account_user_id BIGINT NOT NULL,
    patient_id BIGINT NOT NULL,
    relation VARCHAR(16) NOT NULL DEFAULT '其他',
    is_default TINYINT NOT NULL DEFAULT 0,
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    deleted TINYINT NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_family_account_patient (account_user_id, patient_id),
    KEY idx_family_patient (patient_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='账号与就诊人关系';

CALL m13_add_column('patient', 'card_no', 'ALTER TABLE patient ADD COLUMN card_no VARCHAR(16) DEFAULT NULL');
CALL m13_add_index('patient', 'uk_patient_card_no', 'ALTER TABLE patient ADD UNIQUE INDEX uk_patient_card_no (card_no)');
CALL m13_add_column('registration', 'checkin_time', 'ALTER TABLE registration ADD COLUMN checkin_time DATETIME DEFAULT NULL');
CALL m13_add_column('registration', 'queue_no', 'ALTER TABLE registration ADD COLUMN queue_no INT DEFAULT NULL');
CALL m13_add_column('registration', 'call_status', 'ALTER TABLE registration ADD COLUMN call_status TINYINT NOT NULL DEFAULT 0');
CALL m13_add_column('registration', 'call_time', 'ALTER TABLE registration ADD COLUMN call_time DATETIME DEFAULT NULL');

-- 消息、医生收藏
CREATE TABLE IF NOT EXISTS notification (
    id BIGINT NOT NULL AUTO_INCREMENT,
    user_id BIGINT NOT NULL,
    patient_id BIGINT DEFAULT NULL,
    type VARCHAR(32) NOT NULL,
    title VARCHAR(128) NOT NULL,
    content VARCHAR(1000) DEFAULT NULL,
    link_path VARCHAR(255) DEFAULT NULL,
    business_id BIGINT DEFAULT NULL,
    is_read TINYINT NOT NULL DEFAULT 0,
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted TINYINT NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_notification_event (user_id, type, business_id),
    KEY idx_notification_inbox (user_id, is_read, create_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='患者站内消息';

CREATE TABLE IF NOT EXISTS doctor_favorite (
    id BIGINT NOT NULL AUTO_INCREMENT,
    user_id BIGINT NOT NULL,
    doctor_id BIGINT NOT NULL,
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted TINYINT NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_doctor_favorite (user_id, doctor_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='患者收藏医生';

-- 检查预约、结果解读与趋势
CALL m13_add_column('exam_item', 'need_appoint', 'ALTER TABLE exam_item ADD COLUMN need_appoint TINYINT NOT NULL DEFAULT 0');
CALL m13_add_column('exam_item', 'interpret_high', 'ALTER TABLE exam_item ADD COLUMN interpret_high VARCHAR(1000) DEFAULT NULL');
CALL m13_add_column('exam_item', 'interpret_low', 'ALTER TABLE exam_item ADD COLUMN interpret_low VARCHAR(1000) DEFAULT NULL');
CALL m13_add_column('exam_item', 'self_service', 'ALTER TABLE exam_item ADD COLUMN self_service TINYINT NOT NULL DEFAULT 0');
CALL m13_add_column('exam_order', 'appoint_date', 'ALTER TABLE exam_order ADD COLUMN appoint_date DATE DEFAULT NULL');
CALL m13_add_column('exam_order', 'appoint_slot', 'ALTER TABLE exam_order ADD COLUMN appoint_slot VARCHAR(32) DEFAULT NULL');
CALL m13_add_column('exam_order', 'reschedule_count', 'ALTER TABLE exam_order ADD COLUMN reschedule_count INT NOT NULL DEFAULT 0');
CALL m13_add_column('exam_order', 'source', 'ALTER TABLE exam_order ADD COLUMN source VARCHAR(32) NOT NULL DEFAULT ''医生开单''');
CALL m13_add_column('exam_order', 'appoint_reminded', 'ALTER TABLE exam_order ADD COLUMN appoint_reminded TINYINT NOT NULL DEFAULT 0');

CREATE TABLE IF NOT EXISTS exam_slot_config (
    id BIGINT NOT NULL AUTO_INCREMENT,
    item_category TINYINT NOT NULL,
    slot_time VARCHAR(16) NOT NULL,
    capacity INT NOT NULL DEFAULT 6,
    enabled TINYINT NOT NULL DEFAULT 1,
    PRIMARY KEY (id),
    UNIQUE KEY uk_exam_slot (item_category, slot_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='检查预约时段容量';

-- 电子发票与评价
CALL m13_add_column('charge', 'invoice_no', 'ALTER TABLE charge ADD COLUMN invoice_no VARCHAR(32) DEFAULT NULL');
CALL m13_add_column('charge', 'invoice_time', 'ALTER TABLE charge ADD COLUMN invoice_time DATETIME DEFAULT NULL');
CALL m13_add_index('charge', 'uk_charge_invoice_no', 'ALTER TABLE charge ADD UNIQUE INDEX uk_charge_invoice_no (invoice_no)');

CREATE TABLE IF NOT EXISTS visit_evaluation (
    id BIGINT NOT NULL AUTO_INCREMENT,
    registration_id BIGINT NOT NULL,
    prescription_id BIGINT DEFAULT NULL,
    patient_id BIGINT NOT NULL,
    doctor_id BIGINT NOT NULL,
    score TINYINT NOT NULL,
    tags VARCHAR(255) DEFAULT NULL,
    content VARCHAR(1000) DEFAULT NULL,
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted TINYINT NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_evaluation_registration (registration_id),
    KEY idx_evaluation_doctor (doctor_id, create_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='就诊评价';

-- 症状自查
CREATE TABLE IF NOT EXISTS symptom_rule (
    id BIGINT NOT NULL AUTO_INCREMENT,
    body_part VARCHAR(32) NOT NULL,
    symptom VARCHAR(64) NOT NULL,
    dept_id BIGINT DEFAULT NULL,
    advice VARCHAR(500) DEFAULT NULL,
    urgency VARCHAR(8) NOT NULL DEFAULT '普通',
    sort_no INT NOT NULL DEFAULT 0,
    status TINYINT NOT NULL DEFAULT 1,
    PRIMARY KEY (id),
    UNIQUE KEY uk_symptom_rule (body_part, symptom)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='症状自查规则';

-- 在线复诊
CREATE TABLE IF NOT EXISTS online_consultation (
    id BIGINT NOT NULL AUTO_INCREMENT,
    patient_id BIGINT NOT NULL,
    doctor_id BIGINT NOT NULL,
    registration_id BIGINT NOT NULL,
    status VARCHAR(16) NOT NULL DEFAULT '待回复',
    last_message_time DATETIME DEFAULT NULL,
    closed_time DATETIME DEFAULT NULL,
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    deleted TINYINT NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    KEY idx_consult_patient (patient_id, create_time),
    KEY idx_consult_doctor (doctor_id, status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='在线复诊';
CALL m13_add_column('online_consultation', 'prescription_id',
                    'ALTER TABLE online_consultation ADD COLUMN prescription_id BIGINT DEFAULT NULL');

CREATE TABLE IF NOT EXISTS consultation_message (
    id BIGINT NOT NULL AUTO_INCREMENT,
    consultation_id BIGINT NOT NULL,
    sender_type VARCHAR(8) NOT NULL,
    content VARCHAR(2000) NOT NULL,
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted TINYINT NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    KEY idx_consult_message (consultation_id, create_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='在线复诊消息';

-- 健康档案与用药提醒
CREATE TABLE IF NOT EXISTS health_record (
    id BIGINT NOT NULL AUTO_INCREMENT,
    patient_id BIGINT NOT NULL,
    type VARCHAR(16) NOT NULL,
    value1 DECIMAL(10,2) NOT NULL,
    value2 DECIMAL(10,2) DEFAULT NULL,
    measured_at DATETIME NOT NULL,
    note VARCHAR(255) DEFAULT NULL,
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted TINYINT NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    KEY idx_health_patient_type (patient_id, type, measured_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='慢病自测记录';

CREATE TABLE IF NOT EXISTS medication_reminder (
    id BIGINT NOT NULL AUTO_INCREMENT,
    patient_id BIGINT NOT NULL,
    prescription_id BIGINT NOT NULL,
    remind_time TIME NOT NULL,
    enabled TINYINT NOT NULL DEFAULT 1,
    last_sent_date DATE DEFAULT NULL,
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_med_reminder (patient_id, prescription_id),
    KEY idx_med_reminder_scan (enabled, remind_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='用药提醒';

-- 基础数据补全；全部使用 INSERT IGNORE，可重复执行
UPDATE patient SET card_no = CONCAT('CL', LPAD(id, 8, '0')) WHERE card_no IS NULL OR card_no = '';

UPDATE exam_item SET need_appoint = 1, self_service = 0 WHERE category IN (2, 3, 4);
UPDATE exam_item SET need_appoint = 0, self_service = 1
WHERE item_code IN ('LAB-CBC','LAB-URINE','LAB-GLU','LAB-LIPID','LAB-LIVER','LAB-RENAL','LAB-UA','LAB-HBA1C');

UPDATE exam_item SET interpret_high = '结果高于参考范围，可能与饮食、炎症、代谢或近期用药有关。建议规律作息、按医嘱调整饮食，并结合症状复查。仅供参考，请结合临床由医生判断。',
                     interpret_low = '结果低于参考范围，可能与营养、贫血或检验前准备有关。建议均衡饮食、避免自行进补。仅供参考，请结合临床由医生判断。'
WHERE item_code IN ('LAB-CBC','LAB-GLU','LAB-HBA1C','LAB-LIVER','LAB-RENAL','LAB-LIPID','LAB-UA');
UPDATE exam_item SET interpret_high = '结果高于参考范围，可能受进食、应激、激素使用或糖代谢异常影响。建议减少含糖食物、记录饮食并复查。仅供参考，请结合临床由医生判断。'
WHERE item_code IN ('LAB-GLU','LAB-HBA1C','LAB-LIPID','LAB-URINE');

INSERT IGNORE INTO exam_slot_config (item_category, slot_time, capacity) VALUES
(4,'08:00',6),(4,'08:30',6),(4,'09:00',6),(4,'09:30',6),(4,'10:00',6),(4,'10:30',6),(4,'11:00',6),
(4,'14:00',6),(4,'14:30',6),(4,'15:00',6),(4,'15:30',6),(4,'16:00',6),
(2,'08:00',6),(2,'08:30',6),(2,'09:00',6),(2,'09:30',6),(2,'10:00',6),(2,'10:30',6),(2,'11:00',6),
(2,'14:00',6),(2,'14:30',6),(2,'15:00',6),(2,'15:30',6),(2,'16:00',6),
(3,'08:00',6),(3,'08:30',6),(3,'09:00',6),(3,'09:30',6),(3,'10:00',6),(3,'10:30',6),(3,'11:00',6),
(3,'14:00',6),(3,'14:30',6),(3,'15:00',6),(3,'15:30',6),(3,'16:00',6);

INSERT IGNORE INTO symptom_rule (body_part, symptom, dept_id, advice, urgency, sort_no)
SELECT v.body_part, v.symptom,
       (SELECT d.id FROM department d WHERE d.dept_code = v.dept_code LIMIT 1),
       v.advice, v.urgency, v.sort_no
FROM (
 SELECT '头部' body_part,'头痛' symptom,'NK' dept_code,'注意休息并监测血压；突发剧烈头痛、肢体无力或说话不清请立即就医' advice,'尽快' urgency,1 sort_no
 UNION ALL SELECT '头部','头晕','NK','先坐下休息，避免驾车；伴晕厥、胸痛或单侧无力请立即就医','尽快',2
 UNION ALL SELECT '头部','失眠','NK','保持固定作息，睡前减少屏幕使用和咖啡因','普通',3
 UNION ALL SELECT '头部','意识不清','NK','请立即拨打 120，不要喂水或独自搬动患者','急症',4
 UNION ALL SELECT '全身','发热','NK','补充水分并监测体温；持续高热、精神差或幼童请尽快就医','尽快',5
 UNION ALL SELECT '全身','胸痛','NK','胸痛可能与心脏急症有关，请立即拨打 120 并停止活动','急症',6
 UNION ALL SELECT '全身','呼吸困难','NK','请立即拨打 120，保持坐位并解开过紧衣物','急症',7
 UNION ALL SELECT '全身','乏力','NK','保证饮水与睡眠；若伴胸闷、气促或黑便请尽快就医','普通',8
 UNION ALL SELECT '呼吸道','咳嗽','NK','多饮水、注意通风；咳嗽超过三周或伴咯血应尽快就医','普通',9
 UNION ALL SELECT '呼吸道','咽痛','NK','清淡饮食并观察体温；吞咽困难或张口受限需尽快就医','普通',10
 UNION ALL SELECT '呼吸道','鼻塞','NK','可使用生理盐水清洁鼻腔并保持室内湿度','普通',11
 UNION ALL SELECT '呼吸道','咳血','NK','保持安静并尽快就医；大量咯血或呼吸困难请拨打 120','急症',12
 UNION ALL SELECT '腹部','腹痛','WK','记录疼痛位置和是否伴呕吐；持续加重、拒按或黑便请尽快就医','尽快',13
 UNION ALL SELECT '腹部','腹泻','NK','少量多次补充水和电解质；血便、高热或明显脱水请尽快就医','普通',14
 UNION ALL SELECT '腹部','恶心呕吐','NK','暂停进食数小时后少量饮水；反复呕吐或呕血需尽快就医','尽快',15
 UNION ALL SELECT '腹部','便秘','NK','增加饮水和膳食纤维，适度活动；伴剧痛或停止排气排便需就医','普通',16
 UNION ALL SELECT '腰背部','腰痛','WK','避免久坐和搬重物；伴下肢麻木、大小便异常或外伤请尽快就医','普通',17
 UNION ALL SELECT '腰背部','背部麻木','WK','休息后观察；突发单侧麻木或无力请尽快就医','尽快',18
 UNION ALL SELECT '皮肤','皮疹','WK','避免抓挠，记录新接触食物或药物；伴气促、面唇肿胀请立即就医','普通',19
 UNION ALL SELECT '皮肤','瘙痒','WK','保持皮肤清洁湿润，避免热水烫洗；广泛风团伴呼吸困难请拨 120','普通',20
 UNION ALL SELECT '皮肤','红肿','WK','清洁局部并观察范围；红肿迅速扩大、伴发热应尽快就医','普通',21
 UNION ALL SELECT '眼耳','眼红','YK','停戴隐形眼镜，避免揉眼；视力下降或畏光明显请尽快就医','普通',22
 UNION ALL SELECT '眼耳','视物模糊','YK','停止驾车并休息；突发视力下降或视野缺损请立即就医','急症',23
 UNION ALL SELECT '眼耳','耳鸣','YK','减少噪声暴露和耳机使用；突发听力下降需尽快就医','普通',24
 UNION ALL SELECT '口腔','牙痛','KQK','保持口腔清洁，避免患侧咀嚼；伴面颊肿胀或张口受限请尽快就医','普通',25
 UNION ALL SELECT '口腔','牙龈出血','KQK','使用软毛牙刷并观察全身出血情况；出血不止需尽快就医','普通',26
 UNION ALL SELECT '骨骼关节','关节痛','KF','减少患处负重并可短期冷敷；红肿发热或不能活动请尽快就医','普通',27
 UNION ALL SELECT '骨骼关节','关节肿','KF','抬高患处并避免按摩；突然红肿热痛需尽快就医','尽快',28
 UNION ALL SELECT '骨骼关节','肌肉酸痛','KF','充分休息和补水，逐步恢复活动；伴尿色明显变深请就医','普通',29
 UNION ALL SELECT '泌尿生殖','尿频尿痛','NK','适量饮水，避免憋尿；发热、腰痛或血尿请尽快就医','普通',30
 UNION ALL SELECT '泌尿生殖','血尿','NK','避免剧烈活动并尽快就医；伴血块、尿量减少或头晕请急诊','尽快',31
 UNION ALL SELECT '其他','其他不适','QK','若症状持续或影响生活，建议挂号由医生评估','普通',32
) v;

INSERT IGNORE INTO doctor_favorite (user_id, doctor_id)
SELECT u.id, e.id FROM sys_user u
JOIN employee e ON e.emp_no = 'D001'
WHERE u.username = '13900000001';

-- 演示患者账号绑定父亲、母亲（档案独立，解绑不会删除历史）
INSERT IGNORE INTO patient (name, gender, birthday, id_card, phone, address, allergy_history, deleted)
VALUES ('陈建华', 1, '1958-06-18', '330102195806180031', '13900000011', '杭州市上城区解放路 12 号', NULL, 0),
       ('周秀梅', 2, '1960-09-08', '330102196009080042', '13900000012', '杭州市上城区解放路 12 号', NULL, 0);
INSERT IGNORE INTO sys_user(username,password,real_name,phone,role_id,status,create_by,deleted)
SELECT p.phone,'$2a$10$4l6AP/icorq1hAJepnecleA7EKafKDA9tGzGdhiQ427xjAogAmyYC',
       p.name,p.phone,r.id,1,'m13',0
FROM patient p JOIN sys_role r ON r.role_code='patient'
WHERE p.phone='13900000001' AND NOT EXISTS (
    SELECT 1 FROM sys_user u WHERE u.username=p.phone
);
UPDATE patient p JOIN sys_user u ON u.username=p.phone
SET p.user_id=u.id
WHERE p.phone='13900000001' AND p.user_id IS NULL;
SET @patient_account = (SELECT id FROM sys_user WHERE username='13900000001' LIMIT 1);
SET @own_patient = (SELECT id FROM patient WHERE user_id=@patient_account ORDER BY id LIMIT 1);
SET @father_patient = (SELECT id FROM patient WHERE id_card='330102195806180031' LIMIT 1);
SET @mother_patient = (SELECT id FROM patient WHERE id_card='330102196009080042' LIMIT 1);
SET @online_doctor = (SELECT id FROM employee WHERE emp_no='D001' LIMIT 1);
INSERT IGNORE INTO schedule(doctor_id,dept_id,work_date,time_slot,total_num,remain_num,reg_fee,version,status,create_time,deleted)
SELECT @online_doctor,dept_id,DATE_SUB(CURDATE(),INTERVAL 10 DAY),'复诊资格',1,0,0,0,3,NOW(),0
FROM employee WHERE id=@online_doctor AND @own_patient IS NOT NULL;
SET @online_schedule = (SELECT id FROM schedule WHERE doctor_id=@online_doctor
                        AND work_date=DATE_SUB(CURDATE(),INTERVAL 10 DAY) AND time_slot='复诊资格' LIMIT 1);
INSERT IGNORE INTO registration(reg_no,patient_id,doctor_id,dept_id,schedule_id,reg_fee,source,visit_status,active_flag,reg_time,create_time,deleted)
SELECT CONCAT('DEMO-ONLINE-',@own_patient),@own_patient,@online_doctor,dept_id,@online_schedule,0,2,4,1,
       DATE_SUB(NOW(),INTERVAL 10 DAY),DATE_SUB(NOW(),INTERVAL 10 DAY),0
FROM employee WHERE id=@online_doctor AND @own_patient IS NOT NULL AND @online_schedule IS NOT NULL;
SET @online_reg = (SELECT id FROM registration WHERE reg_no=CONCAT('DEMO-ONLINE-',@own_patient) LIMIT 1);
INSERT IGNORE INTO medical_record(reg_id,patient_id,doctor_id,diagnosis,advice,status,signed_time,create_time,deleted)
SELECT @online_reg,@own_patient,@online_doctor,'高血压病随访','低盐饮食、规律监测血压，按医嘱复诊',2,
       DATE_SUB(NOW(),INTERVAL 10 DAY),DATE_SUB(NOW(),INTERVAL 10 DAY),0
WHERE @online_reg IS NOT NULL;
INSERT IGNORE INTO patient_family (account_user_id, patient_id, relation, is_default)
SELECT @patient_account, @own_patient, '本人', 1 WHERE @patient_account IS NOT NULL AND @own_patient IS NOT NULL;
INSERT IGNORE INTO patient_family (account_user_id, patient_id, relation, is_default)
SELECT @patient_account, @father_patient, '父亲', 0 WHERE @patient_account IS NOT NULL AND @father_patient IS NOT NULL;
INSERT IGNORE INTO patient_family (account_user_id, patient_id, relation, is_default)
SELECT @patient_account, @mother_patient, '母亲', 0 WHERE @patient_account IS NOT NULL AND @mother_patient IS NOT NULL;

SET @family_doctor_a = (SELECT id FROM employee WHERE emp_no='D003' LIMIT 1);
SET @family_doctor_b = (SELECT id FROM employee WHERE emp_no='D002' LIMIT 1);
INSERT IGNORE INTO schedule(doctor_id,dept_id,work_date,time_slot,total_num,remain_num,reg_fee,version,status,create_time,deleted)
SELECT @family_doctor_a,dept_id,DATE_SUB(CURDATE(),INTERVAL 42 DAY),'家属档案A',1,0,8,0,3,NOW(),0
FROM employee WHERE id=@family_doctor_a AND @father_patient IS NOT NULL;
INSERT IGNORE INTO schedule(doctor_id,dept_id,work_date,time_slot,total_num,remain_num,reg_fee,version,status,create_time,deleted)
SELECT @family_doctor_b,dept_id,DATE_SUB(CURDATE(),INTERVAL 55 DAY),'家属档案B',1,0,15,0,3,NOW(),0
FROM employee WHERE id=@family_doctor_b AND @mother_patient IS NOT NULL;
SET @family_schedule_a = (SELECT id FROM schedule WHERE doctor_id=@family_doctor_a
                          AND work_date=DATE_SUB(CURDATE(),INTERVAL 42 DAY) AND time_slot='家属档案A' LIMIT 1);
SET @family_schedule_b = (SELECT id FROM schedule WHERE doctor_id=@family_doctor_b
                          AND work_date=DATE_SUB(CURDATE(),INTERVAL 55 DAY) AND time_slot='家属档案B' LIMIT 1);
INSERT IGNORE INTO registration(reg_no,patient_id,doctor_id,dept_id,schedule_id,reg_fee,source,visit_status,active_flag,reg_time,create_time,deleted)
SELECT CONCAT('DEMO-FAMILY-A-',@father_patient),@father_patient,@family_doctor_a,dept_id,@family_schedule_a,8,1,4,1,
       DATE_SUB(NOW(),INTERVAL 42 DAY),DATE_SUB(NOW(),INTERVAL 42 DAY),0
FROM employee WHERE id=@family_doctor_a AND @father_patient IS NOT NULL AND @family_schedule_a IS NOT NULL;
INSERT IGNORE INTO registration(reg_no,patient_id,doctor_id,dept_id,schedule_id,reg_fee,source,visit_status,active_flag,reg_time,create_time,deleted)
SELECT CONCAT('DEMO-FAMILY-B-',@mother_patient),@mother_patient,@family_doctor_b,dept_id,@family_schedule_b,15,1,4,1,
       DATE_SUB(NOW(),INTERVAL 55 DAY),DATE_SUB(NOW(),INTERVAL 55 DAY),0
FROM employee WHERE id=@family_doctor_b AND @mother_patient IS NOT NULL AND @family_schedule_b IS NOT NULL;

-- 健康科普（公告表已有 category 字段，保留原公告并增加科普内容）
INSERT IGNORE INTO hospital_announcement
(notice_code,title,category,summary,content,is_top,publish_status,publish_time,deleted)
VALUES
('SCI-HYPERTENSION','高血压人群的日常饮食','科普','控盐不等于不吃盐，合理饮食要长期坚持。','高血压管理首先要减少隐形盐。酱油、咸菜、加工肉和外卖汤汁都可能含盐较多，烹饪时可使用限盐勺，并用醋、葱姜蒜和天然香辛料增加风味。每天多吃一斤左右的新鲜蔬菜，主食适当加入燕麦、杂粮和薯类，选择鱼、禽、蛋、奶及豆制品作为蛋白质来源。少吃动物内脏、油炸食品和含糖饮料。规律进餐、控制体重、戒烟限酒和保持每周至少一百五十分钟的中等强度活动同样重要。家庭血压应固定时间测量并记录，不要因为一次结果正常就自行停药。仅供参考，请结合临床由医生判断。',0,2,NOW(),0),
('SCI-DIABETES','糖尿病指标如何监测','科普','血糖监测要固定时点，也要关注长期指标。','指尖血糖可以反映当下水平，空腹、餐后两小时和睡前监测的目的不同，应按照医生建议选择频次。餐前血糖有助于判断低血糖风险，餐后监测能帮助观察食物和运动的影响。糖化血红蛋白反映近两三个月的平均血糖，通常按医嘱定期复查。记录血糖时同时写下饮食、运动和用药情况，比只记数字更有价值。若反复出现心慌、出冷汗、手抖，应警惕低血糖并及时补充含糖食物。血糖控制目标因人而异，老年人和合并多种疾病者不宜照搬同一标准。仅供参考，请结合临床由医生判断。',0,2,NOW(),0),
('SCI-CHILD-FEVER','儿童发热的家庭处理','科普','先看精神状态，再科学降温，避免捂汗。','儿童发热是常见症状，体温高低并不能单独代表病情轻重。家庭护理应保证居室通风，衣着适度，鼓励少量多次饮水，不要用厚被捂汗。退热药应按年龄、体重和说明书或医嘱使用，不建议两种含相同成分的退热药叠加。测量体温时要记录时间和数值。三个月以下婴儿发热、持续高热、精神萎靡、呼吸费力、抽搐、反复呕吐或皮疹按压不褪色，都应尽快就医。退热的主要目的是改善舒适度，而不是把体温强行降到正常。仅供参考，请结合临床由医生判断。',0,2,NOW(),0),
('SCI-INFLUENZA','流感季怎样做好预防','科普','接种疫苗、手卫生、通风和及时休息最关键。','流感主要经飞沫和接触传播，冬春季节人群聚集时风险增加。接种当季流感疫苗是重要预防措施，老年人、儿童、孕妇和慢病患者应提前咨询医生。外出回家后用流动水和皂液洗手，咳嗽或打喷嚏时用纸巾遮挡，避免用手直接触摸眼口鼻。室内每天定时通风，前往医院等场所时按需要佩戴口罩。出现发热、咳嗽和全身酸痛后应居家休息，不带病上班上学，并观察呼吸困难和持续高热等警示症状。健康人群无需盲目服用抗生素。仅供参考，请结合临床由医生判断。',0,2,NOW(),0),
('SCI-BACK-PAIN','久坐腰痛的五项保健','科普','调整姿势、分段活动和适度锻炼比反复按摩更重要。','久坐时腰椎持续承受压力，建议每三十至四十五分钟起身活动，走动两分钟并做轻柔伸展。工作时让屏幕顶部与视线大致平齐，双脚平放地面，在腰后放置合适支撑。睡眠选择软硬适中的床垫，避免长期卧硬板床。急性疼痛期可短期减少负重，但不建议长时间绝对卧床。症状缓解后，在医生或康复治疗师指导下练习桥式、鸟狗式等核心稳定动作，循序渐进。若腰痛伴发热、外伤、夜间加重、下肢无力或大小便异常，应尽快就医。仅供参考，请结合临床由医生判断。',0,2,NOW(),0),
('SCI-REPORT-READ','体检指标异常怎么看','科普','箭头不等于疾病，结合实际指标和复查趋势判断。','体检报告中的偏高或偏低表示结果超出该实验室参考范围，并不等同于确诊疾病。检验前是否空腹、睡眠、运动和近期用药都会影响结果，同一指标在不同实验室的参考范围也可能不同。应先关注医生标注的重点异常，再结合症状、既往史和其他检查综合判断，必要时按建议复查并比较变化趋势。报告正常也不代表可以忽略持续不适，出现胸痛、呼吸困难、黑便或意识改变等情况仍需及时就医。保存历年报告有助于医生了解长期变化。仅供参考，请结合临床由医生判断。',0,2,NOW(),0);

-- 演示数据：同一患者三次血糖结果、医生评价和一条待缴费消息
SET @glu_item = (SELECT id FROM exam_item WHERE item_code='LAB-GLU' LIMIT 1);
SET @demo_reg = COALESCE((SELECT id FROM registration WHERE patient_id=@own_patient ORDER BY id DESC LIMIT 1), 0);
SET @demo_doctor = (SELECT id FROM employee WHERE emp_no='D001' LIMIT 1);
INSERT IGNORE INTO exam_order(order_no,reg_id,patient_id,doctor_id,total_amount,status,ordered_time,paid_time,reported_time,source,create_time,deleted)
SELECT 'DEMO-GLU-1',@demo_reg,@own_patient,@demo_doctor,12,4,DATE_SUB(NOW(),INTERVAL 150 DAY),DATE_SUB(NOW(),INTERVAL 150 DAY),DATE_SUB(NOW(),INTERVAL 149 DAY),'医生开单',DATE_SUB(NOW(),INTERVAL 150 DAY),0
WHERE @glu_item IS NOT NULL AND @own_patient IS NOT NULL;
INSERT IGNORE INTO exam_order(order_no,reg_id,patient_id,doctor_id,total_amount,status,ordered_time,paid_time,reported_time,source,create_time,deleted)
SELECT 'DEMO-GLU-2',@demo_reg,@own_patient,@demo_doctor,12,4,DATE_SUB(NOW(),INTERVAL 75 DAY),DATE_SUB(NOW(),INTERVAL 75 DAY),DATE_SUB(NOW(),INTERVAL 74 DAY),'医生开单',DATE_SUB(NOW(),INTERVAL 75 DAY),0
WHERE @glu_item IS NOT NULL AND @own_patient IS NOT NULL;
INSERT IGNORE INTO exam_order(order_no,reg_id,patient_id,doctor_id,total_amount,status,ordered_time,paid_time,reported_time,source,create_time,deleted)
SELECT 'DEMO-GLU-3',@demo_reg,@own_patient,@demo_doctor,12,4,DATE_SUB(NOW(),INTERVAL 10 DAY),DATE_SUB(NOW(),INTERVAL 10 DAY),DATE_SUB(NOW(),INTERVAL 9 DAY),'医生开单',DATE_SUB(NOW(),INTERVAL 10 DAY),0
WHERE @glu_item IS NOT NULL AND @own_patient IS NOT NULL;
INSERT IGNORE INTO exam_order_item(order_id,item_id,item_name,price,unit,reference_range,result_value,result_unit,abnormal_flag,conclusion,examined_time,reported_time,status,create_time,deleted)
SELECT o.id,@glu_item,'空腹血糖',12,'次','3.9-6.1 mmol/L',x.val,'mmol/L',x.flag,x.conclusion,o.reported_time,o.reported_time,3,o.reported_time,0
FROM exam_order o
JOIN (SELECT 'DEMO-GLU-1' no,'6.8' val,1 flag,'轻度升高，建议复查' conclusion
      UNION ALL SELECT 'DEMO-GLU-2','7.3',1,'较上次升高，建议调整饮食并复诊'
      UNION ALL SELECT 'DEMO-GLU-3','5.6',0,'本次在参考范围内') x ON x.no=o.order_no
WHERE @glu_item IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM exam_order_item oi WHERE oi.order_id=o.id AND oi.deleted=0);
SET @done_reg = (SELECT id FROM registration WHERE visit_status=4 AND doctor_id IS NOT NULL ORDER BY id DESC LIMIT 1);
INSERT IGNORE INTO visit_evaluation (registration_id,patient_id,doctor_id,score,tags,content)
SELECT r.id,r.patient_id,r.doctor_id,5,'态度好,讲解清楚','讲解耐心，候诊过程清晰' FROM registration r WHERE r.id=@done_reg;
INSERT IGNORE INTO notification (user_id,patient_id,type,title,content,link_path,business_id,create_time)
SELECT u.id,p.id,'SYSTEM','欢迎使用健康服务','您可以在个人中心绑定家人、查看电子就诊卡并管理消息。','/patient/home',1,NOW()
FROM patient p JOIN sys_user u ON u.id=p.user_id WHERE u.username='13900000001' LIMIT 1;

DROP PROCEDURE IF EXISTS m13_add_column;
DROP PROCEDURE IF EXISTS m13_add_index;
