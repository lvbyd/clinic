USE clinic;
SET NAMES utf8mb4;

-- 迁移顺序（强制）：m16 → m19 → m20 → m21 → m22。
-- m21 本身依赖 m16/m19 的基础结构；应用运行后的爽约提醒还依赖 m20 创建的
-- notification.dedupe_key 与唯一索引。只跑 m21 时提醒会明确记录 ERROR 并跳过，
-- 但挂号、队列和患者页面仍可读取；修复方式是按顺序补跑 m20，再重跑 m21/m22。
-- m20 负责通用消息幂等键；m21 只使用 NO_SHOW_REMIND:<挂号ID> 作为固定键值。
-- 缺表/缺列（例如只对空库执行 m21）会直接报错，这是有意暴露迁移顺序错误。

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
      (r.visit_status=1 AND r.checkin_time IS NULL AND r.valid_until<NOW())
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
WHERE visit_status=1 AND checkin_time IS NULL AND valid_until IS NOT NULL AND valid_until<NOW();

UPDATE registration
SET active_flag=NULL
WHERE visit_status=7 AND cancel_reason='挂号已过期' AND active_flag IS NOT NULL;

UPDATE charge c JOIN registration r ON r.id=c.reg_id
SET c.pay_status=4,c.update_time=NOW()
WHERE r.visit_status=7 AND r.cancel_reason='挂号已过期'
  AND c.reg_fee>0 AND c.pres_id IS NULL AND c.exam_order_id IS NULL
  AND c.pay_status=1 AND c.deleted=0;

-- 存量已缴的过期挂号费：补一条退款流水并改收费单为已退款，与运行期失效退费对齐。
-- 固定幂等键保证脚本重复执行不会重复退款；若旧数据没有原始支付流水，仍生成对账退款记录。
INSERT IGNORE INTO payment_transaction
(txn_no,charge_id,patient_id,amount,channel,status,idempotency_key,operator_id,paid_time,
 refund_of_id,remark,create_time,deleted)
SELECT CONCAT('M21-RF-',c.id),c.id,c.patient_id,c.amount,
       COALESCE((SELECT pt.channel FROM payment_transaction pt
                 WHERE pt.charge_id=c.id AND pt.status=1 AND pt.refund_of_id IS NULL
                   AND pt.deleted=0 ORDER BY pt.id LIMIT 1),c.pay_type,1),
       3,CONCAT('m21-expired-registration-refund:',c.id),NULL,NOW(),
       (SELECT MIN(pt.id) FROM payment_transaction pt
        WHERE pt.charge_id=c.id AND pt.status=1 AND pt.refund_of_id IS NULL
          AND pt.deleted=0),
       '挂号已过期自动退回挂号费（m21存量对账）',NOW(),0
FROM charge c
JOIN registration r ON r.id=c.reg_id
WHERE r.visit_status=7 AND r.cancel_reason='挂号已过期'
  AND c.reg_fee>0 AND c.pres_id IS NULL AND c.exam_order_id IS NULL
  AND c.pay_status=2 AND c.deleted=0;

UPDATE payment_transaction original
JOIN payment_transaction refunded
  ON refunded.refund_of_id=original.id
 AND refunded.idempotency_key=CONCAT('m21-expired-registration-refund:',original.charge_id)
SET original.status=3
WHERE original.status=1 AND original.refund_of_id IS NULL;

UPDATE charge c
JOIN registration r ON r.id=c.reg_id
JOIN payment_transaction pt
  ON pt.charge_id=c.id
 AND pt.idempotency_key=CONCAT('m21-expired-registration-refund:',c.id)
SET c.pay_status=3,c.refund_time=COALESCE(c.refund_time,NOW()),
    c.refund_reason='挂号已过期',c.update_time=NOW()
WHERE r.visit_status=7 AND r.cancel_reason='挂号已过期'
  AND c.reg_fee>0 AND c.pres_id IS NULL AND c.exam_order_id IS NULL
  AND c.pay_status=2 AND c.deleted=0;

INSERT INTO operation_audit_log(module_code,action_code,biz_type,biz_id,biz_no,operator_id,
                                operator_name,summary,before_data,after_data,create_time,deleted)
SELECT 'REGISTRATION','EXPIRE','REGISTRATION',r.id,r.reg_no,NULL,'系统',
       '挂号超过有效期自动失效','状态=待就诊','状态=已过期；号源名额已释放',NOW(),0
FROM registration r
WHERE r.visit_status=7 AND r.cancel_reason='挂号已过期'
  AND NOT EXISTS (SELECT 1 FROM operation_audit_log a
      WHERE a.deleted=0 AND a.module_code='REGISTRATION' AND a.action_code='EXPIRE'
        AND a.biz_type='REGISTRATION' AND a.biz_id=r.id);
