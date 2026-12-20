USE clinic;
SET NAMES utf8mb4;

-- M24：现场挂号、签到与收费统一由 cashier（收费员）承担，不再保留独立 registrar 岗位。
-- 必须先于应用启动执行；本脚本可重复运行，并且不会修改用户密码。

SET @cashier_role=(SELECT id FROM sys_role WHERE role_code='cashier' LIMIT 1);
SET @registrar_role=(SELECT id FROM sys_role WHERE role_code='registrar' LIMIT 1);

-- 所有原挂号员用户都转为收费员，保留 username、密码、手机号和审计关联。
UPDATE sys_user
SET role_id=@cashier_role,update_time=NOW()
WHERE @cashier_role IS NOT NULL AND @registrar_role IS NOT NULL AND role_id=@registrar_role;

-- 独立“挂号员”演示账号不再作为可登录岗位；软删除避免历史上仍被审计或日志引用。
UPDATE sys_user
SET status=0,deleted=1,update_time=NOW()
WHERE username='registrar' AND role_id=@cashier_role;

-- 收费员获得原挂号员权限与菜单；保留原收费、退费权限。
INSERT IGNORE INTO sys_role_permission(role_id,permission_id,create_by)
SELECT r.id,p.id,'m24'
FROM sys_role r JOIN sys_permission p
WHERE @cashier_role IS NOT NULL AND r.id=@cashier_role
  AND p.perm_code IN (
      'menu:registration','menu:schedule','reg:view','reg:add','reg:cancel','schedule:view'
  );

-- 删除独立岗位权限和角色；m19 重跑时会短暂创建 registrar，随后仍由本迁移合并。
DELETE rp FROM sys_role_permission rp
JOIN sys_role r ON r.id=rp.role_id
WHERE r.role_code='registrar';

DELETE FROM sys_role WHERE role_code='registrar';

SET @cashier_role=NULL;
SET @registrar_role=NULL;
