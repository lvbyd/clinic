USE clinic;
SET NAMES utf8mb4;

-- M16：接诊阶段与检查、处方状态解耦。
--
-- 兼容映射：
--   visit_status = 3（旧“已开方”） -> 2（接诊中）
--   visit_status = 8（旧“待检查”） -> 2（接诊中）
--   visit_status = 4（已完成）、5（已退号）、6（已退费）保持不变
--
-- 3/8 只代表旧模型中的单据推进结果，不代表医生已经完成本次就诊。
-- 因此迁移后仍需医生显式点击“完成就诊”；处方、检查及其明细均不删除。

DELIMITER $$
DROP PROCEDURE IF EXISTS m16_add_column $$
CREATE PROCEDURE m16_add_column(IN p_table VARCHAR(64), IN p_column VARCHAR(64), IN p_ddl TEXT)
BEGIN
    IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS
                   WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = p_table AND COLUMN_NAME = p_column) THEN
        SET @m16_sql = p_ddl;
        PREPARE m16_stmt FROM @m16_sql;
        EXECUTE m16_stmt;
        DEALLOCATE PREPARE m16_stmt;
    END IF;
END $$

DROP PROCEDURE IF EXISTS m16_add_index $$
CREATE PROCEDURE m16_add_index(IN p_table VARCHAR(64), IN p_index VARCHAR(64), IN p_ddl TEXT)
BEGIN
    IF NOT EXISTS (SELECT 1 FROM information_schema.STATISTICS
                   WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = p_table AND INDEX_NAME = p_index) THEN
        SET @m16_sql = p_ddl;
        PREPARE m16_stmt FROM @m16_sql;
        EXECUTE m16_stmt;
        DEALLOCATE PREPARE m16_stmt;
    END IF;
END $$

DROP PROCEDURE IF EXISTS m16_drop_index $$
CREATE PROCEDURE m16_drop_index(IN p_table VARCHAR(64), IN p_index VARCHAR(64))
BEGIN
    IF EXISTS (SELECT 1 FROM information_schema.STATISTICS
               WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = p_table AND INDEX_NAME = p_index) THEN
        SET @m16_sql = CONCAT('ALTER TABLE `', p_table, '` DROP INDEX `', p_index, '`');
        PREPARE m16_stmt FROM @m16_sql;
        EXECUTE m16_stmt;
        DEALLOCATE PREPARE m16_stmt;
    END IF;
END $$
DELIMITER ;

-- 一次挂号允许追加多张处方。历史处方和明细原样保留。
CALL m16_drop_index('prescription', 'uk_reg_id');
CALL m16_add_index('prescription', 'idx_pres_reg_id',
                   'ALTER TABLE prescription ADD INDEX idx_pres_reg_id (reg_id)');

-- 复诊预约与原挂号关联；唯一索引保证同一原挂号只生成一条复诊挂号。
CALL m16_add_column('registration', 'follow_up_of_reg_id',
                    'ALTER TABLE registration ADD COLUMN follow_up_of_reg_id BIGINT DEFAULT NULL COMMENT ''医生复诊来源的原挂号ID''');
CALL m16_add_column('registration', 'follow_up_reason',
                    'ALTER TABLE registration ADD COLUMN follow_up_reason VARCHAR(255) DEFAULT NULL COMMENT ''医生安排的复诊原因''');
CALL m16_add_column('registration', 'completed_time',
                    'ALTER TABLE registration ADD COLUMN completed_time DATETIME DEFAULT NULL COMMENT ''医生显式完成就诊时间''');
CALL m16_add_column('registration', 'completed_by',
                    'ALTER TABLE registration ADD COLUMN completed_by BIGINT DEFAULT NULL COMMENT ''完成就诊操作人ID''');
CALL m16_add_index('registration', 'uk_registration_follow_up',
                   'ALTER TABLE registration ADD UNIQUE INDEX uk_registration_follow_up (follow_up_of_reg_id)');
CALL m16_add_index('registration', 'idx_registration_follow_up_source',
                   'ALTER TABLE registration ADD INDEX idx_registration_follow_up_source (source, follow_up_of_reg_id)');

-- 报告是否已被接诊医生查看。只有原就诊完成后才产生提醒。
CALL m16_add_column('exam_order', 'doctor_reviewed_time',
                    'ALTER TABLE exam_order ADD COLUMN doctor_reviewed_time DATETIME DEFAULT NULL COMMENT ''接诊医生查看报告时间''');
CALL m16_add_column('exam_order', 'doctor_reviewed_by',
                    'ALTER TABLE exam_order ADD COLUMN doctor_reviewed_by BIGINT DEFAULT NULL COMMENT ''查看报告的接诊医生员工ID''');
CALL m16_add_index('exam_order', 'idx_exam_doctor_review',
                   'ALTER TABLE exam_order ADD INDEX idx_exam_doctor_review (doctor_id, status, doctor_reviewed_time)');

CREATE TABLE IF NOT EXISTS visit_completion_log (
    id BIGINT NOT NULL AUTO_INCREMENT,
    reg_id BIGINT NOT NULL,
    doctor_id BIGINT NOT NULL,
    completed_by BIGINT NOT NULL,
    completed_time DATETIME NOT NULL,
    acknowledged_unreported TINYINT NOT NULL DEFAULT 0,
    acknowledged_unpaid TINYINT NOT NULL DEFAULT 0,
    unreported_snapshot TEXT,
    unpaid_snapshot TEXT,
    total_unpaid DECIMAL(12,2) NOT NULL DEFAULT 0.00,
    PRIMARY KEY (id),
    UNIQUE KEY uk_completion_reg (reg_id),
    KEY idx_completion_doctor_time (doctor_id, completed_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='医生显式完成就诊的确认留痕';

UPDATE registration
SET visit_status = 2
WHERE visit_status IN (3, 8);

UPDATE registration
SET completed_time = COALESCE(completed_time, update_time, reg_time)
WHERE visit_status = 4 AND completed_time IS NULL;

UPDATE exam_order e
JOIN registration r ON r.id = e.reg_id
SET e.doctor_reviewed_time = COALESCE(e.doctor_reviewed_time, r.completed_time, e.reported_time),
    e.doctor_reviewed_by = COALESCE(e.doctor_reviewed_by, r.doctor_id)
WHERE r.visit_status = 4 AND e.status = 4 AND e.deleted = 0
  AND e.reported_time <= COALESCE(r.completed_time, e.reported_time);

ALTER TABLE registration
    MODIFY COLUMN source TINYINT NOT NULL DEFAULT 1
        COMMENT '1现场 2线上 7医生复诊安排',
    MODIFY COLUMN visit_status TINYINT NOT NULL DEFAULT 1
        COMMENT '1待接诊 2接诊中 4已完成 5已退号 6已退费（3/8为M16前历史代码，已映射为2）';

DROP PROCEDURE IF EXISTS m16_add_column;
DROP PROCEDURE IF EXISTS m16_add_index;
DROP PROCEDURE IF EXISTS m16_drop_index;
