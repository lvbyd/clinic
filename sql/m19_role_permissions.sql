USE clinic;
SET NAMES utf8mb4;

-- M19：管理员退出临床与收费业务，现场挂号独立为 registrar 角色。
-- 已执行 M11 的数据库由本迁移重新计算角色权限；重复执行不会累积旧权限。

INSERT IGNORE INTO sys_permission (perm_code, perm_name, perm_type)
VALUES ('patient:manage', '修改患者档案', 2);

INSERT IGNORE INTO sys_role (role_code, role_name, remark)
VALUES ('registrar', '挂号员', '现场挂号、签到与退号处理');

INSERT IGNORE INTO sys_user (username, password, real_name, phone, role_id, status, create_by, deleted)
SELECT 'registrar',
       '$2a$10$4l6AP/icorq1hAJepnecleA7EKafKDA9tGzGdhiQ427xjAogAmyYC',
       '挂号员', '13800000007', r.id, 1, 'm19', 0
FROM sys_role r WHERE r.role_code = 'registrar';

DELETE rp FROM sys_role_permission rp
JOIN sys_role r ON r.id = rp.role_id
WHERE r.role_code IN ('admin','doctor','pharmacist','cashier','examiner','registrar');

-- 管理员：只保留运营、资源、患者只读、报表、审计与系统管理。
INSERT IGNORE INTO sys_role_permission (role_id, permission_id, create_by)
SELECT r.id, p.id, 'm19' FROM sys_role r JOIN sys_permission p
WHERE r.role_code = 'admin' AND p.perm_code IN (
    'menu:dashboard','menu:registration','menu:schedule','menu:report','menu:audit',
    'menu:hospital','menu:department','menu:employee','menu:medicine','menu:patient','menu:system',
    'basic:view','basic:add','basic:edit','basic:delete',
    'schedule:view','schedule:add','schedule:edit','schedule:delete',
    'reg:view','report:view','audit:view','hospital:view','hospital:edit',
    'system:view','system:edit','record:view'
);

-- 医生：接诊、病历、检查申请。
INSERT IGNORE INTO sys_role_permission (role_id, permission_id, create_by)
SELECT r.id, p.id, 'm19' FROM sys_role r JOIN sys_permission p
WHERE r.role_code = 'doctor' AND p.perm_code IN (
    'menu:dashboard','menu:clinic','clinic:view','clinic:prescribe','reg:view','schedule:view',
    'record:view','record:edit','exam:view','exam:order','exam:report'
);

-- 药师：发药与库存。
INSERT IGNORE INTO sys_role_permission (role_id, permission_id, create_by)
SELECT r.id, p.id, 'm19' FROM sys_role r JOIN sys_permission p
WHERE r.role_code = 'pharmacist' AND p.perm_code IN (
    'menu:dashboard','menu:dispense','menu:stock','pharmacy:view','pharmacy:dispense',
    'stock:view','stock:edit','dispense:trace'
);

-- 收费员：只处理收费和退费。
INSERT IGNORE INTO sys_role_permission (role_id, permission_id, create_by)
SELECT r.id, p.id, 'm19' FROM sys_role r JOIN sys_permission p
WHERE r.role_code = 'cashier' AND p.perm_code IN (
    'menu:dashboard','menu:charge','charge:view','charge:add','charge:refund','payment:view'
);

-- 检验检查医生：只进入检查执行与报告。
INSERT IGNORE INTO sys_role_permission (role_id, permission_id, create_by)
SELECT r.id, p.id, 'm19' FROM sys_role r JOIN sys_permission p
WHERE r.role_code = 'examiner' AND p.perm_code IN (
    'menu:dashboard','menu:exam','exam:view','exam:execute','exam:report','record:view'
);

-- 挂号员：只处理现场挂号、签到查看与退号。
INSERT IGNORE INTO sys_role_permission (role_id, permission_id, create_by)
SELECT r.id, p.id, 'm19' FROM sys_role r JOIN sys_permission p
WHERE r.role_code = 'registrar' AND p.perm_code IN (
    'menu:dashboard','menu:registration','reg:view','reg:add','reg:cancel','schedule:view'
);
