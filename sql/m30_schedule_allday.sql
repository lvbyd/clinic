USE clinic;
SET NAMES utf8mb4;

-- m30：排班号源改为全天 24 个整点时段（00:00-01:00 … 23:00-24:00）。
-- 必须晚于 m29，可重复执行。
--
-- 1. 为未来 14 天（含今天剩余时段）补齐缺失的全天时段号源；已有号源与已挂号记录不动。
-- 2. 今天已经结束的时段不补（避免挂到过期时段），当前小时时段照常补齐。
-- 3. 号源数与挂号费沿用现有规则：m23 扩展医生按职称固定，其余医生优先沿用
--    该医生同槽位最近一次排班，其次沿用该医生最近一次排班，都没有时按职称取默认值。
-- 4. 门户医院信息与「门诊时间说明」等公告文案同步改为全天可挂号，幂等更新不重复发文。

DROP TEMPORARY TABLE IF EXISTS m30_slots;
CREATE TEMPORARY TABLE m30_slots (
    time_slot  VARCHAR(16) NOT NULL PRIMARY KEY,
    end_minute INT         NOT NULL
) ENGINE = Memory;

INSERT INTO m30_slots (time_slot, end_minute) VALUES
    ('00:00-01:00', 60),  ('01:00-02:00', 120), ('02:00-03:00', 180),
    ('03:00-04:00', 240), ('04:00-05:00', 300), ('05:00-06:00', 360),
    ('06:00-07:00', 420), ('07:00-08:00', 480), ('08:00-09:00', 540),
    ('09:00-10:00', 600), ('10:00-11:00', 660), ('11:00-12:00', 720),
    ('12:00-13:00', 780), ('13:00-14:00', 840), ('14:00-15:00', 900),
    ('15:00-16:00', 960), ('16:00-17:00', 1020), ('17:00-18:00', 1080),
    ('18:00-19:00', 1140), ('19:00-20:00', 1200), ('20:00-21:00', 1260),
    ('21:00-22:00', 1320), ('22:00-23:00', 1380), ('23:00-24:00', 1440);

DROP TEMPORARY TABLE IF EXISTS m30_dates;
CREATE TEMPORARY TABLE m30_dates (
    work_date DATE NOT NULL PRIMARY KEY
) ENGINE = Memory;

INSERT INTO m30_dates (work_date)
SELECT DATE_ADD(CURDATE(), INTERVAL n DAY)
FROM (
    SELECT 0 n UNION ALL SELECT 1 UNION ALL SELECT 2 UNION ALL SELECT 3
    UNION ALL SELECT 4 UNION ALL SELECT 5 UNION ALL SELECT 6 UNION ALL SELECT 7
    UNION ALL SELECT 8 UNION ALL SELECT 9 UNION ALL SELECT 10 UNION ALL SELECT 11
    UNION ALL SELECT 12 UNION ALL SELECT 13
) days;

DROP TEMPORARY TABLE IF EXISTS m30_slot_template;
CREATE TEMPORARY TABLE m30_slot_template (
    doctor_id BIGINT         NOT NULL,
    time_slot VARCHAR(16)    NOT NULL,
    total_num INT            NOT NULL,
    reg_fee   DECIMAL(10, 2) NOT NULL,
    PRIMARY KEY (doctor_id, time_slot)
) ENGINE = Memory;

INSERT INTO m30_slot_template (doctor_id, time_slot, total_num, reg_fee)
SELECT doctor_id, time_slot, total_num, reg_fee
FROM (
    SELECT s.doctor_id, s.time_slot, s.total_num, s.reg_fee,
           ROW_NUMBER() OVER (PARTITION BY s.doctor_id, s.time_slot ORDER BY s.id DESC) rn
    FROM schedule s
    WHERE s.deleted = 0
) ranked
WHERE ranked.rn = 1;

DROP TEMPORARY TABLE IF EXISTS m30_doctor_latest;
CREATE TEMPORARY TABLE m30_doctor_latest (
    doctor_id BIGINT         NOT NULL PRIMARY KEY,
    total_num INT            NOT NULL,
    reg_fee   DECIMAL(10, 2) NOT NULL
) ENGINE = Memory;

INSERT INTO m30_doctor_latest (doctor_id, total_num, reg_fee)
SELECT doctor_id, total_num, reg_fee
FROM (
    SELECT s.doctor_id, s.total_num, s.reg_fee,
           ROW_NUMBER() OVER (PARTITION BY s.doctor_id ORDER BY s.id DESC) rn
    FROM schedule s
    WHERE s.deleted = 0
) ranked
WHERE ranked.rn = 1;

INSERT IGNORE INTO schedule (
    doctor_id, dept_id, work_date, time_slot, total_num, remain_num, reg_fee,
    version, status, create_time, update_time, create_by, deleted
)
SELECT
    e.id,
    e.dept_id,
    d.work_date,
    slots.time_slot,
    CASE
        WHEN e.create_by = 'm23' THEN CASE WHEN e.title IN ('主任医师', '副主任医师') THEN 12 ELSE 10 END
        WHEN tpl.total_num IS NOT NULL AND tpl.total_num > 0 THEN tpl.total_num
        WHEN latest.total_num IS NOT NULL AND latest.total_num > 0 THEN latest.total_num
        ELSE CASE WHEN e.title IN ('主任医师', '副主任医师') THEN 12 ELSE 10 END
    END,
    CASE
        WHEN e.create_by = 'm23' THEN CASE WHEN e.title IN ('主任医师', '副主任医师') THEN 12 ELSE 10 END
        WHEN tpl.total_num IS NOT NULL AND tpl.total_num > 0 THEN tpl.total_num
        WHEN latest.total_num IS NOT NULL AND latest.total_num > 0 THEN latest.total_num
        ELSE CASE WHEN e.title IN ('主任医师', '副主任医师') THEN 12 ELSE 10 END
    END,
    CASE
        WHEN e.create_by = 'm23' THEN CASE e.title WHEN '主任医师' THEN 20.00
                                                   WHEN '副主任医师' THEN 15.00 ELSE 10.00 END
        WHEN tpl.reg_fee IS NOT NULL THEN tpl.reg_fee
        WHEN latest.reg_fee IS NOT NULL THEN latest.reg_fee
        ELSE CASE e.title WHEN '主任医师' THEN 20.00
                          WHEN '副主任医师' THEN 15.00 ELSE 10.00 END
    END,
    0, 1, NOW(), NOW(), 'm30', 0
FROM employee e
CROSS JOIN m30_dates d
CROSS JOIN m30_slots slots
LEFT JOIN m30_slot_template tpl
       ON tpl.doctor_id = e.id
      AND tpl.time_slot COLLATE utf8mb4_general_ci = slots.time_slot COLLATE utf8mb4_general_ci
LEFT JOIN m30_doctor_latest latest
       ON latest.doctor_id = e.id
WHERE e.emp_type = 1
  AND e.status = 1
  AND e.deleted = 0
  AND NOT (d.work_date = CURDATE()
           AND slots.end_minute <= HOUR(NOW()) * 60 + MINUTE(NOW()))
  AND NOT EXISTS (
        SELECT 1 FROM schedule x
        WHERE x.doctor_id = e.id
          AND x.work_date = d.work_date
          AND x.time_slot COLLATE utf8mb4_general_ci = slots.time_slot COLLATE utf8mb4_general_ci
          AND x.deleted = 0
  );

SET @m30_created_slots = ROW_COUNT();
SELECT 'M30_SCHEDULE_ALLDAY' AS stage, @m30_created_slots AS created_slots;

-- 文案同步：医院基础信息改为全天开放（仅在内容不同于目标值时更新，重复执行不改 update_time）。
UPDATE hospital_info
SET service_hours = '周一至周日 00:00-24:00 全天开放（演示系统全天可挂号）',
    registration_hours = '挂号与缴费时间：全天 00:00-24:00',
    update_time = NOW()
WHERE deleted = 0
  AND (service_hours LIKE '%08:00%' OR service_hours IS NULL
       OR registration_hours LIKE '%08:00%' OR registration_hours IS NULL)
  AND (NOT (service_hours <=> '周一至周日 00:00-24:00 全天开放（演示系统全天可挂号）')
       OR NOT (registration_hours <=> '挂号与缴费时间：全天 00:00-24:00'));

-- 门户公告「门诊服务时间提示」同步为全天可挂号，不新增文章。
UPDATE hospital_announcement
SET summary = '门诊与挂号缴费全天开放，节假日安排以最新通知为准。',
    content = '中心普通门诊与挂号缴费服务时间原则上为周一至周日 00:00-24:00 全天开放，线上号源按 1 小时一个时段提供，夜间时段同样可以挂号、缴费、签到与接诊。法定节假日、系统维护或临时调整期间，服务时间可能发生变化，请以医院最新公告为准。',
    update_time = NOW()
WHERE deleted = 0 AND notice_code = 'NOTICE-002'
  AND (NOT (summary <=> '门诊与挂号缴费全天开放，节假日安排以最新通知为准。')
       OR NOT (content <=> '中心普通门诊与挂号缴费服务时间原则上为周一至周日 00:00-24:00 全天开放，线上号源按 1 小时一个时段提供，夜间时段同样可以挂号、缴费、签到与接诊。法定节假日、系统维护或临时调整期间，服务时间可能发生变化，请以医院最新公告为准。'));

-- 服务动态种子《门诊时间说明》同步修订，保持唯一置顶，不重复发文。
UPDATE hospital_announcement
SET category = '门诊公告',
    summary = '周一至周日 00:00–24:00 全天开诊，挂号缴费全天可办。',
    content = '本中心门诊时间为周一至周日 00:00–24:00 全天开放，挂号与缴费服务时间同为全天；线上号源按 1 小时一个时段提供，从 00:00-01:00 到 23:00-24:00 共 24 个时段，夜间时段挂号缴费后同样可以签到与接诊。挂号缴费成功后 7 天内有效。急症请直接到全科诊室或拨打 120。节假日排班以门诊公告最新通知为准。',
    is_top = 1,
    publish_status = 2,
    expire_time = NULL,
    update_time = NOW()
WHERE deleted = 0 AND (notice_code = 'ANN-HOURS' OR title = '门诊时间说明')
  AND (NOT (category <=> '门诊公告')
       OR NOT (summary <=> '周一至周日 00:00–24:00 全天开诊，挂号缴费全天可办。')
       OR NOT (content <=> '本中心门诊时间为周一至周日 00:00–24:00 全天开放，挂号与缴费服务时间同为全天；线上号源按 1 小时一个时段提供，从 00:00-01:00 到 23:00-24:00 共 24 个时段，夜间时段挂号缴费后同样可以签到与接诊。挂号缴费成功后 7 天内有效。急症请直接到全科诊室或拨打 120。节假日排班以门诊公告最新通知为准。')
       OR is_top <> 1 OR publish_status <> 2 OR expire_time IS NOT NULL);

UPDATE hospital_announcement
SET is_top = 0, update_time = NOW()
WHERE deleted = 0 AND notice_code <> 'ANN-HOURS' AND is_top = 1;

INSERT INTO operation_audit_log
(module_code, action_code, biz_type, biz_id, biz_no, operator_id, operator_name,
 summary, before_data, after_data, create_time, deleted)
SELECT 'SCHEDULE', 'M30_SCHEDULE_ALLDAY', 'MIGRATION', NULL, 'm30', NULL, '系统',
       '排班号源改为全天 24 个整点时段并同步门诊时间文案',
       '每天仅 08:00-11:00、14:00-17:00 六个时段',
       '每天 00:00-24:00 共 24 个时段；今天已结束时段不补', NOW(), 0
FROM DUAL
WHERE NOT EXISTS (
    SELECT 1 FROM operation_audit_log a
    WHERE a.action_code = 'M30_SCHEDULE_ALLDAY' AND a.deleted = 0
);

DROP TEMPORARY TABLE IF EXISTS m30_slots;
DROP TEMPORARY TABLE IF EXISTS m30_dates;
DROP TEMPORARY TABLE IF EXISTS m30_slot_template;
DROP TEMPORARY TABLE IF EXISTS m30_doctor_latest;
