USE clinic;
SET NAMES utf8mb4;

-- 前置：m16（复诊字段）、m19（角色权限）、m20（notification.dedupe_key/唯一索引）、m21（有效期）。
-- 本脚本负责把 m20 的复诊唯一表达式升级到旧状态 3/8，并回填旧通知的 patient_id。
SET @m22_sql = IF(
  EXISTS(SELECT 1 FROM information_schema.STATISTICS WHERE TABLE_SCHEMA=DATABASE()
         AND TABLE_NAME='registration' AND INDEX_NAME='uk_registration_active_follow_up'),
  'ALTER TABLE registration DROP INDEX uk_registration_active_follow_up',
  'SELECT 1');
PREPARE m22_stmt FROM @m22_sql; EXECUTE m22_stmt; DEALLOCATE PREPARE m22_stmt;

SET @m22_sql = IF(
  EXISTS(SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE()
         AND TABLE_NAME='registration' AND COLUMN_NAME='active_follow_up_of_reg_id'),
  'ALTER TABLE registration DROP COLUMN active_follow_up_of_reg_id',
  'SELECT 1');
PREPARE m22_stmt FROM @m22_sql; EXECUTE m22_stmt; DEALLOCATE PREPARE m22_stmt;

-- 历史上同一原挂号可能留下多条有效状态 3/8 复诊。保留最早一条的关联，
-- 其余记录不删除，只解除 follow_up_of_reg_id，随后统一状态为 2。
INSERT INTO operation_audit_log(module_code,action_code,biz_type,biz_id,biz_no,operator_id,
                                operator_name,summary,before_data,after_data,create_time,deleted)
SELECT 'REGISTRATION','FOLLOW_UP_DUPLICATE_DETACHED','REGISTRATION',r.id,r.reg_no,NULL,'系统',
       '清理历史重复复诊关联，保留挂号记录',CONCAT('关联原挂号ID=',r.follow_up_of_reg_id),
       '关联置空；复诊挂号本身保留',NOW(),0
FROM registration r
JOIN (
  SELECT follow_up_of_reg_id,MIN(id) keep_id
  FROM registration
  WHERE deleted=0 AND active_flag=1 AND follow_up_of_reg_id IS NOT NULL
    AND visit_status IN (1,2,3,4,8)
  GROUP BY follow_up_of_reg_id HAVING COUNT(*)>1
) d ON d.follow_up_of_reg_id=r.follow_up_of_reg_id
WHERE r.id<>d.keep_id
  AND NOT EXISTS (SELECT 1 FROM operation_audit_log a
                  WHERE a.deleted=0 AND a.action_code='FOLLOW_UP_DUPLICATE_DETACHED'
                    AND a.biz_id=r.id);

UPDATE registration r
JOIN (
  SELECT follow_up_of_reg_id,MIN(id) keep_id
  FROM registration
  WHERE deleted=0 AND active_flag=1 AND follow_up_of_reg_id IS NOT NULL
    AND visit_status IN (1,2,3,4,8)
  GROUP BY follow_up_of_reg_id HAVING COUNT(*)>1
) d ON d.follow_up_of_reg_id=r.follow_up_of_reg_id
SET r.follow_up_of_reg_id=NULL
WHERE r.id<>d.keep_id;

UPDATE registration SET visit_status=2 WHERE visit_status IN (3,8);

ALTER TABLE registration
  ADD COLUMN active_follow_up_of_reg_id BIGINT GENERATED ALWAYS AS (
      CASE WHEN deleted=0 AND active_flag=1
                AND visit_status IN (1,2,3,4,8)
           THEN follow_up_of_reg_id ELSE NULL END
  ) STORED COMMENT '有效复诊防重键';
ALTER TABLE registration
  ADD UNIQUE INDEX uk_registration_active_follow_up (active_follow_up_of_reg_id);

-- 旧通知可能只有 user_id 没有 patient_id，导致升级后的就诊人过滤看不到。
-- 先按自有档案绑定，再按业务 ID 精确回填代管家属通知。
UPDATE notification n
JOIN patient p ON p.user_id=n.user_id AND p.deleted=0
SET n.patient_id=p.id
WHERE n.patient_id IS NULL;

UPDATE notification n
JOIN registration r ON r.id=n.business_id
SET n.patient_id=r.patient_id
WHERE n.patient_id IS NULL
  AND n.type IN ('VISIT_REMIND','REG_SUCCESS','REG_RESCHEDULE','FOLLOW_UP');

UPDATE notification n
JOIN prescription p ON p.id=n.business_id
SET n.patient_id=p.patient_id
WHERE n.patient_id IS NULL AND n.type IN ('RX_PAY','RX_PICKUP');

UPDATE notification n
JOIN charge c ON c.id=n.business_id
SET n.patient_id=c.patient_id
WHERE n.patient_id IS NULL AND n.type='REFUND';

UPDATE notification n
JOIN exam_order e ON e.id=n.business_id
SET n.patient_id=e.patient_id
WHERE n.patient_id IS NULL AND n.type IN ('EXAM_PAY','EXAM_REPORT');

UPDATE notification n
JOIN online_consultation c ON c.id=n.business_id
SET n.patient_id=c.patient_id
WHERE n.patient_id IS NULL AND n.type IN ('CONSULT_REPLY','CONSULTATION_REPLY','ONLINE_REPLY');
