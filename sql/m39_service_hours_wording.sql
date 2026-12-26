USE clinic;
SET NAMES utf8mb4;

-- 去除门户服务时间中的括号演示说明，仅替换历史默认文案，保留后台已维护内容。
UPDATE hospital_info
SET service_hours = '周一至周日 00:00-24:00 全天开放',
    update_time = NOW()
WHERE id = 1
  AND deleted = 0
  AND service_hours = '周一至周日 00:00-24:00 全天开放（演示系统全天可挂号）';
