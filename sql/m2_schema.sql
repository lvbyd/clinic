USE clinic;

CREATE TABLE IF NOT EXISTS department (
    id          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    dept_code   VARCHAR(32)  NOT NULL COMMENT '科室编码',
    dept_name   VARCHAR(64)  NOT NULL COMMENT '科室名称',
    location    VARCHAR(64)  DEFAULT NULL COMMENT '位置',
    phone       VARCHAR(20)  DEFAULT NULL COMMENT '联系电话',
    can_reg     TINYINT      NOT NULL DEFAULT 1 COMMENT '1可挂号 0不可',
    sort_no     INT          NOT NULL DEFAULT 0 COMMENT '排序',
    status      TINYINT      NOT NULL DEFAULT 1 COMMENT '1启用 0停用',
    create_time DATETIME     DEFAULT NULL,
    update_time DATETIME     DEFAULT NULL,
    create_by   VARCHAR(64)  DEFAULT NULL,
    deleted     TINYINT      NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_dept_code (dept_code),
    KEY idx_status (status)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '科室表';

CREATE TABLE IF NOT EXISTS employee (
    id          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    emp_no      VARCHAR(32)  NOT NULL COMMENT '工号',
    name        VARCHAR(64)  NOT NULL COMMENT '姓名',
    gender      TINYINT      DEFAULT 1 COMMENT '1男 2女',
    title       VARCHAR(32)  DEFAULT NULL COMMENT '职称',
    emp_type    TINYINT      NOT NULL COMMENT '1医生 2药师 3收费员',
    dept_id     BIGINT       DEFAULT NULL COMMENT '科室ID',
    specialty   VARCHAR(128) DEFAULT NULL COMMENT '擅长/专长',
    phone       VARCHAR(20)  DEFAULT NULL,
    user_id     BIGINT       DEFAULT NULL COMMENT '关联登录账号',
    status      TINYINT      NOT NULL DEFAULT 1,
    create_time DATETIME     DEFAULT NULL,
    update_time DATETIME     DEFAULT NULL,
    create_by   VARCHAR(64)  DEFAULT NULL,
    deleted     TINYINT      NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_emp_no (emp_no),
    KEY idx_dept_id (dept_id),
    KEY idx_user_id (user_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '职工表';

CREATE TABLE IF NOT EXISTS patient (
    id              BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    name            VARCHAR(64)  NOT NULL COMMENT '姓名',
    gender          TINYINT      DEFAULT 1 COMMENT '1男 2女',
    birthday        DATE         DEFAULT NULL COMMENT '出生日期',
    id_card         VARCHAR(18)  DEFAULT NULL COMMENT '身份证号',
    phone           VARCHAR(20)  DEFAULT NULL COMMENT '手机号',
    address         VARCHAR(200) DEFAULT NULL COMMENT '住址',
    allergy_history VARCHAR(255) DEFAULT NULL COMMENT '过敏史',
    create_time     DATETIME     DEFAULT NULL,
    update_time     DATETIME     DEFAULT NULL,
    create_by       VARCHAR(64)  DEFAULT NULL,
    deleted         TINYINT      NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_id_card (id_card),
    KEY idx_phone (phone)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '患者表';

CREATE TABLE IF NOT EXISTS medicine (
    id           BIGINT        NOT NULL AUTO_INCREMENT COMMENT '主键',
    med_code     VARCHAR(32)   NOT NULL COMMENT '药品编码',
    med_name     VARCHAR(64)   NOT NULL COMMENT '药品名称',
    generic_name VARCHAR(64)   DEFAULT NULL COMMENT '通用名',
    spec         VARCHAR(64)   DEFAULT NULL COMMENT '规格',
    unit         VARCHAR(16)   DEFAULT NULL COMMENT '单位',
    type         VARCHAR(32)   DEFAULT NULL COMMENT '分类',
    price        DECIMAL(10, 2) NOT NULL DEFAULT 0.00 COMMENT '单价',
    warn_stock   INT           NOT NULL DEFAULT 10 COMMENT '库存预警值',
    stock_total  INT           NOT NULL DEFAULT 0 COMMENT '汇总库存',
    status       TINYINT       NOT NULL DEFAULT 1,
    create_time  DATETIME      DEFAULT NULL,
    update_time  DATETIME      DEFAULT NULL,
    create_by    VARCHAR(64)   DEFAULT NULL,
    deleted      TINYINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_med_code (med_code),
    KEY idx_med_name (med_name)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '药品表';

INSERT IGNORE INTO department (dept_code, dept_name, location, phone, can_reg, sort_no, status, deleted)
VALUES ('NK', '内科', '门诊楼 1 层 101', '0571-88001001', 1, 1, 1, 0),
       ('WK', '外科', '门诊楼 1 层 102', '0571-88001002', 1, 2, 1, 0),
       ('EK', '儿科', '门诊楼 2 层 201', '0571-88001003', 1, 3, 1, 0),
       ('YF', '药房', '门诊楼 1 层 105', '0571-88001004', 0, 9, 1, 0);

INSERT IGNORE INTO employee (emp_no, name, gender, title, emp_type, dept_id, specialty, phone, status, deleted)
VALUES ('D001', '王建国', 1, '主任医师', 1, (SELECT id FROM department WHERE dept_code = 'NK'), '高血压、糖尿病', '13800000001', 1, 0),
       ('D002', '赵敏', 2, '副主任医师', 1, (SELECT id FROM department WHERE dept_code = 'WK'), '外伤处理、清创缝合', '13800000002', 1, 0),
       ('D003', '孙丽', 2, '主治医师', 1, (SELECT id FROM department WHERE dept_code = 'EK'), '小儿呼吸道感染', '13800000003', 1, 0),
       ('P001', '李秀兰', 2, '主管药师', 2, (SELECT id FROM department WHERE dept_code = 'YF'), '处方审核', '13800000004', 1, 0),
       ('C001', '张伟', 1, '收费员', 3, NULL, NULL, '13800000005', 1, 0);

INSERT IGNORE INTO medicine (med_code, med_name, generic_name, spec, unit, type, price, warn_stock, stock_total, status, deleted)
VALUES ('M001', '阿莫西林胶囊', '阿莫西林', '0.25g*24粒', '盒', '抗生素', 12.50, 20, 0, 1, 0),
       ('M002', '布洛芬缓释胶囊', '布洛芬', '0.3g*20粒', '盒', '解热镇痛', 18.00, 20, 0, 1, 0),
       ('M003', '复方甘草片', '复方甘草', '100片', '瓶', '镇咳祛痰', 9.80, 15, 0, 1, 0),
       ('M004', '蒙脱石散', '蒙脱石', '3g*10袋', '盒', '止泻', 15.60, 15, 0, 1, 0);

INSERT IGNORE INTO patient (name, gender, birthday, id_card, phone, address, allergy_history, deleted)
VALUES ('陈国强', 1, '1985-03-12', '330102198503120011', '13900000001', '杭州市上城区解放路 12 号', '青霉素过敏', 0),
       ('刘芳', 2, '1992-07-25', '330102199207250022', '13900000002', '杭州市西湖区文三路 88 号', NULL, 0);
