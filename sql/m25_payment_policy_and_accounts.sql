USE clinic;
SET NAMES utf8mb4;

-- M25：未缴挂号只保留 30 分钟缴费时限；手机号患者账号收敛为 13900000001–10；
-- 清理新医生被旧续期逻辑膨胀的未来排班，并增加独立第二收费员与四眼退费规则。
-- 前置：m20 → m21 → m22 → m23 → m24 已执行。脚本可重复运行。

-- 三项数据整理各执行一次；重复启动不覆盖后续人工维护的历史快照和未来排班。
SET @m25_allergy_normalized=EXISTS(
  SELECT 1 FROM operation_audit_log
  WHERE deleted=0 AND module_code='SYSTEM' AND action_code='M25_ALLERGY_NORMALIZED'
    AND biz_no='m25'
);
SET @m25_schedule_cleanup_done=EXISTS(
  SELECT 1 FROM operation_audit_log
  WHERE deleted=0 AND module_code='SYSTEM' AND action_code='M25_SLOT_CLEANUP'
    AND biz_no='m25'
);

-- 1. 挂号表增加缴费截止时间。有效截止仍只使用 valid_until。
SET @m25_sql=IF(
  EXISTS(SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE()
         AND TABLE_NAME='registration' AND COLUMN_NAME='payment_deadline'),
  'SELECT 1',
  'ALTER TABLE registration ADD COLUMN payment_deadline DATETIME DEFAULT NULL COMMENT ''未缴挂号缴费截止时间''');
PREPARE m25_stmt FROM @m25_sql; EXECUTE m25_stmt; DEALLOCATE PREPARE m25_stmt;
SET @m25_sql=IF(
  EXISTS(SELECT 1 FROM information_schema.STATISTICS WHERE TABLE_SCHEMA=DATABASE()
         AND TABLE_NAME='registration' AND INDEX_NAME='idx_registration_payment_deadline'),
  'SELECT 1',
  'ALTER TABLE registration ADD INDEX idx_registration_payment_deadline (visit_status,payment_deadline)');
PREPARE m25_stmt FROM @m25_sql; EXECUTE m25_stmt; DEALLOCATE PREPARE m25_stmt;

-- 2. 存量未缴：有效期内展示过的 valid_until 立即失效，改为 reg_time+30 分钟。
UPDATE registration r
SET r.payment_deadline=COALESCE(r.payment_deadline,DATE_ADD(r.reg_time,INTERVAL 30 MINUTE)),
    r.valid_until=NULL
WHERE r.deleted=0 AND r.visit_status=1 AND r.active_flag=1 AND r.reg_fee>0
  AND NOT EXISTS (
      SELECT 1 FROM charge c
      WHERE c.reg_id=r.id AND c.pres_id IS NULL AND c.exam_order_id IS NULL
        AND c.pay_status=2 AND c.reg_fee>0 AND c.deleted=0
  );

-- 超时未缴先归还号源，再进入独立状态 9，不能只写 cancel_reason 冒充退号。
UPDATE schedule s
JOIN (
  SELECT r.schedule_id,COUNT(*) release_count
  FROM registration r
  WHERE r.deleted=0 AND r.visit_status=1 AND r.active_flag=1
    AND r.valid_until IS NULL AND r.payment_deadline<NOW()
  GROUP BY r.schedule_id
) x ON x.schedule_id=s.id
SET s.remain_num=LEAST(s.total_num,s.remain_num+x.release_count),
    s.status=CASE WHEN s.status=2 AND s.remain_num+x.release_count>0 THEN 1 ELSE s.status END,
    s.version=s.version+1,
    s.update_time=NOW();

UPDATE registration r
SET r.visit_status=9,r.active_flag=NULL,r.cancel_time=NOW(),
    r.cancel_reason='超时未缴费自动取消'
WHERE r.deleted=0 AND r.visit_status=1 AND r.valid_until IS NULL
  AND r.payment_deadline IS NOT NULL AND r.payment_deadline<NOW();

UPDATE charge c JOIN registration r ON r.id=c.reg_id
SET c.pay_status=4,c.update_time=NOW()
WHERE r.visit_status=9 AND r.cancel_reason='超时未缴费自动取消'
  AND c.pres_id IS NULL AND c.exam_order_id IS NULL AND c.pay_status=1 AND c.deleted=0;

INSERT INTO operation_audit_log(module_code,action_code,biz_type,biz_id,biz_no,operator_id,
                                operator_name,summary,before_data,after_data,create_time,deleted)
SELECT 'REGISTRATION','PAYMENT_TIMEOUT_CANCEL','REGISTRATION',r.id,r.reg_no,NULL,'系统',
       '未缴费挂号超过缴费时限自动取消','状态=待缴费；有效期未生效',
       CONCAT('状态=超时已取消；缴费截止=',DATE_FORMAT(r.payment_deadline,'%Y-%m-%d %H:%i:%s'),
              '；号源名额已释放'),NOW(),0
FROM registration r
WHERE r.visit_status=9 AND r.cancel_reason='超时未缴费自动取消'
  AND NOT EXISTS (
      SELECT 1 FROM operation_audit_log a
      WHERE a.deleted=0 AND a.action_code='PAYMENT_TIMEOUT_CANCEL' AND a.biz_id=r.id
  );

-- 3. 患者账号最终为手机号 13900000001–13900000010。
-- 13900000001 是既有原账号，不改密码、绑定和历史。m23 旧 patient1–9 保留原档案、绑定、
-- 过敏史和历史业务数据，仅改登录用户名；patient10 是无业务数据的多余空档案，迁移时删除。
UPDATE sys_user u SET u.username='13900000002',u.update_time=NOW()
WHERE u.username='patient1' AND NOT EXISTS (SELECT 1 FROM (SELECT id FROM sys_user WHERE username='13900000002') x);
UPDATE sys_user u SET u.username='13900000003',u.update_time=NOW()
WHERE u.username='patient2' AND NOT EXISTS (SELECT 1 FROM (SELECT id FROM sys_user WHERE username='13900000003') x);
UPDATE sys_user u SET u.username='13900000004',u.update_time=NOW()
WHERE u.username='patient3' AND NOT EXISTS (SELECT 1 FROM (SELECT id FROM sys_user WHERE username='13900000004') x);
UPDATE sys_user u SET u.username='13900000005',u.update_time=NOW()
WHERE u.username='patient4' AND NOT EXISTS (SELECT 1 FROM (SELECT id FROM sys_user WHERE username='13900000005') x);
UPDATE sys_user u SET u.username='13900000006',u.update_time=NOW()
WHERE u.username='patient5' AND NOT EXISTS (SELECT 1 FROM (SELECT id FROM sys_user WHERE username='13900000006') x);
UPDATE sys_user u SET u.username='13900000007',u.update_time=NOW()
WHERE u.username='patient6' AND NOT EXISTS (SELECT 1 FROM (SELECT id FROM sys_user WHERE username='13900000007') x);
UPDATE sys_user u SET u.username='13900000008',u.update_time=NOW()
WHERE u.username='patient7' AND NOT EXISTS (SELECT 1 FROM (SELECT id FROM sys_user WHERE username='13900000008') x);
UPDATE sys_user u SET u.username='13900000009',u.update_time=NOW()
WHERE u.username='patient8' AND NOT EXISTS (SELECT 1 FROM (SELECT id FROM sys_user WHERE username='13900000009') x);
UPDATE sys_user u SET u.username='13900000010',u.update_time=NOW()
WHERE u.username='patient9' AND NOT EXISTS (SELECT 1 FROM (SELECT id FROM sys_user WHERE username='13900000010') x);

-- patient6 不再是儿童本人，改为 34 岁儿童家长；原绑定和空业务历史保留。
UPDATE patient p JOIN sys_user u ON u.id=p.user_id
SET p.name='赵婉清',p.gender=2,p.birthday=DATE_SUB(CURDATE(),INTERVAL 34 YEAR),p.update_time=NOW(),
    u.real_name='赵婉清',u.update_time=NOW()
WHERE p.phone='13900000106' AND u.username='13900000007' AND u.real_name='赵子轩';

DELETE pf FROM patient_family pf
JOIN sys_user u ON u.id=pf.account_user_id
WHERE u.username='patient10';
DELETE u FROM sys_user u JOIN sys_role r ON r.id=u.role_id
WHERE u.username='patient10' AND r.role_code='patient';
DELETE p FROM patient p
WHERE p.phone='13900000110' AND p.name='马俊'
  AND NOT EXISTS (SELECT 1 FROM registration r WHERE r.patient_id=p.id)
  AND NOT EXISTS (SELECT 1 FROM medical_record m WHERE m.patient_id=p.id)
  AND NOT EXISTS (SELECT 1 FROM prescription x WHERE x.patient_id=p.id)
  AND NOT EXISTS (SELECT 1 FROM exam_order e WHERE e.patient_id=p.id);

-- 历史演示病历的过敏快照与最终档案一致（patient2 磺胺类、patient8 青霉素）。
UPDATE medical_record m
JOIN registration r ON r.id=m.reg_id AND r.reg_no LIKE 'DEMO-P%'
JOIN patient p ON p.id=m.patient_id
SET m.allergy_snapshot=p.allergy_history,m.update_time=NOW()
WHERE @m25_allergy_normalized=0;

-- 4. D013–D041 的种子轮转固定为“每人每天 1 个时段”。删除旧续期逻辑产生且没有任何
-- 挂号引用的多余未来号源；有业务引用的排班保留，不能为整洁而破坏挂号。
DELETE s FROM schedule s
JOIN employee e ON e.id=s.doctor_id AND e.emp_no BETWEEN 'D013' AND 'D041'
WHERE @m25_schedule_cleanup_done=0
  AND s.deleted=0
  AND s.work_date BETWEEN CURDATE() AND DATE_ADD(CURDATE(),INTERVAL 13 DAY)
  AND s.time_slot <> ELT(
      MOD(TO_DAYS(s.work_date)+CAST(RIGHT(e.emp_no,2) AS UNSIGNED),6)+1,
      '08:00-09:00','09:00-10:00','10:00-11:00','14:00-15:00','15:00-16:00','16:00-17:00')
  AND NOT EXISTS (SELECT 1 FROM registration r WHERE r.schedule_id=s.id);

-- 5. 收费岗位命名与第二收费员：保留原 cashier；增加 cashier2 作为另一操作人，
-- 同一收费单的收费人与退费审核人不得相同。角色统一叫“挂号收费员”。
UPDATE sys_role SET role_name='挂号收费员',remark='现场挂号、签到、收费与退费'
WHERE role_code='cashier';

INSERT IGNORE INTO sys_user(username,password,real_name,phone,role_id,status,create_time,update_time,create_by,deleted)
SELECT 'cashier2','$2a$10$4l6AP/icorq1hAJepnecleA7EKafKDA9tGzGdhiQ427xjAogAmyYC',
       '丁琳','13800000024',r.id,1,NOW(),NOW(),'m25',0
FROM sys_role r WHERE r.role_code='cashier';

UPDATE employee e JOIN sys_user u ON u.username='cashier2'
SET e.user_id=u.id,e.update_time=NOW()
WHERE e.emp_no='C002' AND e.emp_type=3 AND e.user_id IS NULL;

INSERT IGNORE INTO sys_role_permission(role_id,permission_id,create_by)
SELECT r.id,p.id,'m25'
FROM sys_role r JOIN sys_permission p
WHERE r.role_code='cashier' AND p.perm_code='menu:schedule';

INSERT INTO operation_audit_log
(module_code,action_code,biz_type,biz_id,biz_no,operator_id,operator_name,
 summary,before_data,after_data,create_time,deleted)
SELECT 'SYSTEM','M25_ALLERGY_NORMALIZED','MIGRATION',NULL,'m25',NULL,'系统',
       '历史演示病历过敏快照与最终档案对齐','旧 m23 演示快照','已完成一次性对齐',NOW(),0
FROM DUAL
WHERE NOT EXISTS (
    SELECT 1 FROM operation_audit_log a
    WHERE a.deleted=0 AND a.module_code='SYSTEM'
      AND a.action_code='M25_ALLERGY_NORMALIZED' AND a.biz_no='m25'
);

INSERT INTO operation_audit_log
(module_code,action_code,biz_type,biz_id,biz_no,operator_id,operator_name,
 summary,before_data,after_data,create_time,deleted)
SELECT 'SYSTEM','M25_SLOT_CLEANUP','MIGRATION',NULL,'m25',NULL,'系统',
       '清理 D013–D041 被旧续期逻辑膨胀且未被挂号引用的未来排班',
       '历史时段模板逐日补满','每名扩展医生每天仅保留轮转时段',NOW(),0
FROM DUAL
WHERE NOT EXISTS (
    SELECT 1 FROM operation_audit_log a
    WHERE a.deleted=0 AND a.module_code='SYSTEM'
      AND a.action_code='M25_SLOT_CLEANUP' AND a.biz_no='m25'
);

SET @m25_allergy_normalized=NULL;
SET @m25_schedule_cleanup_done=NULL;
SET @m25_sql=NULL;
