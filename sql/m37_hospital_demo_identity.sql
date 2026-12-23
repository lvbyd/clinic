USE clinic;
SET NAMES utf8mb4;

-- 仅替换 m10 的演示占位信息，保留后台已维护的机构资料。
-- 机构名称、地址及咨询电话来源：北京协和医院官网患者版。
-- https://www.pumch.cn/patient.html
UPDATE hospital_info
SET hospital_name = '北京协和医院（东单院区）',
    subtitle = '门诊管理系统演示 · 机构联系资料取自公开信息',
    level_name = '三级甲等综合医院',
    introduction = '本页面采用北京协和医院东单院区公开联系资料展示系统功能。科室、医生、号源及业务记录均为演示数据。',
    address = '北京市东城区帅府园一号',
    phone = '010-69151188',
    emergency_phone = NULL
WHERE id = 1 AND deleted = 0
  AND hospital_name = '社区卫生服务中心'
  AND subtitle = '居民身边的健康守门人'
  AND address = '地址请以医院最新公告为准'
  AND phone = '请管理员在后台维护咨询电话'
  AND emergency_phone = '请管理员在后台维护值班电话';
