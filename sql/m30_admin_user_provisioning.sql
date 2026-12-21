USE clinic;
SET NAMES utf8mb4;

-- m30：管理员建号与职工绑定。
-- 必须晚于 m29，可重复执行。
--
-- 1. sys_user.must_change_password：管理员创建的账号首次登录必须改密；
--    种子与历史账号保持 0，不受影响。
-- 2. 新增 system:user:add 权限点并只授予 admin 角色；管理员依旧没有临床、收费、发药权限。

SET @m30_sql = IF(
  EXISTS(SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE()
         AND TABLE_NAME='sys_user' AND COLUMN_NAME='must_change_password'),
  'SELECT 1',
  'ALTER TABLE sys_user ADD COLUMN must_change_password TINYINT NOT NULL DEFAULT 0 COMMENT ''1=首次登录必须修改密码''');
PREPARE m30_stmt FROM @m30_sql; EXECUTE m30_stmt; DEALLOCATE PREPARE m30_stmt;

SET @m30_sql = IF(
  EXISTS(SELECT 1 FROM information_schema.STATISTICS WHERE TABLE_SCHEMA=DATABASE()
         AND TABLE_NAME='sys_user' AND INDEX_NAME='idx_sys_user_phone'),
  'SELECT 1',
  'ALTER TABLE sys_user ADD INDEX idx_sys_user_phone (phone)');
PREPARE m30_stmt FROM @m30_sql; EXECUTE m30_stmt; DEALLOCATE PREPARE m30_stmt;

INSERT IGNORE INTO sys_permission (perm_code, perm_name, perm_type)
VALUES ('system:user:add', '创建用户账号', 2);

INSERT IGNORE INTO sys_role_permission (role_id, permission_id, create_by)
SELECT r.id, p.id, 'm30'
FROM sys_role r JOIN sys_permission p ON p.perm_code = 'system:user:add'
WHERE r.role_code = 'admin';

INSERT INTO operation_audit_log
(module_code,action_code,biz_type,biz_id,biz_no,operator_id,operator_name,
 summary,before_data,after_data,create_time,deleted)
SELECT 'SYSTEM','M30_USER_PROVISIONING','MIGRATION',NULL,'m30',NULL,'系统',
       '启用管理员建号与职工绑定','无 system:user:add 权限','已授予 admin 角色 system:user:add',NOW(),0
FROM DUAL
WHERE NOT EXISTS (
    SELECT 1 FROM operation_audit_log a
    WHERE a.deleted=0 AND a.module_code='SYSTEM'
      AND a.action_code='M30_USER_PROVISIONING' AND a.biz_no='m30'
);
