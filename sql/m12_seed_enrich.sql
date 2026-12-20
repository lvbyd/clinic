USE clinic;
SET NAMES utf8mb4;

-- 基础种子只补缺失记录。已存在的科室、医生和检查项目由管理端维护，重复启动不能
-- 覆盖人工调整，也不能把软删除记录重新启用。
INSERT IGNORE INTO department (dept_code,dept_name,location,phone,can_reg,sort_no,status,deleted) VALUES
('QK','全科医疗科','门诊楼1层101','0571-88001001',1,1,1,0),
('NK','内科','门诊楼1层102','0571-88001002',1,2,1,0),
('WK','外科','门诊楼1层103','0571-88001003',1,3,1,0),
('EK','儿科','门诊楼2层201','0571-88001004',1,4,1,0),
('FK','妇科','门诊楼2层202','0571-88001005',1,5,1,0),
('ZYK','中医科','门诊楼2层203','0571-88001006',1,6,1,0),
('KQ','口腔科','门诊楼2层204','0571-88001007',1,7,1,0),
('KFK','康复科','门诊楼3层301','0571-88001008',1,8,1,0),
('YF','药房','门诊楼1层105','0571-88001009',0,9,1,0),
('JYK','检验科','门诊楼1层106','0571-88001010',0,10,1,0),
('YXK','影像科','门诊楼1层107','0571-88001011',0,11,1,0);

INSERT IGNORE INTO employee (emp_no,name,gender,title,emp_type,dept_id,specialty,phone,status,deleted)
SELECT x.no,x.name,x.gender,x.title,x.type,d.id,x.specialty,x.phone,1,0
FROM (
 SELECT 'D004' no,'林晓峰' name,1 gender,'副主任医师' title,1 type,'QK' dept,'高血压、糖尿病与慢病管理' specialty,'13800000014' phone UNION ALL
 SELECT 'D005','周宁',2,'主治医师',1,'QK','社区常见病、健康评估','13800000015' UNION ALL
 SELECT 'D006','陈雪',2,'住院医师',1,'QK','呼吸道感染、家庭随访','13800000016' UNION ALL
 SELECT 'D007','吴强',1,'主任医师',1,'NK','心血管、呼吸系统疾病','13800000017' UNION ALL
 SELECT 'D008','许静',2,'副主任医师',1,'FK','妇科常见病、孕前咨询','13800000018' UNION ALL
 SELECT 'D009','沈安',1,'主任医师',1,'ZYK','针灸推拿、中医调理','13800000019' UNION ALL
 SELECT 'D010','顾明',1,'主治医师',1,'KQ','口腔修复、牙周治疗','13800000020' UNION ALL
 SELECT 'D011','陆青',2,'主治医师',1,'KFK','骨科康复、运动功能训练','13800000021' UNION ALL
 SELECT 'D012','高远',1,'住院医师',1,'WK','外伤处理、浅表肿物','13800000022' UNION ALL
 SELECT 'P002','赵宁',2,'药师',2,'YF','处方审核与用药指导','13800000023' UNION ALL
 SELECT 'C002','丁琳',2,'收费员',3,'QK','门诊结算','13800000024' UNION ALL
 SELECT 'E002','方华',1,'检验技师',4,'JYK','血液与体液检验','13800000025'
) x JOIN department d ON d.dept_code=x.dept;

INSERT IGNORE INTO sys_user(username,password,real_name,phone,role_id,status,create_by,deleted)
SELECT CONCAT('doctor',CAST(RIGHT(e.emp_no,2) AS UNSIGNED)),'$2a$10$4l6AP/icorq1hAJepnecleA7EKafKDA9tGzGdhiQ427xjAogAmyYC',
       e.name,e.phone,r.id,1,'m12',0 FROM employee e JOIN sys_role r ON r.role_code='doctor'
WHERE e.emp_no BETWEEN 'D004' AND 'D012'
  AND NOT EXISTS (
      SELECT 1 FROM sys_user old_account
      WHERE old_account.username IN (
          CONCAT('doctor',CAST(RIGHT(e.emp_no,2) AS UNSIGNED)),
          CONCAT('doc',RIGHT(e.emp_no,2))
      )
  );
-- 旧库若仍有 doc04–doc12，先不创建同名新账号，也不覆盖已绑定 user_id；由 m23 原号改名。
UPDATE employee e JOIN sys_user u
  ON u.username=CONCAT('doctor',CAST(RIGHT(e.emp_no,2) AS UNSIGNED))
SET e.user_id=u.id
WHERE e.emp_no BETWEEN 'D004' AND 'D012' AND e.user_id IS NULL;

INSERT IGNORE INTO exam_item(item_code,item_name,category,dept_id,price,unit,reference_range,specimen,fasting_required,report_hours,status,sort_no)
SELECT x.code,x.name,x.cat,d.id,x.price,x.unit,x.range_text,x.specimen,x.fasting,x.hours,1,x.sort
FROM (
 SELECT 'LAB-CBC' code,'血常规' name,1 cat,'JYK' dept,25 price,'次' unit,'WBC 3.5-9.5×10^9/L' range_text,'静脉血' specimen,0 fasting,2 hours,1 sort UNION ALL
 SELECT 'LAB-URINE','尿常规',1,'JYK',18,'次','阴性/未见异常','中段尿',0,2,2 UNION ALL
 SELECT 'LAB-STOOL','便常规+潜血',1,'JYK',20,'次','阴性','粪便',0,2,3 UNION ALL
 SELECT 'LAB-CRP','C反应蛋白',1,'JYK',35,'次','0-10 mg/L','静脉血',0,2,4 UNION ALL
 SELECT 'LAB-GLU','空腹血糖',1,'JYK',12,'次','3.9-6.1 mmol/L','静脉血',1,1,5 UNION ALL
 SELECT 'LAB-HBA1C','糖化血红蛋白',1,'JYK',55,'次','4.0-6.0%','静脉血',0,4,6 UNION ALL
 SELECT 'LAB-LIVER','肝功能',1,'JYK',68,'次','ALT 7-40 U/L','静脉血',1,4,7 UNION ALL
 SELECT 'LAB-RENAL','肾功能',1,'JYK',65,'次','肌酐 44-104 μmol/L','静脉血',1,4,8 UNION ALL
 SELECT 'LAB-LIPID','血脂四项',1,'JYK',75,'次','TC<5.2 mmol/L','静脉血',1,4,9 UNION ALL
 SELECT 'LAB-THY','甲状腺功能',1,'JYK',118,'次','TSH 0.27-4.2 mIU/L','静脉血',0,24,10 UNION ALL
 SELECT 'LAB-HBV','乙肝两对半',1,'JYK',85,'次','阴性','静脉血',0,24,11 UNION ALL
 SELECT 'LAB-COAG','凝血四项',1,'JYK',88,'次','INR 0.8-1.2','静脉血',0,4,12 UNION ALL
 SELECT 'LAB-ELEC','电解质',1,'JYK',60,'次','K 3.5-5.3 mmol/L','静脉血',0,4,13 UNION ALL
 SELECT 'LAB-UA','血尿酸',1,'JYK',28,'次','208-428 μmol/L','静脉血',1,4,14 UNION ALL
 SELECT 'LAB-TUMOR','肿瘤标志物CEA+AFP',1,'JYK',120,'次','CEA<5 ng/mL','静脉血',0,24,15 UNION ALL
 SELECT 'IMG-CXR','胸部X线',2,'YXK',80,'次',NULL,'无',0,2,16 UNION ALL
 SELECT 'US-ABD','腹部B超',4,'YXK',110,'次',NULL,'无',1,2,17 UNION ALL
 SELECT 'US-THY','甲状腺B超',4,'YXK',90,'次',NULL,'无',0,2,18 UNION ALL
 SELECT 'US-BREAST','乳腺B超',4,'YXK',100,'次',NULL,'无',0,2,19 UNION ALL
 SELECT 'US-CAROTID','颈动脉B超',4,'YXK',140,'次',NULL,'无',0,2,20 UNION ALL
 SELECT 'US-URINARY','泌尿系B超',4,'YXK',110,'次',NULL,'无',0,2,21 UNION ALL
 SELECT 'US-ECHO','心脏彩超',4,'YXK',180,'次',NULL,'无',0,4,22 UNION ALL
 SELECT 'ECG-12','心电图',3,'YXK',30,'次',NULL,'无',0,1,23 UNION ALL
 SELECT 'FUNC-ABPM','动态血压监测',3,'YXK',160,'次',NULL,'无',0,24,24 UNION ALL
 SELECT 'FUNC-PFT','肺功能',3,'YXK',120,'次',NULL,'无',0,2,25 UNION ALL
 SELECT 'FUNC-BMD','骨密度',3,'YXK',90,'次',NULL,'无',0,1,26 UNION ALL
 SELECT 'FUNC-FUNDUS','眼底检查',3,'YXK',60,'次',NULL,'无',0,1,27
) x JOIN department d ON d.dept_code=x.dept;

SET @m12_schedule_seed_done=EXISTS(
  SELECT 1 FROM operation_audit_log
  WHERE deleted=0 AND module_code='SYSTEM' AND action_code='M12_SCHEDULE_SEEDED'
    AND biz_no='m12'
);
INSERT IGNORE INTO schedule(doctor_id,dept_id,work_date,time_slot,total_num,remain_num,reg_fee,version,status,deleted)
SELECT e.id,e.dept_id,DATE_ADD(CURDATE(),INTERVAL days.n DAY),slots.slot,
       CASE WHEN MOD(e.id+days.n,2)=0 THEN 20 ELSE 15 END,
       CASE WHEN MOD(e.id+days.n,2)=0 THEN 20 ELSE 15 END,
       CASE e.title WHEN '主任医师' THEN 20 WHEN '副主任医师' THEN 15 WHEN '主治医师' THEN 10 ELSE 8 END,
       0,1,0
FROM employee e
JOIN (SELECT 0 n UNION ALL SELECT 1 UNION ALL SELECT 2 UNION ALL SELECT 3 UNION ALL SELECT 4 UNION ALL SELECT 5 UNION ALL SELECT 6) days
JOIN (SELECT 0 idx,'08:00-09:00' slot UNION ALL SELECT 1,'09:00-10:00' UNION ALL SELECT 2,'10:00-11:00' UNION ALL SELECT 3,'14:00-15:00' UNION ALL SELECT 4,'15:00-16:00') slots
WHERE e.emp_type=1 AND e.status=1 AND e.emp_no BETWEEN 'D001' AND 'D012'
  AND MOD(slots.idx+MOD(e.id+days.n,5),5)<3
  AND @m12_schedule_seed_done=0;
-- 上面语句只为 m12 自己负责的基础医生 D001–D012 补号；若不限制工号，迁移在
-- m23 扩容后重跑会把 29 名新医生的轮转单时段再次补成多时段。

INSERT INTO operation_audit_log
(module_code,action_code,biz_type,biz_id,biz_no,operator_id,operator_name,
 summary,before_data,after_data,create_time,deleted)
SELECT 'SYSTEM','M12_SCHEDULE_SEEDED','MIGRATION',NULL,'m12',NULL,'系统',
       '基础医生排班种子首次补齐完成','未记录排班种子标记','后续重跑不再追加或复活人工删除的排班',NOW(),0
FROM DUAL
WHERE NOT EXISTS (
    SELECT 1 FROM operation_audit_log a
    WHERE a.deleted=0 AND a.module_code='SYSTEM'
      AND a.action_code='M12_SCHEDULE_SEEDED' AND a.biz_no='m12'
);
SET @m12_schedule_seed_done=NULL;
