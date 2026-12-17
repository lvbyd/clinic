USE clinic;
SET NAMES utf8mb4;

-- 2.3 版 P0-2：修复已有库中演示账号没有关联 employee 的情况。
-- 只填充 employee.user_id IS NULL 的记录；已经绑定的数据不会被覆盖或重复绑定。

SET @doctor_user = (SELECT id FROM sys_user WHERE username='doctor' AND deleted=0 LIMIT 1);
SET @doctor_employee = (
    SELECT e.id
    FROM employee e JOIN department d ON d.id=e.dept_id
    WHERE e.emp_type=1 AND e.user_id IS NULL AND e.deleted=0 AND e.status=1 AND d.deleted=0
      AND @doctor_user IS NOT NULL
      AND NOT EXISTS (SELECT 1 FROM employee bound
                      WHERE bound.user_id=@doctor_user AND bound.emp_type=1 AND bound.deleted=0)
    ORDER BY CASE d.dept_code WHEN 'QK' THEN 0 WHEN 'NK' THEN 1 ELSE 2 END,e.id
    LIMIT 1
);
UPDATE employee
SET user_id=@doctor_user
WHERE id=@doctor_employee AND user_id IS NULL;

SET @pharmacist_user = (SELECT id FROM sys_user WHERE username='pharmacist' AND deleted=0 LIMIT 1);
SET @pharmacist_employee = (
    SELECT e.id FROM employee e
    WHERE e.emp_type=2 AND e.user_id IS NULL AND e.deleted=0 AND e.status=1
      AND @pharmacist_user IS NOT NULL
      AND NOT EXISTS (SELECT 1 FROM employee bound
                      WHERE bound.user_id=@pharmacist_user AND bound.emp_type=2 AND bound.deleted=0)
    ORDER BY e.id LIMIT 1
);
UPDATE employee
SET user_id=@pharmacist_user
WHERE id=@pharmacist_employee AND user_id IS NULL;

SET @cashier_user = (SELECT id FROM sys_user WHERE username='cashier' AND deleted=0 LIMIT 1);
SET @cashier_employee = (
    SELECT e.id FROM employee e
    WHERE e.emp_type=3 AND e.user_id IS NULL AND e.deleted=0 AND e.status=1
      AND @cashier_user IS NOT NULL
      AND NOT EXISTS (SELECT 1 FROM employee bound
                      WHERE bound.user_id=@cashier_user AND bound.emp_type=3 AND bound.deleted=0)
    ORDER BY e.id LIMIT 1
);
UPDATE employee
SET user_id=@cashier_user
WHERE id=@cashier_employee AND user_id IS NULL;

SET @examiner_user = (SELECT id FROM sys_user WHERE username='examiner' AND deleted=0 LIMIT 1);
SET @examiner_employee = (
    SELECT e.id FROM employee e
    WHERE e.emp_type=4 AND e.user_id IS NULL AND e.deleted=0 AND e.status=1
      AND @examiner_user IS NOT NULL
      AND NOT EXISTS (SELECT 1 FROM employee bound
                      WHERE bound.user_id=@examiner_user AND bound.emp_type=4 AND bound.deleted=0)
    ORDER BY e.id LIMIT 1
);
UPDATE employee
SET user_id=@examiner_user
WHERE id=@examiner_employee AND user_id IS NULL;
