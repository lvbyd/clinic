USE clinic;
SET NAMES utf8mb4;

-- 仅替换 m10 的演示占位信息，保留后台已维护的机构资料。
-- 机构名称、地址及咨询电话均为虚构演示数据，详见 m38_hospital_name.sql。
UPDATE hospital_info
SET hospital_name = '阳光社区卫生服务中心',
    subtitle = '居民身边的社区门诊与健康服务',
    level_name = '基层医疗卫生机构',
    introduction = '阳光社区卫生服务中心面向周边社区居民提供常见病诊疗、慢病管理、健康咨询与药房便民服务。本系统展示的科室、医生、号源及业务记录均为演示数据，仅供功能展示与教学使用。',
    address = '示例市阳光路108号',
    phone = '000-00008888',
    emergency_phone = NULL
WHERE id = 1 AND deleted = 0
  AND hospital_name = '社区卫生服务中心'
  AND subtitle = '居民身边的健康守门人'
  AND address = '地址请以医院最新公告为准'
  AND phone = '请管理员在后台维护咨询电话'
  AND emergency_phone = '请管理员在后台维护值班电话';
