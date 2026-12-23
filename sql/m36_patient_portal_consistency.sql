USE clinic;
SET NAMES utf8mb4;

-- m36 必须晚于 m35，可重复执行。登录手机号跟随患者手机号账号，就诊人联系方式单独保留。
DROP TEMPORARY TABLE IF EXISTS m36_login_phones;
CREATE TEMPORARY TABLE m36_login_phones AS
SELECT u.id,u.username
FROM sys_user u JOIN sys_role r ON r.id=u.role_id
WHERE r.role_code='patient' AND u.username REGEXP '^1[0-9]{10}$';

-- 先解除旧手机号快照占用，避免互换账号号码时触发唯一键冲突。
UPDATE sys_user u JOIN m36_login_phones p ON p.username=u.phone
SET u.phone=NULL
WHERE u.id<>p.id;
UPDATE sys_user u JOIN m36_login_phones p ON p.id=u.id
SET u.phone=NULL
WHERE NOT (u.phone <=> p.username);
UPDATE sys_user u JOIN m36_login_phones p ON p.id=u.id
SET u.phone=p.username,u.update_time=NOW()
WHERE NOT (u.phone <=> p.username);
DROP TEMPORARY TABLE m36_login_phones;

-- m24 已合并挂号员岗位。补齐旧环境遗留的悬空角色引用，保留账号停用/删除状态。
UPDATE sys_user u
JOIN sys_role cashier ON cashier.role_code='cashier'
LEFT JOIN sys_role current_role ON current_role.id=u.role_id
SET u.role_id=cashier.id,u.update_time=NOW()
WHERE u.username='registrar' AND current_role.id IS NULL;

UPDATE notification
SET link_path='/patient/profile'
WHERE link_path='/patient/card';
