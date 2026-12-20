USE clinic;
SET NAMES utf8mb4;

DELIMITER $$
DROP PROCEDURE IF EXISTS m20_add_column $$
CREATE PROCEDURE m20_add_column(IN p_table VARCHAR(64), IN p_column VARCHAR(64), IN p_ddl TEXT)
BEGIN
    IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS
                   WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME=p_table AND COLUMN_NAME=p_column) THEN
        SET @m20_sql=p_ddl; PREPARE m20_stmt FROM @m20_sql; EXECUTE m20_stmt; DEALLOCATE PREPARE m20_stmt;
    END IF;
END $$
DROP PROCEDURE IF EXISTS m20_drop_index $$
CREATE PROCEDURE m20_drop_index(IN p_table VARCHAR(64), IN p_index VARCHAR(64))
BEGIN
    IF EXISTS (SELECT 1 FROM information_schema.STATISTICS
               WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME=p_table AND INDEX_NAME=p_index) THEN
        SET @m20_sql=CONCAT('ALTER TABLE `',p_table,'` DROP INDEX `',p_index,'`');
        PREPARE m20_stmt FROM @m20_sql; EXECUTE m20_stmt; DEALLOCATE PREPARE m20_stmt;
    END IF;
END $$
DROP PROCEDURE IF EXISTS m20_add_index $$
CREATE PROCEDURE m20_add_index(IN p_table VARCHAR(64), IN p_index VARCHAR(64), IN p_ddl TEXT)
BEGIN
    IF NOT EXISTS (SELECT 1 FROM information_schema.STATISTICS
                   WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME=p_table AND INDEX_NAME=p_index) THEN
        SET @m20_sql=p_ddl; PREPARE m20_stmt FROM @m20_sql; EXECUTE m20_stmt; DEALLOCATE PREPARE m20_stmt;
    END IF;
END $$
DELIMITER ;

-- 复诊防重只约束仍有效（待就诊/接诊中/已完成）的复诊挂号；退号后 active_flag 与状态会使生成列变 NULL。
CALL m20_drop_index('registration','uk_registration_follow_up');
CALL m20_add_column('registration','active_follow_up_of_reg_id',
    'ALTER TABLE registration ADD COLUMN active_follow_up_of_reg_id BIGINT GENERATED ALWAYS AS (CASE WHEN deleted=0 AND active_flag=1 AND visit_status IN (1,2,4) THEN follow_up_of_reg_id ELSE NULL END) STORED COMMENT ''有效复诊防重键''');
CALL m20_add_index('registration','uk_registration_active_follow_up',
    'ALTER TABLE registration ADD UNIQUE INDEX uk_registration_active_follow_up (active_follow_up_of_reg_id)');

-- M16 之前已完成的挂号，其完成时已经存在的报告视为已看，不进入后续提醒。
UPDATE exam_order e
JOIN registration r ON r.id=e.reg_id
SET e.doctor_reviewed_time=COALESCE(e.doctor_reviewed_time,r.completed_time,e.reported_time),
    e.doctor_reviewed_by=COALESCE(e.doctor_reviewed_by,r.doctor_id)
WHERE r.visit_status=4 AND e.status=4 AND e.deleted=0
  AND e.reported_time<=COALESCE(r.completed_time,e.reported_time);

-- 消息幂等键：一般业务事件保持唯一；当日就诊提醒按“类型+就诊日期+业务ID”去重，次日可再次提醒。
CALL m20_add_column('notification','dedupe_key',
    'ALTER TABLE notification ADD COLUMN dedupe_key VARCHAR(191) DEFAULT NULL COMMENT ''事件幂等键''');
UPDATE notification
SET dedupe_key=CASE WHEN type='VISIT_REMIND'
    THEN CONCAT(type,':',DATE(create_time),':',COALESCE(business_id,id))
    ELSE CONCAT(type,':',COALESCE(business_id,id)) END
WHERE dedupe_key IS NULL;
CALL m20_drop_index('notification','uk_notification_event');
CALL m20_add_index('notification','uk_notification_dedupe',
    'ALTER TABLE notification ADD UNIQUE INDEX uk_notification_dedupe (user_id,dedupe_key)');
CALL m20_add_index('notification','idx_notification_patient',
    'ALTER TABLE notification ADD INDEX idx_notification_patient (user_id,patient_id,is_read,create_time)');

DROP PROCEDURE IF EXISTS m20_add_column;
DROP PROCEDURE IF EXISTS m20_drop_index;
DROP PROCEDURE IF EXISTS m20_add_index;
