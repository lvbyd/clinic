USE clinic;
SET NAMES utf8mb4;

-- m29：让全部在职临床医生拥有连续同号的登录账号 doctorN 与工号 DNNN。
-- 必须晚于 m28，可重复执行。
--
-- 排序口径：department.sort_no、职称从高到低、employee.id。
-- 只改现有账号 username 与医生工号 emp_no，不删除账号、不改变 user_id、密码、绑定关系或历史引用。
-- 新账号统一使用 123456 对应的现有 BCrypt 哈希。
-- 同时清理 m23 扩展医生未来 14 天内未被挂号引用的重复排班，避免工号重排后
-- 续期公式变化导致每人每天出现多个时段；所有已被挂号引用的排班都会保留。

-- 1. 角色与权限：角色缺失时由本脚本幂等创建；权限集合与 m19 的 doctor 角色一致。
INSERT INTO sys_role (role_code, role_name, remark)
SELECT 'doctor', '医生', '接诊与开方'
WHERE NOT EXISTS (SELECT 1 FROM sys_role WHERE role_code = 'doctor');

SET @doctor_role_id = (SELECT id FROM sys_role WHERE role_code = 'doctor' LIMIT 1);
SET @demo_password_hash = '$2a$10$4l6AP/icorq1hAJepnecleA7EKafKDA9tGzGdhiQ427xjAogAmyYC';

INSERT IGNORE INTO sys_role_permission (role_id, permission_id, create_by)
SELECT r.id, p.id, 'm29'
FROM sys_role r
JOIN sys_permission p ON p.perm_code IN (
    'menu:dashboard','menu:clinic','clinic:view','clinic:prescribe','reg:view','schedule:view',
    'record:view','record:edit','exam:view','exam:order','exam:report'
)
WHERE r.role_code = 'doctor';

-- 2. 为全部符合条件的医生生成唯一目标编号。
DROP TEMPORARY TABLE IF EXISTS m29_doctor_map;
CREATE TEMPORARY TABLE m29_doctor_map (
    target_no INT NOT NULL PRIMARY KEY,
    target_username VARCHAR(64) NOT NULL,
    target_emp_no VARCHAR(32) NOT NULL,
    employee_id BIGINT NOT NULL,
    employee_name VARCHAR(64) NOT NULL,
    employee_phone VARCHAR(20) DEFAULT NULL,
    dept_name VARCHAR(64) DEFAULT NULL,
    title VARCHAR(32) DEFAULT NULL,
    current_user_id BIGINT DEFAULT NULL,
    UNIQUE KEY uk_m29_target_username (target_username),
    UNIQUE KEY uk_m29_target_emp_no (target_emp_no),
    UNIQUE KEY uk_m29_employee (employee_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

INSERT INTO m29_doctor_map (
    target_no, target_username, target_emp_no, employee_id, employee_name, employee_phone, dept_name, title
)
SELECT
    ranked.target_no,
    CONCAT('doctor', ranked.target_no),
    CONCAT('D', LPAD(ranked.target_no, 3, '0')),
    ranked.employee_id,
    ranked.employee_name,
    ranked.employee_phone,
    ranked.dept_name,
    ranked.title
FROM (
    SELECT
        ROW_NUMBER() OVER (
            ORDER BY
                CASE WHEN d.deleted = 0 THEN COALESCE(d.sort_no, 2147483647) ELSE 2147483647 END,
                CASE e.title
                    WHEN '主任医师' THEN 1
                    WHEN '副主任医师' THEN 2
                    WHEN '主治医师' THEN 3
                    WHEN '住院医师' THEN 4
                    ELSE 9
                END,
                e.id
        ) AS target_no,
        e.id AS employee_id,
        e.name AS employee_name,
        e.phone AS employee_phone,
        d.dept_name,
        e.title
    FROM employee e
    LEFT JOIN department d ON d.id = e.dept_id AND d.deleted = 0
    WHERE e.emp_type = 1
      AND e.status = 1
      AND e.deleted = 0
) ranked;

DROP TEMPORARY TABLE IF EXISTS m29_target_emp_nos;
CREATE TEMPORARY TABLE m29_target_emp_nos (
    target_emp_no VARCHAR(32) NOT NULL PRIMARY KEY
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
INSERT INTO m29_target_emp_nos(target_emp_no)
SELECT target_emp_no FROM m29_doctor_map;

-- 只复用本人已绑定、未删除且角色为医生的现有账号；共享异常绑定不会误复用。
UPDATE m29_doctor_map m
JOIN employee e ON e.id = m.employee_id
JOIN sys_user u ON u.id = e.user_id
    AND u.deleted = 0
SET m.current_user_id = u.id
WHERE e.user_id IS NOT NULL
  AND (
      SELECT COUNT(*)
      FROM employee other
      WHERE other.user_id = e.user_id
        AND other.emp_type = 1
        AND other.status = 1
        AND other.deleted = 0
  ) = 1;

-- 3. 仅将需要换号的已有绑定账号移到唯一临时名，避免 doctorN 之间互换时撞唯一键。
UPDATE sys_user u
JOIN m29_doctor_map m ON m.current_user_id = u.id
SET u.username = CONCAT('__m29_tmp_', u.id)
WHERE u.username <> m.target_username;

-- 工号使用独立唯一键，同样先移到临时值，避免 D001..D041 之间互换时唯一键冲突。
UPDATE employee e
JOIN m29_doctor_map m ON m.employee_id = e.id
SET e.emp_no = CONCAT('__M29_EMP_', e.id)
WHERE e.emp_no <> m.target_emp_no;

-- 非本次在职医生的历史记录如恰好占用 D001..D041，先移出目标工号空间且保留记录。
UPDATE employee e
LEFT JOIN m29_doctor_map mapped ON mapped.employee_id = e.id
JOIN m29_target_emp_nos occupied ON occupied.target_emp_no = e.emp_no
SET e.emp_no = CONCAT('M29LEG', e.id)
WHERE mapped.employee_id IS NULL;

-- 非本次医生绑定的旧 doctor/doctorN 用户名（含历史残留）移出编号命名空间，账号本身保留。
UPDATE sys_user u
SET u.username = CONCAT('legacy_m29_', u.id)
WHERE (
    u.username = 'doctor'
    OR u.username REGEXP '^doctor[0-9]+$'
)
AND NOT EXISTS (
    SELECT 1
    FROM m29_doctor_map m
    WHERE m.current_user_id = u.id
      AND m.target_username = u.username
);

-- 4. 为尚无账号的医生创建新账号；已存在并复用的账号不修改 password。
INSERT INTO sys_user (
    username, password, real_name, phone, role_id, status, create_time, update_time, create_by, deleted
)
SELECT
    m.target_username,
    @demo_password_hash,
    m.employee_name,
    m.employee_phone,
    @doctor_role_id,
    1,
    NOW(),
    NOW(),
    'm29',
    0
FROM m29_doctor_map m
WHERE m.current_user_id IS NULL
  AND NOT EXISTS (
      SELECT 1 FROM sys_user u WHERE u.username = m.target_username
  );

UPDATE m29_doctor_map m
JOIN sys_user u ON u.username = m.target_username AND u.deleted = 0
SET m.current_user_id = u.id
WHERE m.current_user_id IS NULL;

-- 5. 临时名落回最终编号；已有且本来就正确的账号不会进入临时改名流程。
UPDATE sys_user u
JOIN m29_doctor_map m ON m.current_user_id = u.id
SET u.username = m.target_username
WHERE u.username = CONCAT('__m29_tmp_', u.id);

-- 6. 同步姓名、手机号和医生角色；不触碰 password。
UPDATE sys_user u
JOIN m29_doctor_map m ON m.current_user_id = u.id
SET u.real_name = m.employee_name,
    u.phone = m.employee_phone,
    u.role_id = @doctor_role_id,
    u.status = 1,
    u.update_time = NOW()
WHERE NOT (u.real_name <=> m.employee_name)
   OR NOT (u.phone <=> m.employee_phone)
   OR u.role_id <> @doctor_role_id
   OR u.status <> 1
   OR u.deleted <> 0;

-- 7. 将每位医生的工号与绑定账号同时对齐到目标编号。
UPDATE employee e
JOIN m29_doctor_map m ON m.employee_id = e.id
JOIN sys_user u ON u.id = m.current_user_id
SET e.user_id = u.id,
    e.emp_no = m.target_emp_no,
    e.update_time = NOW()
WHERE NOT (e.user_id <=> u.id)
   OR e.emp_no <> m.target_emp_no;

-- 8. m23 扩展医生每人每天保留 1 个轮转时段；有挂号引用时保留全部被引用排班，
-- 只删除多余且没有任何挂号引用的未来号源。m29 重排后按稳定的 create_by='m23'
-- 识别这批医生，不能继续依赖已经重排的 DNNN。
DROP TEMPORARY TABLE IF EXISTS m29_duplicate_schedule_ids;
CREATE TEMPORARY TABLE m29_duplicate_schedule_ids (
    schedule_id BIGINT NOT NULL PRIMARY KEY
) ENGINE=InnoDB;

INSERT INTO m29_duplicate_schedule_ids(schedule_id)
SELECT ranked.id
FROM (
    SELECT
        candidate.id,
        ROW_NUMBER() OVER (
            PARTITION BY candidate.doctor_id, candidate.work_date
            ORDER BY CASE WHEN candidate.reference_count > 0 THEN 0 ELSE 1 END,
                     candidate.id
        ) AS slot_rank,
        SUM(CASE WHEN candidate.reference_count > 0 THEN 1 ELSE 0 END)
            OVER (PARTITION BY candidate.doctor_id, candidate.work_date) AS referenced_slots
    FROM (
        SELECT
            s.id,
            s.doctor_id,
            s.work_date,
            (SELECT COUNT(*) FROM registration r WHERE r.schedule_id = s.id) AS reference_count
        FROM schedule s
        JOIN employee e ON e.id = s.doctor_id
        WHERE e.create_by = 'm23'
          AND e.emp_type = 1
          AND e.status = 1
          AND e.deleted = 0
          AND s.deleted = 0
          AND s.work_date BETWEEN CURDATE() AND DATE_ADD(CURDATE(), INTERVAL 13 DAY)
    ) candidate
) ranked
WHERE ranked.slot_rank > GREATEST(1, ranked.referenced_slots);

DELETE s
FROM schedule s
JOIN m29_duplicate_schedule_ids duplicate ON duplicate.schedule_id = s.id;
SET @m29_removed_schedule_slots = ROW_COUNT();
SELECT 'M29_SCHEDULE_CLEANUP' AS stage, @m29_removed_schedule_slots AS removed_slots;
DROP TEMPORARY TABLE IF EXISTS m29_duplicate_schedule_ids;

-- 9. 输出最终核对结果。正常结果应为 doctors=accounts=linked=41、unresolved=0、
-- emp_no_mismatch=0；重复执行时 removed_slots 应为 0。
SELECT
    'M29_DOCTOR_ACCOUNT_SUMMARY' AS stage,
    COUNT(*) AS doctors,
    COUNT(m.current_user_id) AS linked_accounts,
    COUNT(DISTINCT m.target_username) AS unique_usernames,
    COUNT(DISTINCT m.current_user_id) AS unique_accounts,
    SUM(CASE WHEN u.id IS NULL THEN 1 ELSE 0 END) AS unresolved,
    SUM(CASE WHEN e.emp_no <> m.target_emp_no THEN 1 ELSE 0 END) AS emp_no_mismatch,
    SUM(CASE WHEN NOT (u.real_name <=> m.employee_name) THEN 1 ELSE 0 END) AS name_mismatch,
    SUM(CASE WHEN NOT (u.phone <=> m.employee_phone) THEN 1 ELSE 0 END) AS phone_mismatch,
    SUM(CASE WHEN u.role_id <> @doctor_role_id THEN 1 ELSE 0 END) AS role_mismatch,
    SUM(CASE WHEN u.deleted <> 0 THEN 1 ELSE 0 END) AS deleted_accounts
FROM m29_doctor_map m
LEFT JOIN sys_user u ON u.id = m.current_user_id
LEFT JOIN employee e ON e.id = m.employee_id
WHERE e.emp_type = 1 AND e.status = 1 AND e.deleted = 0;

DROP TEMPORARY TABLE IF EXISTS m29_doctor_map;
DROP TEMPORARY TABLE IF EXISTS m29_target_emp_nos;
