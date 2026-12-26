USE clinic;
SET NAMES utf8mb4;

-- 将默认演示机构资料统一为虚构的「阳光社区卫生服务中心」。
-- 仅替换 m10 默认占位行或旧版 m37 写入的预设资料，保留后台已维护的机构资料。
UPDATE hospital_info
SET hospital_name = '阳光社区卫生服务中心',
    subtitle = '居民身边的社区门诊与健康服务',
    level_name = '基层医疗卫生机构',
    introduction = '阳光社区卫生服务中心面向周边社区居民提供常见病诊疗、慢病管理、健康咨询与药房便民服务。本系统展示的科室、医生、号源及业务记录均为演示数据，仅供功能展示与教学使用。',
    address = '示例市阳光路108号',
    phone = '000-00008888',
    emergency_phone = NULL
WHERE id = 1 AND deleted = 0
  AND (
      (
          hospital_name = '社区卫生服务中心'
          AND subtitle = '居民身边的健康守门人'
          AND address = '地址请以医院最新公告为准'
          AND phone = '请管理员在后台维护咨询电话'
          AND emergency_phone = '请管理员在后台维护值班电话'
      )
      OR (
          subtitle = '门诊管理系统演示 · 机构联系资料取自公开信息'
          AND level_name = '三级甲等综合医院'
          AND emergency_phone IS NULL
          AND SHA2(hospital_name, 256) = 'f16a7c0f213fb8387f56572000e755b2e9f927caaeecc12d7bb78f9f21087f76'
          AND SHA2(address, 256) = 'cb09fece94d8121cdfd06e5edd7d12e79098afdd150932d542138b9931770bcb'
          AND SHA2(phone, 256) = '37992a1ccce6a2fddfc09779ec4e12918781102f1db30b6c06afa9427502c932'
      )
  );
