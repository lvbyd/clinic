USE clinic;
SET NAMES utf8mb4;

CREATE TABLE IF NOT EXISTS hospital_info (
    id               BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    hospital_name    VARCHAR(128) NOT NULL COMMENT '医院名称',
    subtitle         VARCHAR(128) DEFAULT NULL COMMENT '宣传副标题',
    level_name       VARCHAR(64)  DEFAULT NULL COMMENT '机构等级或类型',
    address          VARCHAR(255) DEFAULT NULL COMMENT '地址',
    phone            VARCHAR(32)  DEFAULT NULL COMMENT '咨询电话',
    emergency_phone  VARCHAR(32)  DEFAULT NULL COMMENT '急诊或值班电话',
    service_hours    VARCHAR(255) DEFAULT NULL COMMENT '门诊服务时间',
    registration_hours VARCHAR(255) DEFAULT NULL COMMENT '挂号缴费时间',
    introduction     TEXT         DEFAULT NULL COMMENT '医院简介',
    features         TEXT         DEFAULT NULL COMMENT '特色服务，每行一项',
    transport        VARCHAR(500) DEFAULT NULL COMMENT '交通指引',
    update_time      DATETIME     DEFAULT NULL,
    deleted          TINYINT      NOT NULL DEFAULT 0,
    PRIMARY KEY (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '医院基础介绍';

CREATE TABLE IF NOT EXISTS hospital_announcement (
    id             BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    notice_code    VARCHAR(32)  NOT NULL COMMENT '公告编码',
    title          VARCHAR(128) NOT NULL COMMENT '公告标题',
    category       VARCHAR(32)  NOT NULL DEFAULT '医院公告' COMMENT '公告分类',
    summary        VARCHAR(500) DEFAULT NULL COMMENT '摘要',
    content        TEXT         NOT NULL COMMENT '公告正文',
    is_top         TINYINT      NOT NULL DEFAULT 0 COMMENT '是否置顶',
    publish_status TINYINT      NOT NULL DEFAULT 1 COMMENT '1草稿 2已发布',
    publish_time   DATETIME     DEFAULT NULL COMMENT '发布时间',
    expire_time    DATETIME     DEFAULT NULL COMMENT '失效时间',
    create_time    DATETIME     DEFAULT NULL,
    update_time    DATETIME     DEFAULT NULL,
    create_by      VARCHAR(64)  DEFAULT NULL,
    deleted        TINYINT      NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_hospital_notice_code (notice_code),
    KEY idx_notice_publish (publish_status, is_top, publish_time),
    KEY idx_notice_expire (expire_time)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '医院公告';

INSERT IGNORE INTO hospital_info (
    id, hospital_name, subtitle, level_name, address, phone, emergency_phone,
    service_hours, registration_hours, introduction, features, transport, deleted
) VALUES (
    1,
    '社区卫生服务中心',
    '居民身边的健康守门人',
    '基层医疗卫生机构',
    '地址请以医院最新公告为准',
    '请管理员在后台维护咨询电话',
    '请管理员在后台维护值班电话',
    '周一至周日 00:00-24:00 全天开放（演示系统全天可挂号）',
    '挂号与缴费时间：全天 00:00-24:00',
    '本中心面向社区居民提供常见病和多发病诊疗、健康管理、慢病随访、合理用药指导等基础医疗服务。中心坚持“以患者为中心”，通过门诊、药房、收费和患者自助服务的一体化流程，为居民提供连续、便捷、安全的社区卫生服务。',
    '全科门诊\n慢病健康管理\n用药咨询与药房服务\n患者自助挂号、缴费与处方查询',
    '请从医院门诊入口进入，就诊前可先查看最新门诊公告。',
    0
);

INSERT IGNORE INTO hospital_announcement (
    notice_code, title, category, summary, content, is_top, publish_status, publish_time, deleted
) VALUES
(
    'NOTICE-001',
    '冬季呼吸道疾病就诊提醒',
    '就医服务',
    '出现持续发热、呼吸困难或症状加重时，请及时到医疗机构就诊。',
    '近期气温变化较大，呼吸道疾病进入高发期。建议居民注意保暖、勤通风、规范佩戴口罩。若出现持续高热、胸闷、呼吸困难或原有基础疾病明显加重，请及时就医。就诊时请如实告知近期症状、用药情况和药物过敏史。',
    1, 2, NOW(), 0
),
(
    'NOTICE-002',
    '门诊服务时间提示',
    '门诊公告',
    '门诊与挂号缴费全天开放，节假日安排以最新通知为准。',
    '中心普通门诊与挂号缴费服务时间原则上为周一至周日 00:00-24:00 全天开放，线上号源按 1 小时一个时段提供，夜间时段同样可以挂号、缴费、签到与接诊。法定节假日、系统维护或临时调整期间，服务时间可能发生变化，请以医院最新公告为准。',
    0, 2, DATE_SUB(NOW(), INTERVAL 2 DAY), 0
),
(
    'NOTICE-003',
    '线上缴费与退费流程说明',
    '便民服务',
    '患者可在线缴费、查看取药状态，并通过平台申请退费审核。',
    '患者完成在线缴费后，可在“缴费取药”中查看“待取药”或“已取药”状态。需要退费时，请选择对应缴费记录提交退费原因，申请将交由收费工作人员审核。审核通过后，系统将根据处方是否已经发药，同步办理退费或退药退费。',
    0, 2, DATE_SUB(NOW(), INTERVAL 4 DAY), 0
);
