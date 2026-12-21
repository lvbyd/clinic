USE clinic;
SET NAMES utf8mb4;

-- m28：修复历史早期种子以错误字符集导入后形成的双重编码中文。
-- 必须晚于 m27，可重复执行。
--
-- 可逆行：只有同时满足以下条件才会更新
--   1. 值中精确包含 double-encoded UTF-8 的首字符特征（U+00E3–U+00E9）；
--   2. 经 latin1 字节往返后仍与原值完全一致，确认没有混入不可转 latin1 的正常中文；
--   3. 反解结果包含 CJK 汉字。
-- 因此正常中文不会命中，修复后特征消失，二次执行不会再改写。

DROP PROCEDURE IF EXISTS m28_process_columns;
DROP FUNCTION IF EXISTS m28_is_corrupt;
DROP TEMPORARY TABLE IF EXISTS m28_target_columns;
DROP TEMPORARY TABLE IF EXISTS m28_preview;

CREATE TEMPORARY TABLE m28_target_columns (
    seq INT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    table_name VARCHAR(64) NOT NULL,
    column_name VARCHAR(64) NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

INSERT INTO m28_target_columns (table_name, column_name) VALUES
('department','dept_name'),('department','location'),
('employee','name'),('employee','title'),('employee','specialty'),
('patient','name'),('patient','address'),('patient','allergy_history'),
('medicine','med_name'),('medicine','generic_name'),('medicine','spec'),('medicine','unit'),('medicine','type'),
('hospital_info','hospital_name'),('hospital_info','subtitle'),('hospital_info','level_name'),
('hospital_info','address'),('hospital_info','phone'),('hospital_info','emergency_phone'),
('hospital_info','service_hours'),('hospital_info','registration_hours'),('hospital_info','introduction'),
('hospital_info','features'),('hospital_info','transport'),
('hospital_announcement','title'),('hospital_announcement','category'),('hospital_announcement','summary'),
('hospital_announcement','content'),
('medical_record','chief_complaint'),('medical_record','present_illness'),('medical_record','past_history'),
('medical_record','allergy_snapshot'),('medical_record','physical_exam'),('medical_record','diagnosis'),
('medical_record','advice'),
('prescription','diagnosis'),('prescription','advice'),
('prescription_item','medicine_name'),('prescription_item','spec'),('prescription_item','dosage'),
('prescription_item','frequency'),
('exam_item','item_name'),('exam_item','unit'),('exam_item','reference_range'),('exam_item','specimen'),
('exam_item','interpret_high'),('exam_item','interpret_low'),
('exam_order','cancel_reason'),('exam_order','appoint_slot'),('exam_order','source'),
('exam_order_item','item_name'),('exam_order_item','unit'),('exam_order_item','reference_range'),
('exam_order_item','result_value'),('exam_order_item','result_unit'),('exam_order_item','conclusion'),
('notification','title'),('notification','content'),
('registration','cancel_reason'),('registration','follow_up_reason'),
('patient_family','relation'),
('symptom_rule','body_part'),('symptom_rule','symptom'),('symptom_rule','advice'),('symptom_rule','urgency'),
('health_record','type'),('health_record','note'),
('consultation_message','content'),
('ai_conversation','title'),('ai_message','content'),('ai_message','tool_name'),('ai_message','tool_result'),
('charge','refund_reason'),
('refund_request','reason'),('refund_request','reviewer_name'),('refund_request','review_remark'),
('stock_log','remark'),
('payment_transaction','remark'),
('prescription_audit','risk_items'),('prescription_audit','ai_suggest'),
('visit_completion_log','unreported_snapshot'),('visit_completion_log','unpaid_snapshot'),
('visit_evaluation','tags'),('visit_evaluation','content'),
('operation_audit_log','operator_name'),('operation_audit_log','summary'),
('operation_audit_log','before_data'),('operation_audit_log','after_data'),
('sys_role','role_name'),('sys_role','remark'),
('sys_permission','perm_name'),
('sys_user','real_name'),
('schedule','time_slot');

CREATE TEMPORARY TABLE m28_preview (
    seq INT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    table_name VARCHAR(64) NOT NULL,
    column_name VARCHAR(64) NOT NULL,
    row_id VARCHAR(64) NOT NULL,
    before_value LONGTEXT,
    after_value LONGTEXT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

DELIMITER $$
CREATE PROCEDURE m28_process_columns(IN p_apply TINYINT)
BEGIN
    DECLARE done INT DEFAULT 0;
    DECLARE v_table VARCHAR(64);
    DECLARE v_column VARCHAR(64);
    DECLARE v_markers TEXT;
    DECLARE v_condition TEXT;
    DECLARE cur CURSOR FOR
        SELECT table_name, column_name FROM m28_target_columns ORDER BY seq;
    DECLARE CONTINUE HANDLER FOR NOT FOUND SET done = 1;

    OPEN cur;
    process_loop: LOOP
        FETCH cur INTO v_table, v_column;
        IF done = 1 THEN
            LEAVE process_loop;
        END IF;

        SET v_markers = CONCAT(
            'LOCATE(BINARY CONVERT(0xC3A3 USING utf8mb4),BINARY `', v_column, '`)>0 OR ',
            'LOCATE(BINARY CONVERT(0xC3A4 USING utf8mb4),BINARY `', v_column, '`)>0 OR ',
            'LOCATE(BINARY CONVERT(0xC3A5 USING utf8mb4),BINARY `', v_column, '`)>0 OR ',
            'LOCATE(BINARY CONVERT(0xC3A6 USING utf8mb4),BINARY `', v_column, '`)>0 OR ',
            'LOCATE(BINARY CONVERT(0xC3A7 USING utf8mb4),BINARY `', v_column, '`)>0 OR ',
            'LOCATE(BINARY CONVERT(0xC3A8 USING utf8mb4),BINARY `', v_column, '`)>0 OR ',
            'LOCATE(BINARY CONVERT(0xC3A9 USING utf8mb4),BINARY `', v_column, '`)>0'
        );
        SET v_condition = CONCAT(
            '(', v_markers, ')',
            ' AND CONVERT(CONVERT(CAST(CONVERT(`', v_column, '` USING latin1) AS BINARY) USING latin1) USING utf8mb4)',
            ' COLLATE utf8mb4_bin = CONVERT(`', v_column, '` USING utf8mb4) COLLATE utf8mb4_bin',
            ' AND CONVERT(CAST(CONVERT(`', v_column, '` USING latin1) AS BINARY) USING utf8mb4)',
            ' COLLATE utf8mb4_bin REGEXP ''[一-龥]'''
        );

        IF p_apply = 0 THEN
            SET @m28_sql = CONCAT(
                'INSERT INTO m28_preview(table_name,column_name,row_id,before_value,after_value) ',
                'SELECT ', QUOTE(v_table), ',', QUOTE(v_column), ',CAST(`id` AS CHAR),`', v_column, '`,',
                'CONVERT(CAST(CONVERT(`', v_column, '` USING latin1) AS BINARY) USING utf8mb4) ',
                'FROM `clinic`.`', v_table, '` WHERE ', v_condition
            );
        ELSE
            SET @m28_sql = CONCAT(
                'UPDATE `clinic`.`', v_table, '` SET `', v_column, '` = ',
                'CONVERT(CAST(CONVERT(`', v_column, '` USING latin1) AS BINARY) USING utf8mb4) ',
                'WHERE ', v_condition
            );
        END IF;

        PREPARE m28_stmt FROM @m28_sql;
        EXECUTE m28_stmt;
        DEALLOCATE PREPARE m28_stmt;
    END LOOP;
    CLOSE cur;
END$$

CREATE FUNCTION m28_is_corrupt(p_value VARCHAR(1000))
RETURNS TINYINT
DETERMINISTIC
NO SQL
BEGIN
    IF p_value IS NULL THEN
        RETURN 0;
    END IF;
    IF LOCATE(BINARY CONVERT(0xC3A3 USING utf8mb4), BINARY p_value) > 0
        OR LOCATE(BINARY CONVERT(0xC3A4 USING utf8mb4), BINARY p_value) > 0
        OR LOCATE(BINARY CONVERT(0xC3A5 USING utf8mb4), BINARY p_value) > 0
        OR LOCATE(BINARY CONVERT(0xC3A6 USING utf8mb4), BINARY p_value) > 0
        OR LOCATE(BINARY CONVERT(0xC3A7 USING utf8mb4), BINARY p_value) > 0
        OR LOCATE(BINARY CONVERT(0xC3A8 USING utf8mb4), BINARY p_value) > 0
        OR LOCATE(BINARY CONVERT(0xC3A9 USING utf8mb4), BINARY p_value) > 0 THEN
        RETURN 1;
    END IF;
    IF p_value LIKE '%?%'
        OR p_value LIKE '%锟斤拷%'
        OR LOCATE(BINARY CONVERT(0xEFBFBD USING utf8mb4), BINARY p_value) > 0
        OR p_value LIKE '%ï¿½%' THEN
        RETURN 1;
    END IF;
    RETURN 0;
END$$
DELIMITER ;

-- 第一步：只读预览所有可逆双重编码行及修复后的值。
CALL m28_process_columns(0);
SELECT 'M28_REVERSIBLE_PREVIEW' AS stage, table_name, column_name, row_id,
       before_value, after_value
FROM m28_preview
ORDER BY table_name, column_name, CAST(row_id AS UNSIGNED);

-- 第二步：按精确条件修复可逆行。修复后特征消失，重复执行不会再次命中。
CALL m28_process_columns(1);

-- 第三步：只读预览 m2/m11 中不可逆演示种子 ID 的当前值与规范值。
SELECT 'M28_SEED_FALLBACK_PREVIEW' AS stage, 'department' AS table_name, id,
       dept_name AS current_name, location AS current_location,
       CASE id WHEN 1 THEN '内科' WHEN 2 THEN '外科' WHEN 3 THEN '儿科' WHEN 4 THEN '药房' END AS seed_name,
       CASE id WHEN 1 THEN '门诊楼 1 层 101' WHEN 2 THEN '门诊楼 1 层 102'
                WHEN 3 THEN '门诊楼 2 层 201' WHEN 4 THEN '门诊楼 1 层 105' END AS seed_location
FROM clinic.department WHERE id IN (1,2,3,4)
ORDER BY id;

SELECT 'M28_SEED_FALLBACK_PREVIEW' AS stage, 'employee' AS table_name, id,
       name AS current_name, title AS current_title, specialty AS current_specialty,
       CASE id WHEN 1 THEN '王建国' WHEN 2 THEN '赵敏' WHEN 3 THEN '孙丽'
               WHEN 4 THEN '李秀兰' WHEN 5 THEN '张伟' WHEN 6 THEN '陈检验' END AS seed_name,
       CASE id WHEN 1 THEN '主任医师' WHEN 2 THEN '副主任医师' WHEN 3 THEN '主治医师'
               WHEN 4 THEN '主管药师' WHEN 5 THEN '收费员' WHEN 6 THEN '主管检验师' END AS seed_title,
       CASE id WHEN 1 THEN '高血压、糖尿病' WHEN 2 THEN '外伤处理、清创缝合'
               WHEN 3 THEN '小儿呼吸道感染' WHEN 4 THEN '处方审核'
               WHEN 5 THEN NULL WHEN 6 THEN '临床检验与心电检查' END AS seed_specialty
FROM clinic.employee WHERE id IN (1,2,3,4,5,6)
ORDER BY id;

SELECT 'M28_SEED_FALLBACK_PREVIEW' AS stage, 'patient' AS table_name, id,
       name AS current_name, address AS current_address, allergy_history AS current_allergy,
       CASE id WHEN 1 THEN '陈国强' WHEN 2 THEN '刘芳' END AS seed_name,
       CASE id WHEN 1 THEN '杭州市上城区解放路 12 号' WHEN 2 THEN '杭州市西湖区文三路 88 号' END AS seed_address,
       CASE id WHEN 1 THEN '青霉素过敏' WHEN 2 THEN NULL END AS seed_allergy
FROM clinic.patient WHERE id IN (1,2)
ORDER BY id;

SELECT 'M28_SEED_FALLBACK_PREVIEW' AS stage, 'medicine' AS table_name, id,
       med_name AS current_med_name, generic_name AS current_generic_name,
       spec AS current_spec, unit AS current_unit, type AS current_type,
       CASE id WHEN 1 THEN '阿莫西林胶囊' WHEN 2 THEN '布洛芬缓释胶囊'
               WHEN 3 THEN '复方甘草片' WHEN 4 THEN '蒙脱石散' END AS seed_med_name,
       CASE id WHEN 1 THEN '阿莫西林' WHEN 2 THEN '布洛芬'
               WHEN 3 THEN '复方甘草' WHEN 4 THEN '蒙脱石' END AS seed_generic_name,
       CASE id WHEN 1 THEN '0.25g*24粒' WHEN 2 THEN '0.3g*20粒'
               WHEN 3 THEN '100片' WHEN 4 THEN '3g*10袋' END AS seed_spec,
       CASE id WHEN 1 THEN '盒' WHEN 2 THEN '盒' WHEN 3 THEN '瓶' WHEN 4 THEN '盒' END AS seed_unit,
       CASE id WHEN 1 THEN '抗生素' WHEN 2 THEN '解热镇痛'
               WHEN 3 THEN '镇咳祛痰' WHEN 4 THEN '止泻' END AS seed_type
FROM clinic.medicine WHERE id IN (1,2,3,4)
ORDER BY id;

-- 第四步：只修复仍然呈现乱码/替换符的演示种子字段；正常行和人工修改行保持不动。
UPDATE clinic.department
SET dept_name = CASE id WHEN 1 THEN '内科' WHEN 2 THEN '外科' WHEN 3 THEN '儿科' WHEN 4 THEN '药房' END
WHERE id IN (1,2,3,4) AND m28_is_corrupt(dept_name) = 1;
UPDATE clinic.department
SET location = CASE id WHEN 1 THEN '门诊楼 1 层 101' WHEN 2 THEN '门诊楼 1 层 102'
                       WHEN 3 THEN '门诊楼 2 层 201' WHEN 4 THEN '门诊楼 1 层 105' END
WHERE id IN (1,2,3,4) AND m28_is_corrupt(location) = 1;

UPDATE clinic.employee
SET name = CASE id WHEN 1 THEN '王建国' WHEN 2 THEN '赵敏' WHEN 3 THEN '孙丽'
                   WHEN 4 THEN '李秀兰' WHEN 5 THEN '张伟' WHEN 6 THEN '陈检验' END
WHERE id IN (1,2,3,4,5,6) AND m28_is_corrupt(name) = 1;
UPDATE clinic.employee
SET title = CASE id WHEN 1 THEN '主任医师' WHEN 2 THEN '副主任医师' WHEN 3 THEN '主治医师'
                    WHEN 4 THEN '主管药师' WHEN 5 THEN '收费员' WHEN 6 THEN '主管检验师' END
WHERE id IN (1,2,3,4,5,6) AND m28_is_corrupt(title) = 1;
UPDATE clinic.employee
SET specialty = CASE id WHEN 1 THEN '高血压、糖尿病' WHEN 2 THEN '外伤处理、清创缝合'
                        WHEN 3 THEN '小儿呼吸道感染' WHEN 4 THEN '处方审核'
                        WHEN 5 THEN NULL WHEN 6 THEN '临床检验与心电检查' END
WHERE id IN (1,2,3,4,5,6) AND m28_is_corrupt(specialty) = 1;

UPDATE clinic.patient
SET name = CASE id WHEN 1 THEN '陈国强' WHEN 2 THEN '刘芳' END
WHERE id IN (1,2) AND m28_is_corrupt(name) = 1;
UPDATE clinic.patient
SET address = CASE id WHEN 1 THEN '杭州市上城区解放路 12 号' WHEN 2 THEN '杭州市西湖区文三路 88 号' END
WHERE id IN (1,2) AND m28_is_corrupt(address) = 1;
UPDATE clinic.patient
SET allergy_history = CASE id WHEN 1 THEN '青霉素过敏' WHEN 2 THEN NULL END
WHERE id IN (1,2) AND m28_is_corrupt(allergy_history) = 1;

UPDATE clinic.medicine
SET med_name = CASE id WHEN 1 THEN '阿莫西林胶囊' WHEN 2 THEN '布洛芬缓释胶囊'
                      WHEN 3 THEN '复方甘草片' WHEN 4 THEN '蒙脱石散' END
WHERE id IN (1,2,3,4) AND m28_is_corrupt(med_name) = 1;
UPDATE clinic.medicine
SET generic_name = CASE id WHEN 1 THEN '阿莫西林' WHEN 2 THEN '布洛芬'
                           WHEN 3 THEN '复方甘草' WHEN 4 THEN '蒙脱石' END
WHERE id IN (1,2,3,4) AND m28_is_corrupt(generic_name) = 1;
UPDATE clinic.medicine
SET spec = CASE id WHEN 1 THEN '0.25g*24粒' WHEN 2 THEN '0.3g*20粒'
                   WHEN 3 THEN '100片' WHEN 4 THEN '3g*10袋' END
WHERE id IN (1,2,3,4) AND m28_is_corrupt(spec) = 1;
UPDATE clinic.medicine
SET unit = CASE id WHEN 1 THEN '盒' WHEN 2 THEN '盒' WHEN 3 THEN '瓶' WHEN 4 THEN '盒' END
WHERE id IN (1,2,3,4) AND m28_is_corrupt(unit) = 1;
UPDATE clinic.medicine
SET type = CASE id WHEN 1 THEN '抗生素' WHEN 2 THEN '解热镇痛'
                   WHEN 3 THEN '镇咳祛痰' WHEN 4 THEN '止泻' END
WHERE id IN (1,2,3,4) AND m28_is_corrupt(type) = 1;

-- 修复后同步仍损坏的绑定账号显示名，不改用户名、密码或绑定关系。
UPDATE clinic.sys_user u
JOIN clinic.employee e ON e.user_id = u.id
SET u.real_name = e.name
WHERE e.deleted = 0 AND m28_is_corrupt(u.real_name) = 1;
UPDATE clinic.sys_user u
JOIN clinic.patient p ON p.user_id = u.id
SET u.real_name = p.name
WHERE p.deleted = 0 AND m28_is_corrupt(u.real_name) = 1;

-- 第五步：清空旧预览后重新扫描，输出修复后仍残留的可逆候选数；新库和二次执行应为 0。
TRUNCATE TABLE m28_preview;
CALL m28_process_columns(0);
SELECT 'M28_REVERSIBLE_REMAINING' AS stage, COUNT(*) AS remaining_preview_rows
FROM m28_preview;

DROP PROCEDURE IF EXISTS m28_process_columns;
DROP FUNCTION IF EXISTS m28_is_corrupt;
DROP TEMPORARY TABLE IF EXISTS m28_target_columns;
DROP TEMPORARY TABLE IF EXISTS m28_preview;
