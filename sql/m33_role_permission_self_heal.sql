USE clinic;
SET NAMES utf8mb4;

-- m33：角色权限一键自愈。必须晚于 m32。
-- 只修复从未人工调整过的角色。人工调整标记保存在角色级 sys_role.customized，
-- 因管理员把权限保存为空集也不会丢失标记；脚本不会删除任何额外授权。

SET @m33_role_sql = IF(
  EXISTS(SELECT 1 FROM information_schema.COLUMNS
         WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='sys_role'
           AND COLUMN_NAME='customized'),
  'SELECT 1',
  'ALTER TABLE sys_role ADD COLUMN customized TINYINT NOT NULL DEFAULT 0 COMMENT ''1=管理员人工调整过，迁移恢复时跳过'' AFTER remark');
PREPARE m33_stmt FROM @m33_role_sql;
EXECUTE m33_stmt;
DEALLOCATE PREPARE m33_stmt;

SET @m33_sql = IF(
  EXISTS(SELECT 1 FROM information_schema.COLUMNS
         WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='sys_role_permission'
           AND COLUMN_NAME='customized'),
  'SELECT 1',
  'ALTER TABLE sys_role_permission ADD COLUMN customized TINYINT NOT NULL DEFAULT 0 COMMENT ''1=管理员人工调整过，迁移恢复时跳过'' AFTER create_by');
PREPARE m33_stmt FROM @m33_sql;
EXECUTE m33_stmt;
DEALLOCATE PREPARE m33_stmt;

-- 现有系统管理页保存过的关联使用 system:<userId> 标记，统一迁移为 customized=1。
UPDATE sys_role_permission
SET customized=1
WHERE create_by LIKE 'system:%' AND customized=0;

UPDATE sys_role r
SET r.customized=1
WHERE EXISTS (
    SELECT 1 FROM sys_role_permission rp
    WHERE rp.role_id=r.id AND rp.customized=1
);

DROP TEMPORARY TABLE IF EXISTS m33_role_permission_seed;
CREATE TEMPORARY TABLE m33_role_permission_seed (
    role_code VARCHAR(64) NOT NULL,
    perm_code VARCHAR(64) NOT NULL,
    PRIMARY KEY (role_code, perm_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

INSERT INTO m33_role_permission_seed(role_code,perm_code) VALUES
('admin','menu:dashboard'),('admin','menu:registration'),('admin','menu:schedule'),
('admin','menu:report'),('admin','menu:audit'),('admin','menu:hospital'),
('admin','menu:department'),('admin','menu:employee'),('admin','menu:medicine'),
('admin','menu:patient'),('admin','menu:system'),
('admin','basic:view'),('admin','basic:add'),('admin','basic:edit'),('admin','basic:delete'),
('admin','schedule:view'),('admin','schedule:add'),('admin','schedule:edit'),('admin','schedule:delete'),
('admin','reg:view'),('admin','report:view'),('admin','audit:view'),
('admin','hospital:view'),('admin','hospital:edit'),('admin','system:view'),
('admin','system:edit'),('admin','system:user:add'),('admin','record:view'),

('doctor','menu:dashboard'),('doctor','menu:clinic'),('doctor','clinic:view'),
('doctor','clinic:prescribe'),('doctor','reg:view'),('doctor','schedule:view'),
('doctor','record:view'),('doctor','record:edit'),('doctor','exam:view'),
('doctor','exam:order'),('doctor','exam:report'),

('pharmacist','menu:dashboard'),('pharmacist','menu:dispense'),('pharmacist','menu:stock'),
('pharmacist','pharmacy:view'),('pharmacist','pharmacy:dispense'),('pharmacist','stock:view'),
('pharmacist','stock:edit'),('pharmacist','dispense:trace'),

('cashier','menu:dashboard'),('cashier','menu:registration'),('cashier','menu:schedule'),
('cashier','menu:charge'),('cashier','charge:view'),('cashier','charge:add'),
('cashier','charge:refund'),('cashier','payment:view'),('cashier','reg:view'),
('cashier','reg:add'),('cashier','reg:cancel'),('cashier','schedule:view'),

('examiner','menu:dashboard'),('examiner','menu:exam'),('examiner','exam:view'),
('examiner','exam:execute'),('examiner','exam:report'),('examiner','record:view'),

('patient','menu:patient-home'),('patient','menu:patient-booking'),
('patient','menu:patient-appointments'),('patient','menu:patient-prescriptions'),
('patient','menu:patient-slips'),('patient','menu:patient-exams'),
('patient','menu:patient-records'),('patient','menu:patient-hospital'),
('patient','menu:patient-profile'),('patient','patient:self');

-- 角色和权限定义本身也可能被误删；先用种子幂等补回定义，再修复关联。
INSERT IGNORE INTO sys_role(role_code,role_name,remark) VALUES
('admin','系统管理员','系统配置、资源与运营管理'),
('doctor','医生','接诊、病历、检查申请与处方'),
('pharmacist','药师','发药、库存与效期管理'),
('cashier','收费员','收费、退费与支付记录'),
('examiner','检验检查医生','检查执行与报告'),
('patient','患者','患者自助服务');

INSERT IGNORE INTO sys_permission
(perm_code,perm_name,perm_type,status,create_by,deleted)
SELECT DISTINCT s.perm_code,s.perm_code,
       CASE WHEN s.perm_code LIKE 'menu:%' THEN 1 ELSE 2 END,
       1,'m33',0
FROM m33_role_permission_seed s;

UPDATE sys_permission p
JOIN m33_role_permission_seed s ON s.perm_code=p.perm_code
SET p.deleted=0,p.status=1,p.update_time=NOW()
WHERE p.deleted=1;

SET @m33_before = (SELECT COUNT(*) FROM sys_role_permission WHERE deleted=0);

-- 唯一键包含逻辑删除行。先恢复从未人工调整过的默认关联，避免 INSERT IGNORE
-- 被 deleted=1 的旧行挡住；sys_role.customized=1 的角色整组跳过。
UPDATE sys_role_permission rp
JOIN sys_role r ON r.id=rp.role_id
JOIN m33_role_permission_seed s ON s.role_code=r.role_code
JOIN sys_permission p ON p.id=rp.permission_id AND p.perm_code=s.perm_code AND p.deleted=0
SET rp.deleted=0,rp.customized=0,rp.create_by='m33',rp.update_time=NOW()
WHERE rp.deleted=1
  AND r.customized=0;
SET @m33_restored = (SELECT COUNT(*) FROM sys_role_permission WHERE deleted=0) - @m33_before;

INSERT INTO sys_role_permission(role_id, permission_id, create_by, customized, deleted)
SELECT r.id, p.id, 'm33', 0, 0
FROM m33_role_permission_seed s
JOIN sys_role r ON r.role_code=s.role_code
JOIN sys_permission p ON p.perm_code=s.perm_code AND p.deleted=0
WHERE r.customized=0
AND NOT EXISTS (
    SELECT 1
    FROM sys_role_permission existing
    WHERE existing.role_id=r.id
      AND existing.permission_id=p.id
);

SET @m33_after = (SELECT COUNT(*) FROM sys_role_permission WHERE deleted=0);
SET @m33_inserted = @m33_after - @m33_before - @m33_restored;

INSERT INTO operation_audit_log
(module_code,action_code,biz_type,biz_id,biz_no,operator_id,operator_name,
 summary,before_data,after_data,create_time,deleted)
SELECT 'SYSTEM','M33_ROLE_PERMISSION_REPAIR','MIGRATION',NULL,'m33',NULL,'系统',
       CONCAT('角色权限自愈补齐 ',@m33_inserted,' 条，恢复 ',@m33_restored,' 条；已人工调整角色未覆盖'),
       CONCAT('修复前有效关联 ',@m33_before,' 条'),
       CONCAT('修复后有效关联 ',@m33_after,' 条；本次仅补缺，不删除额外授权'),NOW(),0
WHERE @m33_inserted + @m33_restored > 0;

SELECT 'M33_ROLE_PERMISSION_REPAIR' AS stage,
       @m33_before AS before_count,
       @m33_inserted AS inserted_count,
       @m33_restored AS restored_count,
       @m33_after AS after_count,
       (SELECT COUNT(*) FROM sys_role WHERE customized=1) AS customized_roles;

DROP TEMPORARY TABLE IF EXISTS m33_role_permission_seed;
