USE clinic;
SET NAMES utf8mb4;

-- m27：文章封面字段与存量封面回填（必须晚于 m26，可重复执行）
-- 封面字段保存 assets/illustrations 下的文件名，前端按白名单解析为构建后的图片地址。
-- 本脚本只更新现有文章，不新增文章、不改变发布状态和发布时间。

SET @m27_sql = IF(
  EXISTS(
    SELECT 1 FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'hospital_announcement'
      AND COLUMN_NAME = 'cover'
  ),
  'SELECT 1',
  'ALTER TABLE hospital_announcement ADD COLUMN cover VARCHAR(128) DEFAULT NULL COMMENT ''文章封面文件名'' AFTER content'
);
PREPARE m27_stmt FROM @m27_sql;
EXECUTE m27_stmt;
DEALLOCATE PREPARE m27_stmt;

-- 九条服务动态/门诊公告/便民服务专属封面，以及原有三条公告和六条科普封面。
-- 精确命中这些标题或编码时重复执行会恢复约定封面；其他人工维护的封面保持不动。
UPDATE hospital_announcement
SET cover = CASE
  WHEN notice_code = 'SRV-BOOKING-FLOW' OR title = '预约挂号流程说明' THEN 'cover-booking.webp'
  WHEN notice_code = 'SRV-CHECKIN-QUEUE' OR title = '签到与叫号说明' THEN 'cover-checkin.webp'
  WHEN notice_code = 'SRV-PAY-DISPENSE' OR title = '缴费取药指南' THEN 'cover-pharmacy.webp'
  WHEN notice_code = 'ANN-HOURS' OR title = '门诊时间说明' THEN 'cover-hours.webp'
  WHEN notice_code = 'ANN-HOLIDAY' OR title = '节假日排班安排' THEN 'cover-holiday.webp'
  WHEN notice_code = 'ANN-SUSPEND-DEMO' OR title = '停诊通知示例' THEN 'cover-suspension.webp'
  WHEN notice_code = 'CON-INSURANCE' OR title = '医保结算说明' THEN 'cover-insurance.webp'
  WHEN notice_code = 'CON-EXAM-REPORT' OR title = '检查报告查询方式' THEN 'cover-report.webp'
  WHEN notice_code = 'CON-ARCHIVE-CHRONIC' OR title = '健康档案与慢病随访' THEN 'cover-followup.webp'
  WHEN notice_code = 'NOTICE-001' OR title = '冬季呼吸道疾病就诊提醒' THEN 'article-vaccine.webp'
  WHEN notice_code = 'NOTICE-002' OR title = '门诊服务时间提示' THEN 'cover-hours.webp'
  WHEN notice_code = 'NOTICE-003' OR title = '线上缴费与退费流程说明' THEN 'cover-pharmacy.webp'
  WHEN notice_code = 'SCI-HYPERTENSION' OR title = '高血压人群的日常饮食' THEN 'article-diet.webp'
  WHEN notice_code = 'SCI-DIABETES' OR title = '糖尿病指标如何监测' THEN 'article-chronic.webp'
  WHEN notice_code = 'SCI-CHILD-FEVER' OR title = '儿童发热的家庭处理' THEN 'article-vaccine.webp'
  WHEN notice_code = 'SCI-INFLUENZA' OR title = '流感季怎样做好预防' THEN 'article-vaccine.webp'
  WHEN notice_code = 'SCI-BACK-PAIN' OR title = '久坐腰痛的五项保健' THEN 'article-exercise.webp'
  WHEN notice_code = 'SCI-REPORT-READ' OR title = '体检指标异常怎么看' THEN 'article-chronic.webp'
  ELSE cover
END
WHERE deleted = 0;

-- 其他存量文章没有封面时，按分类默认图池与文章 ID 轮换回填，避免全部落到同一张图。
UPDATE hospital_announcement
SET cover = CASE category
  WHEN '科普' THEN ELT(MOD(ABS(id), 4) + 1,
    'article-chronic.webp', 'article-vaccine.webp', 'article-diet.webp', 'article-exercise.webp')
  WHEN '就医服务' THEN ELT(MOD(ABS(id), 3) + 1,
    'cover-booking.webp', 'cover-checkin.webp', 'cover-pharmacy.webp')
  WHEN '门诊公告' THEN ELT(MOD(ABS(id), 3) + 1,
    'cover-hours.webp', 'cover-holiday.webp', 'cover-suspension.webp')
  WHEN '便民服务' THEN ELT(MOD(ABS(id), 3) + 1,
    'cover-insurance.webp', 'cover-report.webp', 'cover-followup.webp')
  ELSE ELT(MOD(ABS(id), 4) + 1,
    'article-chronic.webp', 'article-vaccine.webp', 'article-diet.webp', 'article-exercise.webp')
END
WHERE deleted = 0 AND (cover IS NULL OR TRIM(cover) = '');
