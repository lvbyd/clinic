USE clinic;
SET NAMES utf8mb4;

-- 挂号有效期为号源日期起 7 个自然日，至第 7 天 23:59:59。
-- visit_status=7 是独立的“已过期”，不与 visit_status=5“已退号”混用。
SET @m21_sql = IF(
  EXISTS(SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE()
         AND TABLE_NAME='registration' AND COLUMN_NAME='valid_until'),
  'SELECT 1',
  'ALTER TABLE registration ADD COLUMN valid_until DATETIME DEFAULT NULL COMMENT ''挂号有效期截止时间''');
PREPARE m21_stmt FROM @m21_sql; EXECUTE m21_stmt; DEALLOCATE PREPARE m21_stmt;
SET @m21_sql = IF(
  EXISTS(SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE()
         AND TABLE_NAME='registration' AND COLUMN_NAME='reschedule_count'),
  'SELECT 1',
  'ALTER TABLE registration ADD COLUMN reschedule_count INT NOT NULL DEFAULT 0 COMMENT ''已改期次数''');
PREPARE m21_stmt FROM @m21_sql; EXECUTE m21_stmt; DEALLOCATE PREPARE m21_stmt;
SET @m21_sql = IF(
  EXISTS(SELECT 1 FROM information_schema.STATISTICS WHERE TABLE_SCHEMA=DATABASE()
         AND TABLE_NAME='registration' AND INDEX_NAME='idx_registration_validity'),
  'SELECT 1',
  'ALTER TABLE registration ADD INDEX idx_registration_validity (doctor_id,visit_status,valid_until)');
PREPARE m21_stmt FROM @m21_sql; EXECUTE m21_stmt; DEALLOCATE PREPARE m21_stmt;

UPDATE registration r JOIN schedule s ON s.id=r.schedule_id
SET r.valid_until=COALESCE(r.valid_until,
    TIMESTAMP(DATE_ADD(s.work_date,INTERVAL 6 DAY),'23:59:59')),
    r.reschedule_count=COALESCE(r.reschedule_count,0)
WHERE r.valid_until IS NULL;

-- 自动失效不占后续号源。兼容脚本曾把状态改为 7、但尚未释放名额的中间状态。
UPDATE schedule s
JOIN (
  SELECT r.schedule_id, COUNT(*) release_count
  FROM registration r
  WHERE r.deleted=0 AND r.active_flag=1 AND (
      (r.visit_status=1 AND r.valid_until<NOW())
      OR (r.visit_status=7 AND r.cancel_reason='挂号已过期')
  )
  GROUP BY r.schedule_id
) x ON x.schedule_id=s.id
SET s.remain_num=LEAST(s.total_num,s.remain_num+x.release_count),
    s.status=CASE WHEN s.status=2 AND s.remain_num+x.release_count>0 THEN 1 ELSE s.status END,
    s.version=s.version+1,
    s.update_time=NOW();

UPDATE registration
SET visit_status=7, cancel_reason='挂号已过期'
WHERE visit_status=1 AND valid_until IS NOT NULL AND valid_until<NOW();

UPDATE registration
SET active_flag=NULL
WHERE visit_status=7 AND cancel_reason='挂号已过期' AND active_flag IS NOT NULL;

UPDATE charge c JOIN registration r ON r.id=c.reg_id
SET c.pay_status=4,c.update_time=NOW()
WHERE r.visit_status=7 AND r.cancel_reason='挂号已过期'
  AND c.reg_fee>0 AND c.pres_id IS NULL AND c.exam_order_id IS NULL
  AND c.pay_status=1 AND c.deleted=0;

INSERT INTO operation_audit_log(module_code,action_code,biz_type,biz_id,biz_no,operator_id,
                                operator_name,summary,before_data,after_data,create_time,deleted)
SELECT 'REGISTRATION','EXPIRE','REGISTRATION',r.id,r.reg_no,NULL,'系统',
       '挂号超过有效期自动失效','状态=待就诊','状态=已过期；号源名额已释放',NOW(),0
FROM registration r
WHERE r.visit_status=7 AND r.cancel_reason='挂号已过期'
  AND NOT EXISTS (SELECT 1 FROM operation_audit_log a
      WHERE a.deleted=0 AND a.module_code='REGISTRATION' AND a.action_code='EXPIRE'
        AND a.biz_type='REGISTRATION' AND a.biz_id=r.id);
