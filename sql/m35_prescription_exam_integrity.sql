USE clinic;
SET NAMES utf8mb4;

-- m35：处方计价口径统一 + 检验结果单位字典化。必须晚于 m34，可重复执行。
-- 1. 处方金额=Σ(明细单价快照×数量)，频次和天数仅作用法说明。
-- 2. 仅纠正未缴费处方及其未支付收费单，不修改已支付/已退款历史账务。
-- 3. 检查项目增加结果单位；已知项目回填字典单位和参考范围，录入时不可用计费单位代替。

SET @m35_exam_unit_sql = IF(
  EXISTS(SELECT 1 FROM information_schema.COLUMNS
         WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='exam_item'
           AND COLUMN_NAME='result_unit'),
  'SELECT 1',
  'ALTER TABLE exam_item ADD COLUMN result_unit VARCHAR(32) DEFAULT NULL COMMENT ''结果单位，与计费单位 unit 分离'' AFTER unit');
PREPARE m35_stmt FROM @m35_exam_unit_sql;
EXECUTE m35_stmt;
DEALLOCATE PREPARE m35_stmt;

UPDATE exam_item
SET result_unit=CASE item_code
        WHEN 'LAB-CBC' THEN '×10^9/L'
        WHEN 'LAB-CRP' THEN 'mg/L'
        WHEN 'LAB-GLU' THEN 'mmol/L'
        WHEN 'LAB-HBA1C' THEN '%'
        WHEN 'LAB-LIVER' THEN 'U/L'
        WHEN 'LAB-RENAL' THEN 'μmol/L'
        WHEN 'LAB-LIPID' THEN 'mmol/L'
        WHEN 'LAB-THY' THEN 'mIU/L'
        WHEN 'LAB-COAG' THEN 'INR'
        WHEN 'LAB-ELEC' THEN 'mmol/L'
        WHEN 'LAB-UA' THEN 'μmol/L'
        WHEN 'LAB-TUMOR' THEN 'ng/mL'
        ELSE result_unit
    END,
    update_time=NOW()
WHERE item_code IN (
    'LAB-CBC','LAB-CRP','LAB-GLU','LAB-HBA1C','LAB-LIVER','LAB-RENAL',
    'LAB-LIPID','LAB-THY','LAB-COAG','LAB-ELEC','LAB-UA','LAB-TUMOR'
);

-- 旧检查单的结果单位可能被“次”等计费单位污染；以项目字典纠正已有明细。
UPDATE exam_order_item oi
JOIN exam_item i ON i.id=oi.item_id AND i.deleted=0
SET oi.result_unit=i.result_unit,
    oi.reference_range=COALESCE(NULLIF(TRIM(oi.reference_range),''),i.reference_range),
    oi.update_time=NOW()
WHERE i.result_unit IS NOT NULL AND TRIM(i.result_unit)<>''
  AND (
      oi.result_unit IS NULL
      OR TRIM(oi.result_unit)=''
      OR oi.result_unit=oi.unit
      OR NOT (oi.result_unit <=> i.result_unit)
  );

DROP TEMPORARY TABLE IF EXISTS m35_prescription_totals;
CREATE TEMPORARY TABLE m35_prescription_totals (
    pres_id BIGINT NOT NULL PRIMARY KEY,
    total_amount DECIMAL(10,2) NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

INSERT INTO m35_prescription_totals(pres_id,total_amount)
SELECT p.id,
       ROUND(COALESCE(SUM(CASE WHEN pi.deleted=0
           THEN COALESCE(pi.unit_price,0)*COALESCE(pi.quantity,0) ELSE 0 END),0),2)
FROM prescription p
LEFT JOIN prescription_item pi ON pi.pres_id=p.id
WHERE p.deleted=0 AND p.status=1
GROUP BY p.id;

UPDATE prescription_item pi
JOIN m35_prescription_totals total ON total.pres_id=pi.pres_id
SET pi.subtotal=ROUND(COALESCE(pi.unit_price,0)*COALESCE(pi.quantity,0),2)
WHERE pi.deleted=0
  AND NOT (pi.subtotal <=> ROUND(COALESCE(pi.unit_price,0)*COALESCE(pi.quantity,0),2));

UPDATE prescription p
JOIN m35_prescription_totals total ON total.pres_id=p.id
SET p.total_amount=total.total_amount,
    p.update_time=NOW()
WHERE p.deleted=0 AND p.status=1
  AND NOT (p.total_amount <=> total.total_amount);

-- 未支付的处方收费单只承载处方费；挂号费由独立收费单承担。
UPDATE charge c
JOIN prescription p ON p.id=c.pres_id AND p.deleted=0
SET c.reg_fee=0,
    c.pres_amount=p.total_amount,
    c.amount=p.total_amount,
    c.update_time=NOW()
WHERE c.deleted=0
  AND c.pay_status=1
  AND c.pres_id IS NOT NULL
  AND (c.reg_fee<>0 OR NOT (c.pres_amount<=>p.total_amount)
       OR NOT (c.amount<=>p.total_amount));

SELECT 'M35_PRESCRIPTION_EXAM_INTEGRITY' AS stage,
       (SELECT COUNT(*) FROM exam_item
        WHERE result_unit IS NOT NULL AND result_unit<>'' AND deleted=0) AS exam_result_units,
       (SELECT COUNT(*) FROM prescription p
        JOIN m35_prescription_totals total ON total.pres_id=p.id
        WHERE p.status=1 AND NOT (p.total_amount<=>total.total_amount)) AS mismatched_unpaid_prescriptions;

DROP TEMPORARY TABLE IF EXISTS m35_prescription_totals;
