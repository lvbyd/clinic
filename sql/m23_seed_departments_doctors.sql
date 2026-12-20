USE clinic;
SET NAMES utf8mb4;

-- M23：扩充临床科室、医生、演示账号和少量历史就诊数据。
-- 顺序：m16 → m19 → m20 → m21 → m22 → m23。
-- 保留全部既有科室、医生、账号和业务引用；只新增，或把 m12 旧账号 doc04–doc12 原号改名。
-- 密码统一复用现有演示账号的 BCrypt 哈希（明文 123456），不写明文，不重置已存在账号的密码。

-- 旧版本重复执行 m23 时会把已有种子重新启用或覆盖。这里用一次迁移标记收敛：
-- 新库首次执行仍会调整原科室排序；已执行过（或已有任何 m23 新增科室/医生）的库不再
-- 改写既有科室，后续软删除和人工调整由管理端数据优先。
SET @m23_seed_applied=(
  EXISTS(SELECT 1 FROM operation_audit_log
         WHERE deleted=0 AND module_code='SYSTEM' AND action_code='M23_SEED_APPLIED'
           AND biz_no='m23')
  OR EXISTS(SELECT 1 FROM department WHERE dept_code='XXG')
  OR EXISTS(SELECT 1 FROM employee WHERE emp_no='D013')
);

-- 1. 科室：原 8 个临床科室保留，新增 12 个临床科室排 9–20，医技科室顺延为 21–23。
UPDATE department
SET sort_no=CASE dept_code
        WHEN 'QK' THEN 1 WHEN 'NK' THEN 2 WHEN 'WK' THEN 3 WHEN 'EK' THEN 4
        WHEN 'FK' THEN 5 WHEN 'ZYK' THEN 6 WHEN 'KQ' THEN 7 WHEN 'KFK' THEN 8
    END,
    can_reg=1,status=1,deleted=0
WHERE @m23_seed_applied=0
  AND dept_code IN ('QK','NK','WK','EK','FK','ZYK','KQ','KFK');

INSERT IGNORE INTO department(dept_code,dept_name,location,phone,can_reg,sort_no,status,deleted,create_time,update_time,create_by)
VALUES
('XXG','心血管内科','门诊楼2层205','0571-88001012',1,9,1,0,NOW(),NOW(),'m23'),
('HXK','呼吸内科','门诊楼2层206','0571-88001013',1,10,1,0,NOW(),NOW(),'m23'),
('XHK','消化内科','门诊楼2层207','0571-88001014',1,11,1,0,NOW(),NOW(),'m23'),
('NFMK','内分泌科','门诊楼2层208','0571-88001015',1,12,1,0,NOW(),NOW(),'m23'),
('SJNK','神经内科','门诊楼3层302','0571-88001016',1,13,1,0,NOW(),NOW(),'m23'),
('GKK','骨科','门诊楼3层303','0571-88001017',1,14,1,0,NOW(),NOW(),'m23'),
('PFK','皮肤科','门诊楼3层304','0571-88001018',1,15,1,0,NOW(),NOW(),'m23'),
('YKK','眼科','门诊楼3层305','0571-88001019',1,16,1,0,NOW(),NOW(),'m23'),
('EBHK','耳鼻喉科','门诊楼3层306','0571-88001020',1,17,1,0,NOW(),NOW(),'m23'),
('MNWK','泌尿外科','门诊楼3层307','0571-88001021',1,18,1,0,NOW(),NOW(),'m23'),
('XLK','心理科','门诊楼4层401','0571-88001022',1,19,1,0,NOW(),NOW(),'m23'),
('YFBJK','预防保健科','门诊楼4层402','0571-88001023',1,20,1,0,NOW(),NOW(),'m23');

UPDATE department
SET sort_no=CASE dept_code WHEN 'YF' THEN 21 WHEN 'JYK' THEN 22 WHEN 'YXK' THEN 23 END,
    can_reg=0,status=1,deleted=0,update_time=NOW()
WHERE @m23_seed_applied=0
  AND dept_code IN ('YF','JYK','YXK');

-- 2. 医生：既有 12 名完全保留；新增 D013–D041 共 29 名，最终 41 名医生。
-- 儿科、妇科、中医科、口腔科、康复科各补 1 名；12 个新临床科室各补高级+初中级 2 名。
INSERT IGNORE INTO employee(emp_no,name,gender,title,emp_type,dept_id,specialty,phone,status,deleted,create_time,update_time,create_by)
SELECT x.emp_no,x.name,x.gender,x.title,1,d.id,x.specialty,x.phone,1,0,NOW(),NOW(),'m23'
FROM (
    SELECT 'D013' emp_no,'何志明' name,1 gender,'副主任医师' title,'EK' dept,
           '儿童哮喘、反复呼吸道感染与生长发育' specialty,'13800000101' phone UNION ALL
    SELECT 'D014','罗文涛',1,'主治医师','FK','月经失调、多囊卵巢与更年期管理','13800000102' UNION ALL
    SELECT 'D015','苏婉清',2,'主治医师','ZYK','失眠、脾胃虚弱与颈肩痛针灸调理','13800000103' UNION ALL
    SELECT 'D016','莫雅静',2,'副主任医师','KQ','牙周炎、儿童龋齿与缺牙修复','13800000104' UNION ALL
    SELECT 'D017','程远',1,'主治医师','KFK','卒中后康复、颈腰痛与运动损伤训练','13800000105' UNION ALL
    SELECT 'D018','郑海峰',1,'主任医师','XXG','高血压、冠心病与房颤长期管理','13800000106' UNION ALL
    SELECT 'D019','宋佳宁',2,'主治医师','XXG','高血压合并糖尿病、血脂异常与心衰随访','13800000107' UNION ALL
    SELECT 'D020','何静怡',2,'副主任医师','HXK','慢阻肺、支气管哮喘与慢性咳嗽','13800000108' UNION ALL
    SELECT 'D021','韩博',1,'住院医师','HXK','肺部感染、支气管炎与戒烟干预','13800000109' UNION ALL
    SELECT 'D022','赵志远',1,'主任医师','XHK','胃食管反流、幽门螺杆菌与慢性胃炎','13800000110' UNION ALL
    SELECT 'D023','罗欣',2,'主治医师','XHK','肠易激综合征、慢性便秘与脂肪肝管理','13800000111' UNION ALL
    SELECT 'D024','顾晓岚',2,'副主任医师','NFMK','2型糖尿病、甲状腺结节与肥胖管理','13800000112' UNION ALL
    SELECT 'D025','邵明哲',1,'主治医师','NFMK','糖尿病足风险筛查、痛风与骨代谢','13800000113' UNION ALL
    SELECT 'D026','陆明远',1,'主任医师','SJNK','脑卒中随访、头晕头痛与帕金森病','13800000114' UNION ALL
    SELECT 'D027','唐雨晴',2,'主治医师','SJNK','偏头痛、失眠与周围神经病','13800000115' UNION ALL
    SELECT 'D028','程建国',1,'主任医师','GKK','膝髋关节病、骨折术后与脊柱退变','13800000116' UNION ALL
    SELECT 'D029','梁思雨',2,'住院医师','GKK','运动损伤、肩袖损伤与颈肩腰腿痛','13800000117' UNION ALL
    SELECT 'D030','沈雅琴',2,'副主任医师','PFK','湿疹、荨麻疹与银屑病','13800000118' UNION ALL
    SELECT 'D031','温子健',1,'主治医师','PFK','痤疮、脱发与皮肤过敏','13800000119' UNION ALL
    SELECT 'D032','蒋文静',2,'副主任医师','YKK','干眼症、白内障筛查与青光眼随访','13800000120' UNION ALL
    SELECT 'D033','方启明',1,'主治医师','YKK','近视防控、结膜炎与眼底病筛查','13800000121' UNION ALL
    SELECT 'D034','邱志刚',1,'主任医师','EBHK','慢性鼻窦炎、鼻息肉与阻塞性睡眠呼吸暂停','13800000122' UNION ALL
    SELECT 'D035','梁舒雅',2,'主治医师','EBHK','过敏性鼻炎、慢性咽炎与中耳炎','13800000123' UNION ALL
    SELECT 'D036','彭涛',1,'副主任医师','MNWK','前列腺增生、泌尿系结石与尿路感染','13800000124' UNION ALL
    SELECT 'D037','罗雪',2,'住院医师','MNWK','尿失禁、膀胱过度活动与泌尿系感染','13800000125' UNION ALL
    SELECT 'D038','唐晓宁',2,'副主任医师','XLK','焦虑抑郁筛查、睡眠障碍与孕产期情绪','13800000126' UNION ALL
    SELECT 'D039','冯嘉树',1,'主治医师','XLK','青少年情绪、职场压力与失眠认知行为治疗','13800000127' UNION ALL
    SELECT 'D040','林蕙',2,'主任医师','YFBJK','慢病筛查、成人疫苗与老年综合评估','13800000128' UNION ALL
    SELECT 'D041','邓凯文',1,'主治医师','YFBJK','健康体检解读、儿童免疫接种与体重管理','13800000129'
) x
JOIN department d ON d.dept_code=x.dept;

-- 3. 旧账号原号改名，不改密码、不改 user_id；m12 已改为不再重建旧前缀。
UPDATE sys_user SET username='doctor4',update_time=NOW() WHERE @m23_seed_applied=0 AND username='doc04';
UPDATE sys_user SET username='doctor5',update_time=NOW() WHERE @m23_seed_applied=0 AND username='doc05';
UPDATE sys_user SET username='doctor6',update_time=NOW() WHERE @m23_seed_applied=0 AND username='doc06';
UPDATE sys_user SET username='doctor7',update_time=NOW() WHERE @m23_seed_applied=0 AND username='doc07';
UPDATE sys_user SET username='doctor8',update_time=NOW() WHERE @m23_seed_applied=0 AND username='doc08';
UPDATE sys_user SET username='doctor9',update_time=NOW() WHERE @m23_seed_applied=0 AND username='doc09';
UPDATE sys_user SET username='doctor10',update_time=NOW() WHERE @m23_seed_applied=0 AND username='doc10';
UPDATE sys_user SET username='doctor11',update_time=NOW() WHERE @m23_seed_applied=0 AND username='doc11';
UPDATE sys_user SET username='doctor12',update_time=NOW() WHERE @m23_seed_applied=0 AND username='doc12';

UPDATE employee e
JOIN sys_user u ON u.username=CONCAT('doctor',CAST(RIGHT(e.emp_no,2) AS UNSIGNED))
SET e.user_id=u.id, e.update_time=NOW()
WHERE @m23_seed_applied=0
  AND e.emp_no BETWEEN 'D004' AND 'D012' AND e.user_id IS NULL;

-- 4. 新编号账号：给每个临床科室至少 1 名可登录医生。
-- 旧账号固定占用 4–12；新账号在未占用号码中按科室 sort_no 依次取 1、2、3、13…22。
DROP TEMPORARY TABLE IF EXISTS m23_doctor_account_seed;
CREATE TEMPORARY TABLE m23_doctor_account_seed(
    username VARCHAR(64) COLLATE utf8mb4_bin PRIMARY KEY,
    emp_no VARCHAR(32) COLLATE utf8mb4_bin NOT NULL
);
INSERT INTO m23_doctor_account_seed(username,emp_no) VALUES
('doctor1','D003'),('doctor2','D018'),('doctor3','D020'),
('doctor13','D022'),('doctor14','D024'),('doctor15','D026'),('doctor16','D028'),
('doctor17','D030'),('doctor18','D032'),('doctor19','D034'),('doctor20','D036'),
('doctor21','D038'),('doctor22','D040');

INSERT IGNORE INTO sys_user(username,password,real_name,phone,role_id,status,create_time,update_time,create_by,deleted)
SELECT s.username,'$2a$10$4l6AP/icorq1hAJepnecleA7EKafKDA9tGzGdhiQ427xjAogAmyYC',
       e.name,e.phone,r.id,1,NOW(),NOW(),'m23',0
FROM m23_doctor_account_seed s
JOIN employee e ON e.emp_no COLLATE utf8mb4_bin=s.emp_no COLLATE utf8mb4_bin AND e.deleted=0
JOIN sys_role r ON r.role_code='doctor';

UPDATE employee e
JOIN m23_doctor_account_seed s ON s.emp_no COLLATE utf8mb4_bin=e.emp_no COLLATE utf8mb4_bin
JOIN sys_user u ON u.username COLLATE utf8mb4_bin=s.username COLLATE utf8mb4_bin
SET e.user_id=u.id,e.update_time=NOW()
WHERE @m23_seed_applied=0
  AND e.user_id IS NULL AND e.deleted=0;

-- 5. 患者演示账号最终使用 13900000002–13900000010；13900000001 保留既有原账号。
-- 若旧版本 m23 已创建 patient1–patient9，先原号改名再做 INSERT IGNORE，
-- 防止新版本先创建手机号账号、把旧绑定和历史留在 patientN 上形成重复账号。
UPDATE sys_user u SET u.username='13900000002',u.update_time=NOW()
WHERE u.username='patient1' AND NOT EXISTS (SELECT 1 FROM (SELECT id FROM sys_user WHERE username='13900000002') x);
UPDATE sys_user u SET u.username='13900000003',u.update_time=NOW()
WHERE u.username='patient2' AND NOT EXISTS (SELECT 1 FROM (SELECT id FROM sys_user WHERE username='13900000003') x);
UPDATE sys_user u SET u.username='13900000004',u.update_time=NOW()
WHERE u.username='patient3' AND NOT EXISTS (SELECT 1 FROM (SELECT id FROM sys_user WHERE username='13900000004') x);
UPDATE sys_user u SET u.username='13900000005',u.update_time=NOW()
WHERE u.username='patient4' AND NOT EXISTS (SELECT 1 FROM (SELECT id FROM sys_user WHERE username='13900000005') x);
UPDATE sys_user u SET u.username='13900000006',u.update_time=NOW()
WHERE u.username='patient5' AND NOT EXISTS (SELECT 1 FROM (SELECT id FROM sys_user WHERE username='13900000006') x);
UPDATE sys_user u SET u.username='13900000007',u.update_time=NOW()
WHERE u.username='patient6' AND NOT EXISTS (SELECT 1 FROM (SELECT id FROM sys_user WHERE username='13900000007') x);
UPDATE sys_user u SET u.username='13900000008',u.update_time=NOW()
WHERE u.username='patient7' AND NOT EXISTS (SELECT 1 FROM (SELECT id FROM sys_user WHERE username='13900000008') x);
UPDATE sys_user u SET u.username='13900000009',u.update_time=NOW()
WHERE u.username='patient8' AND NOT EXISTS (SELECT 1 FROM (SELECT id FROM sys_user WHERE username='13900000009') x);
UPDATE sys_user u SET u.username='13900000010',u.update_time=NOW()
WHERE u.username='patient9' AND NOT EXISTS (SELECT 1 FROM (SELECT id FROM sys_user WHERE username='13900000010') x);

DROP TEMPORARY TABLE IF EXISTS m23_patient_seed;
CREATE TEMPORARY TABLE m23_patient_seed(
    username VARCHAR(64) COLLATE utf8mb4_bin PRIMARY KEY,
    real_name VARCHAR(64) COLLATE utf8mb4_bin NOT NULL,
    gender TINYINT NOT NULL,
    birthday DATE NOT NULL,
    phone VARCHAR(20) COLLATE utf8mb4_bin NOT NULL,
    address VARCHAR(200) COLLATE utf8mb4_bin,
    allergy_history VARCHAR(255) COLLATE utf8mb4_bin
);
INSERT INTO m23_patient_seed VALUES
('13900000002','张桂兰',2,DATE_SUB(CURDATE(),INTERVAL 78 YEAR),'13900000101','杭州市上城区清吟街 18 号','青霉素过敏'),
('13900000003','周建华',1,DATE_SUB(CURDATE(),INTERVAL 66 YEAR),'13900000102','杭州市拱墅区湖墅南路 76 号','磺胺类药物过敏'),
('13900000004','王晓梅',2,DATE_SUB(CURDATE(),INTERVAL 45 YEAR),'13900000103','杭州市西湖区文二路 42 号',NULL),
('13900000005','李志强',1,DATE_SUB(CURDATE(),INTERVAL 38 YEAR),'13900000104','杭州市滨江区江南大道 91 号',NULL),
('13900000006','陈雨桐',2,DATE_SUB(CURDATE(),INTERVAL 34 YEAR),'13900000105','杭州市余杭区文一西路 120 号',NULL),
('13900000007','赵婉清',2,DATE_SUB(CURDATE(),INTERVAL 34 YEAR),'13900000106','杭州市上城区凤起路 36 号',NULL),
('13900000008','林可欣',2,DATE_SUB(CURDATE(),INTERVAL 27 YEAR),'13900000107','杭州市西湖区古墩路 55 号',NULL),
('13900000009','黄国平',1,DATE_SUB(CURDATE(),INTERVAL 56 YEAR),'13900000108','杭州市拱墅区莫干山路 88 号','青霉素过敏'),
('13900000010','刘秀英',2,DATE_SUB(CURDATE(),INTERVAL 63 YEAR),'13900000109','杭州市上城区江城路 29 号',NULL);

INSERT IGNORE INTO sys_user(username,password,real_name,phone,role_id,status,create_time,update_time,create_by,deleted)
SELECT s.username,'$2a$10$4l6AP/icorq1hAJepnecleA7EKafKDA9tGzGdhiQ427xjAogAmyYC',
       s.real_name,s.phone,r.id,1,NOW(),NOW(),'m23',0
FROM m23_patient_seed s
JOIN sys_role r ON r.role_code='patient';

INSERT INTO patient(name,gender,birthday,phone,address,allergy_history,create_time,update_time,create_by,deleted)
SELECT s.real_name,s.gender,s.birthday,s.phone,s.address,s.allergy_history,NOW(),NOW(),'m23',0
FROM m23_patient_seed s
WHERE NOT EXISTS (SELECT 1 FROM patient p
                  WHERE p.phone COLLATE utf8mb4_bin=s.phone COLLATE utf8mb4_bin AND p.deleted=0);

UPDATE patient p
JOIN m23_patient_seed s ON s.phone COLLATE utf8mb4_bin=p.phone COLLATE utf8mb4_bin
JOIN sys_user u ON u.username COLLATE utf8mb4_bin=s.username COLLATE utf8mb4_bin
JOIN sys_role r ON r.id=u.role_id AND r.role_code='patient'
SET p.user_id=u.id,p.update_time=NOW()
WHERE @m23_seed_applied=0
  AND p.user_id IS NULL AND p.deleted=0;

INSERT IGNORE INTO patient_family(account_user_id,patient_id,relation,is_default,deleted)
SELECT u.id,p.id,'本人',1,0
FROM m23_patient_seed s
JOIN patient p ON p.phone COLLATE utf8mb4_bin=s.phone COLLATE utf8mb4_bin AND p.deleted=0
JOIN sys_user u ON u.username COLLATE utf8mb4_bin=s.username COLLATE utf8mb4_bin AND u.deleted=0;

-- 6. 新医生未来 14 天预置号源：每天至少 1 个时段，29 人按 6 个时段轮转分散。
-- 后续由 ScheduleRenewalJob 按相同绝对日期公式每人每天补 1 个时段，不把历史多时段当模板。
INSERT IGNORE INTO schedule(doctor_id,dept_id,work_date,time_slot,total_num,remain_num,reg_fee,version,status,create_time,deleted)
SELECT e.id,e.dept_id,DATE_ADD(CURDATE(),INTERVAL days.n DAY),slots.slot,
       CASE WHEN e.title IN ('主任医师','副主任医师') THEN 12 ELSE 10 END,
       CASE WHEN e.title IN ('主任医师','副主任医师') THEN 12 ELSE 10 END,
       CASE e.title WHEN '主任医师' THEN 20 WHEN '副主任医师' THEN 15
                    WHEN '主治医师' THEN 10 ELSE 8 END,
       0,1,NOW(),0
FROM employee e
JOIN department d ON d.id=e.dept_id AND d.deleted=0
JOIN (
    SELECT 0 n UNION ALL SELECT 1 UNION ALL SELECT 2 UNION ALL SELECT 3 UNION ALL SELECT 4
    UNION ALL SELECT 5 UNION ALL SELECT 6 UNION ALL SELECT 7 UNION ALL SELECT 8
    UNION ALL SELECT 9 UNION ALL SELECT 10 UNION ALL SELECT 11 UNION ALL SELECT 12 UNION ALL SELECT 13
) days
JOIN (
    SELECT 0 idx,'08:00-09:00' slot UNION ALL SELECT 1,'09:00-10:00'
    UNION ALL SELECT 2,'10:00-11:00' UNION ALL SELECT 3,'14:00-15:00'
    UNION ALL SELECT 4,'15:00-16:00' UNION ALL SELECT 5,'16:00-17:00'
) slots ON slots.idx=MOD(
    TO_DAYS(DATE_ADD(CURDATE(),INTERVAL days.n DAY))+CAST(RIGHT(e.emp_no,2) AS UNSIGNED),6)
WHERE @m23_seed_applied=0
  AND e.emp_type=1 AND e.status=1 AND e.deleted=0 AND e.emp_no BETWEEN 'D013' AND 'D041';

-- 医生/科室被停用或删除后，重跑脚本不能为它们继续生成排班；同步清理尚未被挂号
-- 引用的未来孤儿号源。已有挂号引用的排班保留，避免破坏业务凭据。
DELETE s
FROM schedule s
LEFT JOIN employee e
  ON e.id=s.doctor_id AND e.emp_type=1 AND e.status=1 AND e.deleted=0
LEFT JOIN department d
  ON d.id=s.dept_id AND d.status=1 AND d.deleted=0
WHERE s.deleted=0 AND s.work_date>=CURDATE()
  AND (e.id IS NULL OR d.id IS NULL)
  AND NOT EXISTS (SELECT 1 FROM registration r WHERE r.schedule_id=s.id);

-- 7. 13900000002（原patient1）、13900000003（原patient2）、13900000009（原patient8）
-- 各预置 1 次已完成历史就诊、病历和已出报告，其余新增手机号账号无业务数据。
SET @p1=(SELECT id FROM patient WHERE phone='13900000101' AND deleted=0 ORDER BY id LIMIT 1);
SET @p2=(SELECT id FROM patient WHERE phone='13900000102' AND deleted=0 ORDER BY id LIMIT 1);
SET @p8=(SELECT id FROM patient WHERE phone='13900000108' AND deleted=0 ORDER BY id LIMIT 1);
SET @heart=(SELECT id FROM employee WHERE emp_no='D018' AND deleted=0 LIMIT 1);
SET @endocrinology=(SELECT id FROM employee WHERE emp_no='D024' AND deleted=0 LIMIT 1);
SET @heartDept=(SELECT id FROM department WHERE dept_code='XXG' AND deleted=0 LIMIT 1);
SET @endocrineDept=(SELECT id FROM department WHERE dept_code='NFMK' AND deleted=0 LIMIT 1);
SET @heartAccount=(SELECT id FROM sys_user WHERE username='doctor2' AND deleted=0 LIMIT 1);
SET @endocrineAccount=(SELECT id FROM sys_user WHERE username='doctor14' AND deleted=0 LIMIT 1);
SET @examinerAccount=(SELECT user_id FROM employee WHERE emp_type=4 AND user_id IS NOT NULL AND deleted=0 ORDER BY id LIMIT 1);

INSERT IGNORE INTO schedule(doctor_id,dept_id,work_date,time_slot,total_num,remain_num,reg_fee,version,status,create_time,deleted)
VALUES
(@heart,@heartDept,DATE_SUB(CURDATE(),INTERVAL 120 DAY),'08:00-09:00',12,11,20.00,0,1,DATE_SUB(NOW(),INTERVAL 120 DAY),0),
(@endocrinology,@endocrineDept,DATE_SUB(CURDATE(),INTERVAL 90 DAY),'09:00-10:00',12,11,15.00,0,1,DATE_SUB(NOW(),INTERVAL 90 DAY),0),
(@heart,@heartDept,DATE_SUB(CURDATE(),INTERVAL 60 DAY),'14:00-15:00',12,11,20.00,0,1,DATE_SUB(NOW(),INTERVAL 60 DAY),0);

SET @s1=(SELECT id FROM schedule WHERE doctor_id=@heart AND work_date=DATE_SUB(CURDATE(),INTERVAL 120 DAY) AND time_slot='08:00-09:00' LIMIT 1);
SET @s2=(SELECT id FROM schedule WHERE doctor_id=@endocrinology AND work_date=DATE_SUB(CURDATE(),INTERVAL 90 DAY) AND time_slot='09:00-10:00' LIMIT 1);
SET @s8=(SELECT id FROM schedule WHERE doctor_id=@heart AND work_date=DATE_SUB(CURDATE(),INTERVAL 60 DAY) AND time_slot='14:00-15:00' LIMIT 1);

INSERT IGNORE INTO registration(reg_no,patient_id,doctor_id,dept_id,schedule_id,reg_fee,source,visit_status,
    active_flag,reg_time,checkin_time,queue_no,call_status,completed_time,completed_by,valid_until,reschedule_count,
    create_time,update_time,create_by,deleted)
SELECT 'DEMO-P1-HTN-01',@p1,@heart,@heartDept,@s1,20.00,2,4,1,
       DATE_SUB(NOW(),INTERVAL 120 DAY),DATE_SUB(NOW(),INTERVAL 120 DAY),1,0,
       DATE_ADD(DATE_SUB(NOW(),INTERVAL 120 DAY),INTERVAL 2 HOUR),@heartAccount,
       TIMESTAMP(DATE_ADD(DATE_SUB(CURDATE(),INTERVAL 120 DAY),INTERVAL 6 DAY),'23:59:59'),0,
       DATE_SUB(NOW(),INTERVAL 120 DAY),DATE_SUB(NOW(),INTERVAL 120 DAY),'m23',0
UNION ALL
SELECT 'DEMO-P2-T2DM-01',@p2,@endocrinology,@endocrineDept,@s2,15.00,2,4,1,
       DATE_SUB(NOW(),INTERVAL 90 DAY),DATE_SUB(NOW(),INTERVAL 90 DAY),1,0,
       DATE_ADD(DATE_SUB(NOW(),INTERVAL 90 DAY),INTERVAL 2 HOUR),@endocrineAccount,
       TIMESTAMP(DATE_ADD(DATE_SUB(CURDATE(),INTERVAL 90 DAY),INTERVAL 6 DAY),'23:59:59'),0,
       DATE_SUB(NOW(),INTERVAL 90 DAY),DATE_SUB(NOW(),INTERVAL 90 DAY),'m23',0
UNION ALL
SELECT 'DEMO-P8-PALP-01',@p8,@heart,@heartDept,@s8,20.00,2,4,1,
       DATE_SUB(NOW(),INTERVAL 60 DAY),DATE_SUB(NOW(),INTERVAL 60 DAY),1,0,
       DATE_ADD(DATE_SUB(NOW(),INTERVAL 60 DAY),INTERVAL 2 HOUR),@heartAccount,
       TIMESTAMP(DATE_ADD(DATE_SUB(CURDATE(),INTERVAL 60 DAY),INTERVAL 6 DAY),'23:59:59'),0,
       DATE_SUB(NOW(),INTERVAL 60 DAY),DATE_SUB(NOW(),INTERVAL 60 DAY),'m23',0;

INSERT IGNORE INTO medical_record(reg_id,patient_id,doctor_id,chief_complaint,present_illness,past_history,
    allergy_snapshot,physical_exam,temperature,systolic_bp,diastolic_bp,pulse,diagnosis,diagnosis_code,advice,
    status,signed_time,create_time,update_time,create_by,deleted)
SELECT r.id,r.patient_id,r.doctor_id,'头晕、血压控制不稳 1 周',
       '近 1 周家庭自测血压多在 145/90 mmHg 左右，无胸痛和意识障碍，规律服药但近期睡眠欠佳。',
       '原发性高血压病史 8 年，否认糖尿病史。','青霉素过敏','神志清楚，心肺听诊未见明显异常。',
       36.6,142,88,78,'原发性高血压 2 级','I10.x','低盐饮食，规律监测早晚血压，4 周后复诊评估用药。',
       2,r.completed_time,r.completed_time,r.completed_time,'m23',0
FROM registration r WHERE r.reg_no='DEMO-P1-HTN-01';

INSERT IGNORE INTO medical_record(reg_id,patient_id,doctor_id,chief_complaint,present_illness,past_history,
    allergy_snapshot,physical_exam,temperature,systolic_bp,diastolic_bp,pulse,diagnosis,diagnosis_code,advice,
    status,signed_time,create_time,update_time,create_by,deleted)
SELECT r.id,r.patient_id,r.doctor_id,'口干、餐后血糖升高 2 周',
       '近期复查空腹血糖 6.8 mmol/L，餐后 2 小时血糖偏高，无明显多饮多尿。',
       '2 型糖尿病病史 5 年，磺胺类药物过敏。',NULL,'体型偏胖，双下肢无水肿，足背动脉搏动可。',
       36.5,128,82,76,'2 型糖尿病','E11.9','控制精制碳水摄入，记录空腹及餐后血糖，3 个月复查糖化血红蛋白。',
       2,r.completed_time,r.completed_time,r.completed_time,'m23',0
FROM registration r WHERE r.reg_no='DEMO-P2-T2DM-01';

INSERT IGNORE INTO medical_record(reg_id,patient_id,doctor_id,chief_complaint,present_illness,past_history,
    allergy_snapshot,physical_exam,temperature,systolic_bp,diastolic_bp,pulse,diagnosis,diagnosis_code,advice,
    status,signed_time,create_time,update_time,create_by,deleted)
SELECT r.id,r.patient_id,r.doctor_id,'阵发性心悸伴乏力 3 天',
       '劳累后出现心悸，每次持续数分钟，休息后缓解，无晕厥。',
       '高血压病史 5 年，青霉素过敏。',NULL,'心律不齐，未闻及明显病理性杂音。',
       36.6,136,84,82,'阵发性心悸待查','R00.2','避免咖啡因和熬夜，完善心电图及心脏彩超，如症状加重及时就诊。',
       2,r.completed_time,r.completed_time,r.completed_time,'m23',0
FROM registration r WHERE r.reg_no='DEMO-P8-PALP-01';

INSERT IGNORE INTO exam_order(order_no,reg_id,record_id,patient_id,doctor_id,total_amount,status,
    ordered_time,paid_time,reported_time,doctor_reviewed_time,doctor_reviewed_by,source,create_time,update_time,create_by,deleted)
SELECT 'DEMO-P1-EXAM-01',r.id,m.id,r.patient_id,r.doctor_id,
       (SELECT SUM(i.price) FROM exam_item i WHERE i.item_code IN ('LAB-CBC','LAB-LIPID','ECG-12') AND i.deleted=0),
       4,r.completed_time,r.completed_time,DATE_ADD(r.completed_time,INTERVAL 1 HOUR),
       DATE_ADD(r.completed_time,INTERVAL 1 HOUR),r.doctor_id,'医生开单',r.completed_time,
       DATE_ADD(r.completed_time,INTERVAL 1 HOUR),'m23',0
FROM registration r JOIN medical_record m ON m.reg_id=r.id WHERE r.reg_no='DEMO-P1-HTN-01';

INSERT IGNORE INTO exam_order(order_no,reg_id,record_id,patient_id,doctor_id,total_amount,status,
    ordered_time,paid_time,reported_time,doctor_reviewed_time,doctor_reviewed_by,source,create_time,update_time,create_by,deleted)
SELECT 'DEMO-P2-EXAM-01',r.id,m.id,r.patient_id,r.doctor_id,
       (SELECT SUM(i.price) FROM exam_item i WHERE i.item_code IN ('LAB-GLU','LAB-HBA1C','LAB-RENAL') AND i.deleted=0),
       4,r.completed_time,r.completed_time,DATE_ADD(r.completed_time,INTERVAL 1 HOUR),
       DATE_ADD(r.completed_time,INTERVAL 1 HOUR),r.doctor_id,'医生开单',r.completed_time,
       DATE_ADD(r.completed_time,INTERVAL 1 HOUR),'m23',0
FROM registration r JOIN medical_record m ON m.reg_id=r.id WHERE r.reg_no='DEMO-P2-T2DM-01';

INSERT IGNORE INTO exam_order(order_no,reg_id,record_id,patient_id,doctor_id,total_amount,status,
    ordered_time,paid_time,reported_time,doctor_reviewed_time,doctor_reviewed_by,source,create_time,update_time,create_by,deleted)
SELECT 'DEMO-P8-EXAM-01',r.id,m.id,r.patient_id,r.doctor_id,
       (SELECT SUM(i.price) FROM exam_item i WHERE i.item_code IN ('ECG-12','US-ECHO') AND i.deleted=0),
       4,r.completed_time,r.completed_time,DATE_ADD(r.completed_time,INTERVAL 1 HOUR),
       DATE_ADD(r.completed_time,INTERVAL 1 HOUR),r.doctor_id,'医生开单',r.completed_time,
       DATE_ADD(r.completed_time,INTERVAL 1 HOUR),'m23',0
FROM registration r JOIN medical_record m ON m.reg_id=r.id WHERE r.reg_no='DEMO-P8-PALP-01';

INSERT INTO exam_order_item(order_id,item_id,item_name,price,unit,reference_range,result_value,result_unit,
    abnormal_flag,conclusion,examiner_id,examined_time,reported_time,status,create_time,update_time,create_by,deleted)
SELECT eo.id,i.id,i.item_name,i.price,i.unit,i.reference_range,
       CASE i.item_code WHEN 'LAB-CBC' THEN '5.8' WHEN 'LAB-LIPID' THEN '5.8' WHEN 'ECG-12' THEN '正常' END,
       CASE i.item_code WHEN 'LAB-CBC' THEN '×10^9/L' WHEN 'LAB-LIPID' THEN 'mmol/L' WHEN 'ECG-12' THEN '次/分' END,
       CASE i.item_code WHEN 'LAB-LIPID' THEN 1 ELSE 0 END,
       CASE i.item_code WHEN 'LAB-CBC' THEN '白细胞及分类未见异常'
            WHEN 'LAB-LIPID' THEN '总胆固醇轻度升高，建议控制饮食后复查'
            WHEN 'ECG-12' THEN '窦性心律，未见明显 ST-T 改变' END,
       @examinerAccount,eo.reported_time,eo.reported_time,3,eo.reported_time,eo.reported_time,'m23',0
FROM exam_order eo JOIN exam_item i ON i.item_code IN ('LAB-CBC','LAB-LIPID','ECG-12')
WHERE eo.order_no='DEMO-P1-EXAM-01'
  AND NOT EXISTS (SELECT 1 FROM exam_order_item oi WHERE oi.order_id=eo.id AND oi.item_id=i.id);

INSERT INTO exam_order_item(order_id,item_id,item_name,price,unit,reference_range,result_value,result_unit,
    abnormal_flag,conclusion,examiner_id,examined_time,reported_time,status,create_time,update_time,create_by,deleted)
SELECT eo.id,i.id,i.item_name,i.price,i.unit,i.reference_range,
       CASE i.item_code WHEN 'LAB-GLU' THEN '6.8' WHEN 'LAB-HBA1C' THEN '6.9' WHEN 'LAB-RENAL' THEN '78' END,
       CASE i.item_code WHEN 'LAB-GLU' THEN 'mmol/L' WHEN 'LAB-HBA1C' THEN '%' WHEN 'LAB-RENAL' THEN 'μmol/L' END,
       CASE i.item_code WHEN 'LAB-GLU' THEN 1 WHEN 'LAB-HBA1C' THEN 1 ELSE 0 END,
       CASE i.item_code WHEN 'LAB-GLU' THEN '空腹血糖轻度升高'
            WHEN 'LAB-HBA1C' THEN '糖化血红蛋白高于目标范围'
            WHEN 'LAB-RENAL' THEN '肾功能未见异常' END,
       @examinerAccount,eo.reported_time,eo.reported_time,3,eo.reported_time,eo.reported_time,'m23',0
FROM exam_order eo JOIN exam_item i ON i.item_code IN ('LAB-GLU','LAB-HBA1C','LAB-RENAL')
WHERE eo.order_no='DEMO-P2-EXAM-01'
  AND NOT EXISTS (SELECT 1 FROM exam_order_item oi WHERE oi.order_id=eo.id AND oi.item_id=i.id);

INSERT INTO exam_order_item(order_id,item_id,item_name,price,unit,reference_range,result_value,result_unit,
    abnormal_flag,conclusion,examiner_id,examined_time,reported_time,status,create_time,update_time,create_by,deleted)
SELECT eo.id,i.id,i.item_name,i.price,i.unit,i.reference_range,
       CASE i.item_code WHEN 'ECG-12' THEN '偶发房性早搏' WHEN 'US-ECHO' THEN '左室舒张功能轻度减低' END,
       CASE i.item_code WHEN 'ECG-12' THEN '次/分' WHEN 'US-ECHO' THEN '—' END,
       3,
       CASE i.item_code WHEN 'ECG-12' THEN '窦性心律，偶发房性早搏，建议结合动态心电图随访'
            WHEN 'US-ECHO' THEN '各房室腔大小正常，左室舒张功能轻度减低，建议控制血压后复查' END,
       @examinerAccount,eo.reported_time,eo.reported_time,3,eo.reported_time,eo.reported_time,'m23',0
FROM exam_order eo JOIN exam_item i ON i.item_code IN ('ECG-12','US-ECHO')
WHERE eo.order_no='DEMO-P8-EXAM-01'
  AND NOT EXISTS (SELECT 1 FROM exam_order_item oi WHERE oi.order_id=eo.id AND oi.item_id=i.id);

DROP TEMPORARY TABLE IF EXISTS m23_doctor_account_seed;
DROP TEMPORARY TABLE IF EXISTS m23_patient_seed;

INSERT INTO operation_audit_log
(module_code,action_code,biz_type,biz_id,biz_no,operator_id,operator_name,
 summary,before_data,after_data,create_time,deleted)
SELECT 'SYSTEM','M23_SEED_APPLIED','MIGRATION',NULL,'m23',NULL,'系统',
       '科室、医生与演示账号扩充迁移完成','未记录迁移标记',
       '后续重跑只补缺，不覆盖人工调整或复活已删种子',NOW(),0
FROM DUAL
WHERE NOT EXISTS (
    SELECT 1 FROM operation_audit_log a
    WHERE a.deleted=0 AND a.module_code='SYSTEM'
      AND a.action_code='M23_SEED_APPLIED' AND a.biz_no='m23'
);
SET @m23_seed_applied=NULL;
