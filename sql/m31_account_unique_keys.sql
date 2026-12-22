USE clinic;
SET NAMES utf8mb4;

-- m31：账号唯一键兜底（手机号、职工绑定 user_id）。
-- 必须晚于 m30_schedule_allday，可重复执行。
--
-- 1. 修正历史演示账号共用手机号的问题，并清理重复非空手机号（未删除优先、ID 最小保留）。
-- 2. 清理重复的 employee.user_id，避免并发建号重复绑定同一职工。
-- 3. 幂等添加 sys_user.phone、employee.user_id 唯一索引，供并发建号唯一键兜底。

UPDATE sys_user
SET phone = NULL, update_time = NOW()
WHERE phone = '';

UPDATE sys_user u
LEFT JOIN (SELECT id FROM sys_user WHERE phone = '13800000004') occupied ON occupied.id IS NOT NULL
SET u.phone = '13800000004', u.update_time = NOW()
WHERE u.username = 'pharmacist'
  AND u.phone = '13800000000'
  AND occupied.id IS NULL;

UPDATE sys_user u
LEFT JOIN (SELECT id FROM sys_user WHERE phone = '13800000005') occupied ON occupied.id IS NOT NULL
SET u.phone = '13800000005', u.update_time = NOW()
WHERE u.username = 'cashier'
  AND u.phone = '13800000000'
  AND occupied.id IS NULL;

UPDATE sys_user u
JOIN (
    SELECT id FROM (
        SELECT id, ROW_NUMBER() OVER (PARTITION BY phone ORDER BY deleted ASC, id ASC) rn
        FROM sys_user
        WHERE phone IS NOT NULL AND phone <> ''
    ) ranked
    WHERE ranked.rn > 1
) duplicate_phone ON duplicate_phone.id = u.id
SET u.phone = NULL, u.update_time = NOW();

UPDATE employee e
JOIN (
    SELECT id FROM (
        SELECT id, ROW_NUMBER() OVER (PARTITION BY user_id ORDER BY deleted ASC, status DESC, id ASC) rn
        FROM employee
        WHERE user_id IS NOT NULL
    ) ranked
    WHERE ranked.rn > 1
) duplicate_binding ON duplicate_binding.id = e.id
SET e.user_id = NULL, e.update_time = NOW();

SET @m31_sql = IF(
  EXISTS(SELECT 1 FROM information_schema.STATISTICS WHERE TABLE_SCHEMA=DATABASE()
         AND TABLE_NAME='sys_user' AND INDEX_NAME='uk_sys_user_phone'),
  'SELECT 1',
  'ALTER TABLE sys_user ADD UNIQUE INDEX uk_sys_user_phone (phone)');
PREPARE m31_stmt FROM @m31_sql; EXECUTE m31_stmt; DEALLOCATE PREPARE m31_stmt;

SET @m31_sql = IF(
  EXISTS(SELECT 1 FROM information_schema.STATISTICS WHERE TABLE_SCHEMA=DATABASE()
         AND TABLE_NAME='employee' AND INDEX_NAME='uk_employee_user_id'),
  'SELECT 1',
  'ALTER TABLE employee ADD UNIQUE INDEX uk_employee_user_id (user_id)');
PREPARE m31_stmt FROM @m31_sql; EXECUTE m31_stmt; DEALLOCATE PREPARE m31_stmt;

INSERT INTO operation_audit_log
(module_code, action_code, biz_type, biz_id, biz_no, operator_id, operator_name,
 summary, before_data, after_data, create_time, deleted)
SELECT 'SYSTEM', 'M31_ACCOUNT_UNIQUE_KEYS', 'MIGRATION', NULL, 'm31', NULL, '系统',
       '为账号手机号与职工绑定 user_id 增加唯一键兜底',
       '手机号与 employee.user_id 仅普通索引，并发建号可能重复',
       'uk_sys_user_phone 与 uk_employee_user_id 已生效；重复数据已清理', NOW(), 0
FROM DUAL
WHERE NOT EXISTS (
    SELECT 1 FROM operation_audit_log a
    WHERE a.deleted = 0 AND a.module_code = 'SYSTEM'
      AND a.action_code = 'M31_ACCOUNT_UNIQUE_KEYS' AND a.biz_no = 'm31'
);
