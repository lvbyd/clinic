USE clinic;
SET NAMES utf8mb4;

SET @col := (SELECT COUNT(*) FROM information_schema.columns
             WHERE table_schema = 'clinic' AND table_name = 'patient' AND column_name = 'user_id');
SET @sql := IF(@col = 0,
               'ALTER TABLE patient ADD COLUMN user_id BIGINT NULL COMMENT ''关联登录账号'' AFTER allergy_history',
               'SELECT 1');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

INSERT INTO sys_role (role_code, role_name, remark)
SELECT 'patient', '患者', '患者自助端'
WHERE NOT EXISTS (SELECT 1 FROM sys_role WHERE role_code = 'patient');

SET @col2 := (SELECT COUNT(*) FROM information_schema.columns
              WHERE table_schema = 'clinic' AND table_name = 'charge' AND column_name = 'channel');
SET @sql2 := IF(@col2 = 0,
                'ALTER TABLE charge ADD COLUMN channel TINYINT NOT NULL DEFAULT 1 COMMENT ''1窗口 2自助'' AFTER pay_type',
                'SELECT 1');
PREPARE stmt2 FROM @sql2;
EXECUTE stmt2;
DEALLOCATE PREPARE stmt2;
