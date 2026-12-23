USE clinic;
SET NAMES utf8mb4;

-- m34：挂号费口径收敛 + 演示运营数据扩充。必须晚于 m33，可重复执行。
-- 1. 可预约号源统一按医生职称取费：主任 20、副主任 15、主治 10、住院 8。
-- 2. 仅同步“尚未缴费”的挂号与待缴收费单，不修改已经支付或退款的历史账务事实。
-- 3. 幂等补充 50 名演示患者档案、以昨日为滚动锚点的近 30 天 60 条就诊/缴费记录和药品消耗流水。
-- 4. 演示记录使用固定批次业务号判重，每次重跑将既有批次滚动到当前近 30 天；非整点号源不可预约。

SET @m34_anchor_date = DATE_SUB(CURDATE(),INTERVAL 1 DAY);

-- 清理旧版本跨日重跑遗留的无挂号孤儿演示号源。
DELETE sc
FROM schedule sc
LEFT JOIN registration r ON r.schedule_id=sc.id AND r.deleted=0
WHERE sc.create_by='m34-demo' AND r.id IS NULL;

UPDATE schedule s
JOIN employee e ON e.id=s.doctor_id
SET s.reg_fee=CASE e.title
        WHEN '主任医师' THEN 20.00
        WHEN '副主任医师' THEN 15.00
        WHEN '主治医师' THEN 10.00
        ELSE 8.00
    END,
    s.update_time=NOW()
WHERE s.deleted=0
  AND s.work_date>=CURDATE()
  AND s.reg_fee<>CASE e.title
        WHEN '主任医师' THEN 20.00
        WHEN '副主任医师' THEN 15.00
        WHEN '主治医师' THEN 10.00
        ELSE 8.00
    END;

-- 未缴挂号仍处于待缴费状态时，展示的号源价就是当前应收价。
UPDATE registration r
JOIN schedule s ON s.id=r.schedule_id AND s.deleted=0
JOIN charge c ON c.reg_id=r.id AND c.pres_id IS NULL AND c.exam_order_id IS NULL
              AND c.deleted=0 AND c.pay_status=1
SET r.reg_fee=s.reg_fee,
    c.reg_fee=s.reg_fee,
    c.amount=s.reg_fee,
    r.update_time=NOW(),
    c.update_time=NOW()
WHERE r.deleted=0
  AND r.visit_status=1
  AND r.active_flag=1
  AND r.valid_until IS NULL
  AND (r.reg_fee<>s.reg_fee OR c.reg_fee<>s.reg_fee OR c.amount<>s.reg_fee);

DROP TEMPORARY TABLE IF EXISTS m34_days;
CREATE TEMPORARY TABLE m34_days (
    day_offset INT NOT NULL PRIMARY KEY,
    work_date DATE NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
INSERT INTO m34_days VALUES
(0,DATE_SUB(@m34_anchor_date,INTERVAL 0 DAY)),(1,DATE_SUB(@m34_anchor_date,INTERVAL 1 DAY)),
(2,DATE_SUB(@m34_anchor_date,INTERVAL 2 DAY)),(3,DATE_SUB(@m34_anchor_date,INTERVAL 3 DAY)),
(4,DATE_SUB(@m34_anchor_date,INTERVAL 4 DAY)),(5,DATE_SUB(@m34_anchor_date,INTERVAL 5 DAY)),
(6,DATE_SUB(@m34_anchor_date,INTERVAL 6 DAY)),(7,DATE_SUB(@m34_anchor_date,INTERVAL 7 DAY)),
(8,DATE_SUB(@m34_anchor_date,INTERVAL 8 DAY)),(9,DATE_SUB(@m34_anchor_date,INTERVAL 9 DAY)),
(10,DATE_SUB(@m34_anchor_date,INTERVAL 10 DAY)),(11,DATE_SUB(@m34_anchor_date,INTERVAL 11 DAY)),
(12,DATE_SUB(@m34_anchor_date,INTERVAL 12 DAY)),(13,DATE_SUB(@m34_anchor_date,INTERVAL 13 DAY)),
(14,DATE_SUB(@m34_anchor_date,INTERVAL 14 DAY)),(15,DATE_SUB(@m34_anchor_date,INTERVAL 15 DAY)),
(16,DATE_SUB(@m34_anchor_date,INTERVAL 16 DAY)),(17,DATE_SUB(@m34_anchor_date,INTERVAL 17 DAY)),
(18,DATE_SUB(@m34_anchor_date,INTERVAL 18 DAY)),(19,DATE_SUB(@m34_anchor_date,INTERVAL 19 DAY)),
(20,DATE_SUB(@m34_anchor_date,INTERVAL 20 DAY)),(21,DATE_SUB(@m34_anchor_date,INTERVAL 21 DAY)),
(22,DATE_SUB(@m34_anchor_date,INTERVAL 22 DAY)),(23,DATE_SUB(@m34_anchor_date,INTERVAL 23 DAY)),
(24,DATE_SUB(@m34_anchor_date,INTERVAL 24 DAY)),(25,DATE_SUB(@m34_anchor_date,INTERVAL 25 DAY)),
(26,DATE_SUB(@m34_anchor_date,INTERVAL 26 DAY)),(27,DATE_SUB(@m34_anchor_date,INTERVAL 27 DAY)),
(28,DATE_SUB(@m34_anchor_date,INTERVAL 28 DAY)),(29,DATE_SUB(@m34_anchor_date,INTERVAL 29 DAY));

DROP TEMPORARY TABLE IF EXISTS m34_slot_nos;
CREATE TEMPORARY TABLE m34_slot_nos (
    slot_no TINYINT NOT NULL PRIMARY KEY
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
INSERT INTO m34_slot_nos VALUES (1),(2);

-- 50 个固定演示档案：姓氏 10 × 名字 5，身份证与手机号均按序号稳定生成。
DROP TEMPORARY TABLE IF EXISTS m34_surnames;
CREATE TEMPORARY TABLE m34_surnames (
    s TINYINT NOT NULL PRIMARY KEY,
    surname VARCHAR(8) NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
INSERT INTO m34_surnames VALUES
(1,'陈'),(2,'林'),(3,'黄'),(4,'张'),(5,'周'),
(6,'吴'),(7,'徐'),(8,'孙'),(9,'胡'),(10,'郑');

DROP TEMPORARY TABLE IF EXISTS m34_given_names;
CREATE TEMPORARY TABLE m34_given_names (
    g TINYINT NOT NULL PRIMARY KEY,
    given_name VARCHAR(16) NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
INSERT INTO m34_given_names VALUES
(1,'建华'),(2,'秀英'),(3,'志明'),(4,'雨晴'),(5,'文博');

DROP TEMPORARY TABLE IF EXISTS m34_patient_seed;
CREATE TEMPORARY TABLE m34_patient_seed (
    seq INT NOT NULL PRIMARY KEY,
    name VARCHAR(64) NOT NULL,
    gender TINYINT NOT NULL,
    birthday DATE NOT NULL,
    phone VARCHAR(20) NOT NULL,
    id_card VARCHAR(18) NOT NULL,
    address VARCHAR(200) NOT NULL,
    allergy_history VARCHAR(255) DEFAULT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

INSERT INTO m34_patient_seed
SELECT named.seq,
       CONCAT(named.surname,named.given_name),
       1 + MOD(named.seq,2),
       DATE_ADD(MAKEDATE(1944 + MOD(named.seq * 7,78),1), INTERVAL MOD(named.seq * 23,330) DAY),
       CONCAT('1398000',LPAD(named.seq,4,'0')),
       CONCAT('330199',DATE_FORMAT(
           DATE_ADD(MAKEDATE(1944 + MOD(named.seq * 7,78),1), INTERVAL MOD(named.seq * 23,330) DAY),
           '%Y%m%d'),LPAD(5000 + named.seq,4,'0')),
       CONCAT(
           CASE MOD(named.seq,4)
               WHEN 0 THEN '杭州市上城区'
               WHEN 1 THEN '杭州市西湖区'
               WHEN 2 THEN '杭州市拱墅区'
               ELSE '杭州市滨江区'
           END,
           CASE MOD(named.seq,3)
               WHEN 0 THEN '健康路'
               WHEN 1 THEN '文华街'
               ELSE '清和巷'
           END,
           MOD(named.seq * 11,90) + 1,
           '号'
       ),
       CASE
           WHEN MOD(named.seq,11)=0 THEN '青霉素过敏'
           WHEN MOD(named.seq,13)=0 THEN '磺胺类药物过敏'
           ELSE NULL
       END
FROM (
    SELECT ((s.s - 1) * 5) + g.g AS seq,s.surname,g.given_name
    FROM m34_surnames s
    CROSS JOIN m34_given_names g
) named
ORDER BY named.seq;

INSERT INTO patient
(name,gender,birthday,id_card,phone,address,allergy_history,
 create_time,update_time,create_by,deleted)
SELECT s.name,s.gender,s.birthday,s.id_card,s.phone,s.address,s.allergy_history,
       NOW(),NOW(),'m34-demo',0
FROM m34_patient_seed s
WHERE NOT EXISTS (
    SELECT 1 FROM patient existing WHERE existing.id_card=s.id_card
);

DROP TEMPORARY TABLE IF EXISTS m34_patient_ids;
CREATE TEMPORARY TABLE m34_patient_ids (
    seq INT NOT NULL PRIMARY KEY,
    patient_id BIGINT NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
INSERT INTO m34_patient_ids(seq,patient_id)
SELECT s.seq,p.id
FROM m34_patient_seed s
JOIN patient p ON p.id_card=s.id_card AND p.deleted=0;

DROP TEMPORARY TABLE IF EXISTS m34_demo_doctors;
CREATE TEMPORARY TABLE m34_demo_doctors (
    rn BIGINT NOT NULL PRIMARY KEY,
    doctor_id BIGINT NOT NULL,
    dept_id BIGINT NOT NULL,
    title VARCHAR(32),
    user_id BIGINT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
INSERT INTO m34_demo_doctors(rn,doctor_id,dept_id,title,user_id)
SELECT ROW_NUMBER() OVER (ORDER BY e.id),e.id,e.dept_id,e.title,e.user_id
FROM employee e
JOIN department d ON d.id=e.dept_id AND d.can_reg=1 AND d.deleted=0
WHERE e.emp_type=1 AND e.status=1 AND e.deleted=0;

SET @m34_doctor_count=(SELECT COUNT(*) FROM m34_demo_doctors);
SET @m34_patient_count=(SELECT COUNT(*) FROM m34_patient_ids);

-- 近 30 天每天 2 条已完成就诊；医生和患者按固定算式轮换，不覆盖任何既有业务行。
DROP TEMPORARY TABLE IF EXISTS m34_reg_seed;
CREATE TEMPORARY TABLE m34_reg_seed (
    seq INT NOT NULL PRIMARY KEY,
    work_date DATE NOT NULL,
    time_slot VARCHAR(16) NOT NULL,
    doctor_id BIGINT NOT NULL,
    dept_id BIGINT NOT NULL,
    doctor_user_id BIGINT,
    patient_id BIGINT NOT NULL,
    reg_fee DECIMAL(10,2) NOT NULL,
    reg_time DATETIME NOT NULL,
    checkin_time DATETIME NOT NULL,
    completed_time DATETIME NOT NULL,
    pay_time DATETIME NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

INSERT INTO m34_reg_seed
SELECT d.day_offset * 2 + slots.slot_no,
       d.work_date,
       CASE slots.slot_no WHEN 1 THEN '07:30-08:30' ELSE '17:30-18:30' END,
       doc.doctor_id,
       doc.dept_id,
       doc.user_id,
       pat.patient_id,
       CASE doc.title
           WHEN '主任医师' THEN 20.00
           WHEN '副主任医师' THEN 15.00
           WHEN '主治医师' THEN 10.00
           ELSE 8.00
       END,
       DATE_ADD(d.work_date,INTERVAL CASE slots.slot_no WHEN 1 THEN 7 ELSE 17 END HOUR),
       DATE_ADD(d.work_date,INTERVAL CASE slots.slot_no WHEN 1 THEN 8 ELSE 18 END HOUR),
       DATE_ADD(d.work_date,INTERVAL CASE slots.slot_no WHEN 1 THEN 9 ELSE 19 END HOUR),
       DATE_ADD(d.work_date,INTERVAL CASE slots.slot_no WHEN 1 THEN 6 ELSE 16 END HOUR)
FROM m34_days d
CROSS JOIN m34_slot_nos slots
JOIN m34_demo_doctors doc
  ON doc.rn=MOD(d.day_offset * 2 + slots.slot_no - 1,@m34_doctor_count) + 1
JOIN m34_patient_ids pat
  ON pat.seq=MOD(d.day_offset * 7 + slots.slot_no * 3,@m34_patient_count) + 1;

INSERT INTO schedule
(doctor_id,dept_id,work_date,time_slot,total_num,remain_num,reg_fee,
 version,status,create_time,update_time,create_by,deleted)
SELECT doctor_id,dept_id,work_date,time_slot,6,0,reg_fee,
       0,0,DATE_SUB(reg_time,INTERVAL 1 HOUR),NOW(),'m34-demo',0
FROM m34_reg_seed s
WHERE NOT EXISTS (
    SELECT 1 FROM schedule existing
    WHERE existing.doctor_id=s.doctor_id
      AND existing.work_date=s.work_date
      AND existing.time_slot=s.time_slot
);

INSERT INTO registration
(reg_no,patient_id,doctor_id,dept_id,schedule_id,reg_fee,source,visit_status,
 active_flag,reg_time,checkin_time,queue_no,call_status,completed_time,completed_by,
 valid_until,reschedule_count,create_time,update_time,create_by,deleted)
SELECT CONCAT('M34-DEMO-',LPAD(s.seq,4,'0')),
       s.patient_id,s.doctor_id,s.dept_id,sc.id,sc.reg_fee,1,4,
       1,s.reg_time,s.checkin_time,1,0,s.completed_time,s.doctor_user_id,
       TIMESTAMP(DATE_ADD(s.work_date,INTERVAL 6 DAY),'23:59:59'),0,
       s.reg_time,s.completed_time,'m34-demo',0
FROM m34_reg_seed s
JOIN schedule sc
  ON sc.doctor_id=s.doctor_id
 AND sc.work_date=s.work_date
 AND sc.time_slot=s.time_slot
 AND sc.deleted=0
WHERE NOT EXISTS (
    SELECT 1 FROM registration existing
    WHERE existing.reg_no=CONCAT('M34-DEMO-',LPAD(s.seq,4,'0'))
);

-- 固定演示批次按日期锚点滚动复用原业务号，避免跨日重跑累积新记录。
UPDATE registration r
JOIN m34_reg_seed s ON r.reg_no=CONCAT('M34-DEMO-',LPAD(s.seq,4,'0'))
JOIN schedule sc ON sc.doctor_id=s.doctor_id AND sc.work_date=s.work_date
                AND sc.time_slot=s.time_slot AND sc.deleted=0
SET r.patient_id=s.patient_id,r.doctor_id=s.doctor_id,r.dept_id=s.dept_id,
    r.schedule_id=sc.id,r.reg_fee=sc.reg_fee,
    r.reg_time=LEAST(s.reg_time,NOW()),
    r.checkin_time=LEAST(s.checkin_time,NOW()),
    r.completed_time=LEAST(s.completed_time,NOW()),
    r.valid_until=TIMESTAMP(DATE_ADD(s.work_date,INTERVAL 6 DAY),'23:59:59'),
    r.update_time=NOW()
WHERE r.deleted=0;

INSERT INTO medical_record
(reg_id,patient_id,doctor_id,chief_complaint,present_illness,past_history,
 allergy_snapshot,physical_exam,temperature,systolic_bp,diastolic_bp,pulse,
 diagnosis,diagnosis_code,advice,status,signed_time,create_time,update_time,create_by,deleted)
SELECT r.id,r.patient_id,r.doctor_id,
       ELT(MOD(CAST(RIGHT(r.reg_no,4) AS UNSIGNED),6) + 1,
           '咳嗽咽痛 2 天','头晕乏力 1 周','餐后腹胀 3 天','关节酸痛复发','皮肤瘙痒 2 天','复诊评估用药'),
       '症状平稳，无胸痛、呼吸困难或意识障碍，已完成本次门诊检查与用药核对。',
       '既往史及过敏史已由接诊医生核对。',
       p.allergy_history,'生命体征平稳，心肺腹查体未见明显异常。',
       36.5,128 + MOD(CAST(RIGHT(r.reg_no,4) AS UNSIGNED),8),
       78 + MOD(CAST(RIGHT(r.reg_no,4) AS UNSIGNED),6),
       72 + MOD(CAST(RIGHT(r.reg_no,4) AS UNSIGNED),12),
       ELT(MOD(CAST(RIGHT(r.reg_no,4) AS UNSIGNED),6) + 1,
           '急性上呼吸道感染','原发性高血压随访','功能性消化不良','骨关节炎复查','过敏性皮炎','慢病复诊'),
       ELT(MOD(CAST(RIGHT(r.reg_no,4) AS UNSIGNED),6) + 1,
           'J06.9','I10.x','K30.x','M19.9','L23.9','Z09.0'),
       '按本次处方规范用药，注意休息与饮食，症状加重及时复诊。',
       2,r.completed_time,r.completed_time,r.completed_time,'m34-demo',0
FROM registration r
JOIN patient p ON p.id=r.patient_id
WHERE r.reg_no LIKE 'M34-DEMO-%' AND r.deleted=0
  AND NOT EXISTS (
      SELECT 1 FROM medical_record existing WHERE existing.reg_id=r.id
  );

UPDATE medical_record mr
JOIN registration r ON r.id=mr.reg_id
SET mr.signed_time=LEAST(r.completed_time,NOW()),
    mr.create_time=r.reg_time,mr.update_time=NOW()
WHERE r.create_by='m34-demo' AND r.deleted=0 AND mr.deleted=0;

-- 旧版本曾在当天写入 07:30/17:30 等非整点演示号源；迁移后统一禁止预约。
UPDATE schedule
SET remain_num=0,status=0,update_time=NOW()
WHERE create_by='m34-demo'
  AND (remain_num<>0 OR status<>0);

UPDATE schedule sc
JOIN registration r ON r.schedule_id=sc.id AND r.deleted=0
SET sc.remain_num=0,sc.status=0,sc.update_time=NOW()
WHERE r.create_by='m34-demo' AND sc.time_slot IN ('07:30-08:30','17:30-18:30')
  AND (sc.remain_num<>0 OR sc.status<>0);

-- 修复旧版本可能已写入的未来完成时间，已发生业务事实不倒拨到未来。
UPDATE medical_record mr
JOIN registration r ON r.id=mr.reg_id
SET mr.signed_time=LEAST(COALESCE(mr.signed_time,NOW()),NOW()),
    mr.update_time=NOW()
WHERE r.create_by='m34-demo' AND mr.signed_time>NOW();

UPDATE charge c
JOIN registration r ON r.id=c.reg_id
SET c.pay_time=LEAST(COALESCE(c.pay_time,NOW()),NOW()),
    c.update_time=NOW()
WHERE r.create_by='m34-demo' AND c.pay_time>NOW();

UPDATE registration
SET reg_time=LEAST(reg_time,NOW()),
    checkin_time=LEAST(COALESCE(checkin_time,reg_time),NOW()),
    completed_time=LEAST(completed_time,NOW()),
    update_time=NOW()
WHERE create_by='m34-demo'
  AND (reg_time>NOW() OR checkin_time>NOW() OR completed_time>NOW());

UPDATE registration r
JOIN m34_reg_seed s ON r.reg_no=CONCAT('M34-DEMO-',LPAD(s.seq,4,'0'))
SET r.reg_time=LEAST(s.reg_time,NOW()),
    r.checkin_time=LEAST(s.checkin_time,NOW()),
    r.completed_time=LEAST(s.completed_time,NOW()),
    r.update_time=NOW()
WHERE r.deleted=0;

INSERT INTO charge
(charge_no,patient_id,reg_id,amount,reg_fee,pres_amount,pay_type,channel,pay_status,
 pay_time,create_time,update_time,create_by,deleted)
SELECT CONCAT('M34C',RIGHT(r.reg_no,4)),r.patient_id,r.id,
       r.reg_fee,r.reg_fee,0,2,2,2,
       DATE_SUB(r.checkin_time,INTERVAL 20 MINUTE),r.reg_time,r.checkin_time,'m34-demo',0
FROM registration r
WHERE r.reg_no LIKE 'M34-DEMO-%' AND r.deleted=0
  AND NOT EXISTS (
      SELECT 1 FROM charge existing
      WHERE existing.charge_no=CONCAT('M34C',RIGHT(r.reg_no,4))
  );

INSERT INTO payment_transaction
(txn_no,charge_id,patient_id,amount,channel,status,idempotency_key,operator_id,
 paid_time,remark,create_time,update_time,create_by,deleted)
SELECT CONCAT('M34T',RIGHT(c.charge_no,4)),c.id,c.patient_id,c.amount,2,1,
       CONCAT('m34-demo-payment:',c.charge_no),NULL,
       c.pay_time,'演示历史缴费',c.pay_time,c.pay_time,'m34-demo',0
FROM charge c
WHERE c.charge_no LIKE 'M34C%' AND c.deleted=0
  AND NOT EXISTS (
      SELECT 1 FROM payment_transaction existing
      WHERE existing.txn_no=CONCAT('M34T',RIGHT(c.charge_no,4))
  );

UPDATE charge c
JOIN registration r ON r.id=c.reg_id
SET c.pay_time=LEAST(DATE_SUB(r.checkin_time,INTERVAL 20 MINUTE),NOW()),
    c.create_time=r.reg_time,c.update_time=NOW()
WHERE r.create_by='m34-demo' AND c.create_by='m34-demo' AND c.deleted=0;

UPDATE payment_transaction t
JOIN charge c ON c.id=t.charge_id
JOIN registration r ON r.id=c.reg_id
SET t.paid_time=c.pay_time,t.create_time=c.pay_time,t.update_time=NOW()
WHERE r.create_by='m34-demo' AND t.create_by='m34-demo' AND t.deleted=0;

-- 药品净消耗榜也使用固定演示流水；仅写历史日志，不再次扣减当前库存。
INSERT INTO stock_log
(medicine_id,batch_id,type,quantity,biz_no,operator_id,remark,create_time,deleted)
SELECT m.id,NULL,2,3 + MOD(d.day_offset + slots.slot_no,8),
       CONCAT('M34-ST-',LPAD(d.day_offset,2,'0'),'-',slots.slot_no),NULL,
       '演示历史发药消耗',DATE_ADD(d.work_date,INTERVAL CASE slots.slot_no WHEN 1 THEN 10 ELSE 15 END HOUR),0
FROM m34_days d
CROSS JOIN m34_slot_nos slots
JOIN medicine m ON m.med_code=CASE MOD(d.day_offset * 2 + slots.slot_no - 1,8)
    WHEN 0 THEN 'M002'
    WHEN 1 THEN 'M035'
    WHEN 2 THEN 'M046'
    WHEN 3 THEN 'M051'
    WHEN 4 THEN 'M067'
    WHEN 5 THEN 'M073'
    WHEN 6 THEN 'M084'
    ELSE 'M114'
END AND m.deleted=0
WHERE NOT EXISTS (
    SELECT 1 FROM stock_log existing
    WHERE existing.biz_no=CONCAT('M34-ST-',LPAD(d.day_offset,2,'0'),'-',slots.slot_no)
      AND existing.deleted=0
);

UPDATE stock_log sl
JOIN m34_days d ON sl.biz_no=CONCAT('M34-ST-',LPAD(d.day_offset,2,'0'),'-1')
SET sl.create_time=DATE_ADD(d.work_date,INTERVAL 10 HOUR)
WHERE sl.deleted=0;
UPDATE stock_log sl
JOIN m34_days d ON sl.biz_no=CONCAT('M34-ST-',LPAD(d.day_offset,2,'0'),'-2')
SET sl.create_time=DATE_ADD(d.work_date,INTERVAL 15 HOUR)
WHERE sl.deleted=0;

SELECT 'M34_FEE_AND_DEMO_EXPANSION' AS stage,
       (SELECT COUNT(*) FROM patient WHERE deleted=0) AS patient_count,
       (SELECT COUNT(*) FROM registration WHERE reg_no LIKE 'M34-DEMO-%' AND deleted=0) AS demo_registration_count,
       (SELECT COUNT(*) FROM charge WHERE charge_no LIKE 'M34C%' AND pay_status=2 AND deleted=0) AS demo_paid_charge_count,
       (SELECT COUNT(*) FROM stock_log WHERE biz_no LIKE 'M34-ST-%' AND deleted=0) AS demo_stock_log_count;

DROP TEMPORARY TABLE IF EXISTS m34_reg_seed;
DROP TEMPORARY TABLE IF EXISTS m34_demo_doctors;
DROP TEMPORARY TABLE IF EXISTS m34_patient_ids;
DROP TEMPORARY TABLE IF EXISTS m34_patient_seed;
DROP TEMPORARY TABLE IF EXISTS m34_given_names;
DROP TEMPORARY TABLE IF EXISTS m34_surnames;
DROP TEMPORARY TABLE IF EXISTS m34_slot_nos;
DROP TEMPORARY TABLE IF EXISTS m34_days;

-- 若已有旧版演示挂号，本轮按固定基准日生成的新号源没有被挂号引用，收尾清除。
DELETE sc
FROM schedule sc
LEFT JOIN registration r ON r.schedule_id=sc.id AND r.deleted=0
WHERE sc.create_by='m34-demo' AND r.id IS NULL;
