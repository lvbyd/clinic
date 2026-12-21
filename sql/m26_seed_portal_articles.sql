USE clinic;
SET NAMES utf8mb4;

-- 门户「服务动态与就医提醒」分类种子补齐（可重复执行，按标题与编码双幂等）
-- 内容原文入库；发布时间按最近 30 天内错开；仅「门诊时间说明」置顶。

INSERT INTO hospital_announcement (
    notice_code, title, category, summary, content, is_top, publish_status, publish_time, deleted
)
SELECT
    'SRV-BOOKING-FLOW',
    '预约挂号流程说明',
    '就医服务',
    '线上选科室医生、缴费锁定号源、就诊日签到，三步完成挂号。',
    '第一步，登录患者端进入「预约挂号」，选择科室、医生与就诊日期时段，确认号源后提交挂号。第二步，在 30 分钟内完成挂号费缴费，缴费成功后挂号在号源日起 7 天内有效；超时未缴费系统自动取消并释放号源，需重新挂号。第三步，就诊当天到院后在患者端或挂号收费窗口签到，按叫号顺序就诊。有效期内未到院的，可在患者端改期（最多 2 次）或由医生在爽约名单中补接诊。',
    0, 2, DATE_SUB(NOW(), INTERVAL 2 DAY), 0
WHERE NOT EXISTS (
    SELECT 1 FROM hospital_announcement
    WHERE (title = '预约挂号流程说明' AND deleted = 0) OR notice_code = 'SRV-BOOKING-FLOW'
);

UPDATE hospital_announcement
SET category = '就医服务',
    summary = '线上选科室医生、缴费锁定号源、就诊日签到，三步完成挂号。',
    content = '第一步，登录患者端进入「预约挂号」，选择科室、医生与就诊日期时段，确认号源后提交挂号。第二步，在 30 分钟内完成挂号费缴费，缴费成功后挂号在号源日起 7 天内有效；超时未缴费系统自动取消并释放号源，需重新挂号。第三步，就诊当天到院后在患者端或挂号收费窗口签到，按叫号顺序就诊。有效期内未到院的，可在患者端改期（最多 2 次）或由医生在爽约名单中补接诊。',
    is_top = 0,
    publish_status = 2,
    publish_time = DATE_SUB(NOW(), INTERVAL 2 DAY),
    expire_time = NULL
WHERE deleted = 0 AND (notice_code = 'SRV-BOOKING-FLOW' OR title = '预约挂号流程说明');

INSERT INTO hospital_announcement (
    notice_code, title, category, summary, content, is_top, publish_status, publish_time, deleted
)
SELECT
    'SRV-CHECKIN-QUEUE',
    '签到与叫号说明',
    '就医服务',
    '就诊当天签到后进入候诊队列，按签到顺序叫号。',
    '挂号缴费成功后，请在就诊当天到院签到：患者端「我的挂号」点击签到，或到挂号收费窗口人工签到。签到成功即进入当日候诊队列，医生端按签到顺序叫号，患者端消息中心会收到就诊提醒。未签到直接到诊室无法接诊；迟到签到排在当前队列之后。号源日当天未到院但仍在 7 天有效期内的，可改期或联系医生补接诊。',
    0, 2, DATE_SUB(NOW(), INTERVAL 6 DAY), 0
WHERE NOT EXISTS (
    SELECT 1 FROM hospital_announcement
    WHERE (title = '签到与叫号说明' AND deleted = 0) OR notice_code = 'SRV-CHECKIN-QUEUE'
);

UPDATE hospital_announcement
SET category = '就医服务',
    summary = '就诊当天签到后进入候诊队列，按签到顺序叫号。',
    content = '挂号缴费成功后，请在就诊当天到院签到：患者端「我的挂号」点击签到，或到挂号收费窗口人工签到。签到成功即进入当日候诊队列，医生端按签到顺序叫号，患者端消息中心会收到就诊提醒。未签到直接到诊室无法接诊；迟到签到排在当前队列之后。号源日当天未到院但仍在 7 天有效期内的，可改期或联系医生补接诊。',
    is_top = 0,
    publish_status = 2,
    publish_time = DATE_SUB(NOW(), INTERVAL 6 DAY),
    expire_time = NULL
WHERE deleted = 0 AND (notice_code = 'SRV-CHECKIN-QUEUE' OR title = '签到与叫号说明');

INSERT INTO hospital_announcement (
    notice_code, title, category, summary, content, is_top, publish_status, publish_time, deleted
)
SELECT
    'SRV-PAY-DISPENSE',
    '缴费取药指南',
    '就医服务',
    '挂号费、检查费、药费统一在患者端缴费，缴费后到药房取药。',
    '医生开具检查或处方后，患者端「缴费取药」会汇总待缴费用（挂号费、检查费、药费分开列示），在线缴费成功后：检查项目凭缴费记录到检验科/影像科检查，报告出具后在患者端「检查报告」查看并收到消息提醒；药品到药房窗口凭处方取药，药师核对后发药并交代用法用量。需要退费的到挂号收费窗口办理，退费需审核后原路退回。',
    0, 2, DATE_SUB(NOW(), INTERVAL 10 DAY), 0
WHERE NOT EXISTS (
    SELECT 1 FROM hospital_announcement
    WHERE (title = '缴费取药指南' AND deleted = 0) OR notice_code = 'SRV-PAY-DISPENSE'
);

UPDATE hospital_announcement
SET category = '就医服务',
    summary = '挂号费、检查费、药费统一在患者端缴费，缴费后到药房取药。',
    content = '医生开具检查或处方后，患者端「缴费取药」会汇总待缴费用（挂号费、检查费、药费分开列示），在线缴费成功后：检查项目凭缴费记录到检验科/影像科检查，报告出具后在患者端「检查报告」查看并收到消息提醒；药品到药房窗口凭处方取药，药师核对后发药并交代用法用量。需要退费的到挂号收费窗口办理，退费需审核后原路退回。',
    is_top = 0,
    publish_status = 2,
    publish_time = DATE_SUB(NOW(), INTERVAL 10 DAY),
    expire_time = NULL
WHERE deleted = 0 AND (notice_code = 'SRV-PAY-DISPENSE' OR title = '缴费取药指南');

INSERT INTO hospital_announcement (
    notice_code, title, category, summary, content, is_top, publish_status, publish_time, deleted
)
SELECT
    'ANN-HOURS',
    '门诊时间说明',
    '门诊公告',
    '周一至周日 00:00–24:00 全天开诊，挂号缴费全天可办。',
    '本中心门诊时间为周一至周日 00:00–24:00 全天开放，挂号与缴费服务时间同为全天；线上号源按 1 小时一个时段提供，从 00:00-01:00 到 23:00-24:00 共 24 个时段，夜间时段挂号缴费后同样可以签到与接诊。挂号缴费成功后 7 天内有效。急症请直接到全科诊室或拨打 120。节假日排班以门诊公告最新通知为准。',
    1, 2, DATE_SUB(NOW(), INTERVAL 1 DAY), 0
WHERE NOT EXISTS (
    SELECT 1 FROM hospital_announcement
    WHERE (title = '门诊时间说明' AND deleted = 0) OR notice_code = 'ANN-HOURS'
);

UPDATE hospital_announcement
SET category = '门诊公告',
    summary = '周一至周日 00:00–24:00 全天开诊，挂号缴费全天可办。',
    content = '本中心门诊时间为周一至周日 00:00–24:00 全天开放，挂号与缴费服务时间同为全天；线上号源按 1 小时一个时段提供，从 00:00-01:00 到 23:00-24:00 共 24 个时段，夜间时段挂号缴费后同样可以签到与接诊。挂号缴费成功后 7 天内有效。急症请直接到全科诊室或拨打 120。节假日排班以门诊公告最新通知为准。',
    is_top = 1,
    publish_status = 2,
    publish_time = DATE_SUB(NOW(), INTERVAL 1 DAY),
    expire_time = NULL
WHERE deleted = 0 AND (notice_code = 'ANN-HOURS' OR title = '门诊时间说明');

INSERT INTO hospital_announcement (
    notice_code, title, category, summary, content, is_top, publish_status, publish_time, deleted
)
SELECT
    'ANN-HOLIDAY',
    '节假日排班安排',
    '门诊公告',
    '节假日期间全科、内科、儿科正常开诊，其余科室轮休。',
    '法定节假日期间，本中心全科医疗科、内科、儿科正常开诊，药房、检验科同步值班；其余临床科室轮休，线上号源将提前关闭。已预约节假日号源的患者不受影响，按原时间签到就诊。节后首个工作日恢复全部科室门诊。',
    0, 2, DATE_SUB(NOW(), INTERVAL 14 DAY), 0
WHERE NOT EXISTS (
    SELECT 1 FROM hospital_announcement
    WHERE (title = '节假日排班安排' AND deleted = 0) OR notice_code = 'ANN-HOLIDAY'
);

UPDATE hospital_announcement
SET category = '门诊公告',
    summary = '节假日期间全科、内科、儿科正常开诊，其余科室轮休。',
    content = '法定节假日期间，本中心全科医疗科、内科、儿科正常开诊，药房、检验科同步值班；其余临床科室轮休，线上号源将提前关闭。已预约节假日号源的患者不受影响，按原时间签到就诊。节后首个工作日恢复全部科室门诊。',
    is_top = 0,
    publish_status = 2,
    publish_time = DATE_SUB(NOW(), INTERVAL 14 DAY),
    expire_time = NULL
WHERE deleted = 0 AND (notice_code = 'ANN-HOLIDAY' OR title = '节假日排班安排');

INSERT INTO hospital_announcement (
    notice_code, title, category, summary, content, is_top, publish_status, publish_time, deleted
)
SELECT
    'ANN-SUSPEND-DEMO',
    '停诊通知示例',
    '门诊公告',
    '医生临时停诊时，已挂号患者将收到消息通知并可免费改期。',
    '如遇医生临时停诊（进修、会议、病假等），本中心将提前关闭该医生号源，已挂号患者会通过消息中心收到停诊通知，可在患者端免费改期到其他日期或同科室其他医生，已缴挂号费不重复收取；不愿改期的可到挂号收费窗口办理退费。',
    0, 2, DATE_SUB(NOW(), INTERVAL 18 DAY), 0
WHERE NOT EXISTS (
    SELECT 1 FROM hospital_announcement
    WHERE (title = '停诊通知示例' AND deleted = 0) OR notice_code = 'ANN-SUSPEND-DEMO'
);

UPDATE hospital_announcement
SET category = '门诊公告',
    summary = '医生临时停诊时，已挂号患者将收到消息通知并可免费改期。',
    content = '如遇医生临时停诊（进修、会议、病假等），本中心将提前关闭该医生号源，已挂号患者会通过消息中心收到停诊通知，可在患者端免费改期到其他日期或同科室其他医生，已缴挂号费不重复收取；不愿改期的可到挂号收费窗口办理退费。',
    is_top = 0,
    publish_status = 2,
    publish_time = DATE_SUB(NOW(), INTERVAL 18 DAY),
    expire_time = NULL
WHERE deleted = 0 AND (notice_code = 'ANN-SUSPEND-DEMO' OR title = '停诊通知示例');

INSERT INTO hospital_announcement (
    notice_code, title, category, summary, content, is_top, publish_status, publish_time, deleted
)
SELECT
    'CON-INSURANCE',
    '医保结算说明',
    '便民服务',
    '挂号缴费时出示医保凭证，符合政策的费用按比例结算。',
    '本中心支持医保结算。就诊缴费时请出示医保电子凭证或社保卡，符合医保政策的挂号费、检查费、药费将按规定比例实时结算，个人自付部分可通过患者端在线支付。医保目录外项目需自费，医生开具时会提前告知。具体报销比例以当地医保政策为准，可到挂号收费窗口咨询。',
    0, 2, DATE_SUB(NOW(), INTERVAL 4 DAY), 0
WHERE NOT EXISTS (
    SELECT 1 FROM hospital_announcement
    WHERE (title = '医保结算说明' AND deleted = 0) OR notice_code = 'CON-INSURANCE'
);

UPDATE hospital_announcement
SET category = '便民服务',
    summary = '挂号缴费时出示医保凭证，符合政策的费用按比例结算。',
    content = '本中心支持医保结算。就诊缴费时请出示医保电子凭证或社保卡，符合医保政策的挂号费、检查费、药费将按规定比例实时结算，个人自付部分可通过患者端在线支付。医保目录外项目需自费，医生开具时会提前告知。具体报销比例以当地医保政策为准，可到挂号收费窗口咨询。',
    is_top = 0,
    publish_status = 2,
    publish_time = DATE_SUB(NOW(), INTERVAL 4 DAY),
    expire_time = NULL
WHERE deleted = 0 AND (notice_code = 'CON-INSURANCE' OR title = '医保结算说明');

INSERT INTO hospital_announcement (
    notice_code, title, category, summary, content, is_top, publish_status, publish_time, deleted
)
SELECT
    'CON-EXAM-REPORT',
    '检查报告查询方式',
    '便民服务',
    '报告出具后患者端即时查看，异常指标有通俗解读。',
    '检验、影像报告出具后，患者端「检查报告」可即时查看完整结果，消息中心同步提醒。报告中异常指标会标注并附通俗解读与趋势对比，方便理解。需要纸质报告的，可到检验科窗口凭就诊记录打印。报告出具后医生端也会收到提醒，如需调整用药将安排复诊并通知患者。',
    0, 2, DATE_SUB(NOW(), INTERVAL 22 DAY), 0
WHERE NOT EXISTS (
    SELECT 1 FROM hospital_announcement
    WHERE (title = '检查报告查询方式' AND deleted = 0) OR notice_code = 'CON-EXAM-REPORT'
);

UPDATE hospital_announcement
SET category = '便民服务',
    summary = '报告出具后患者端即时查看，异常指标有通俗解读。',
    content = '检验、影像报告出具后，患者端「检查报告」可即时查看完整结果，消息中心同步提醒。报告中异常指标会标注并附通俗解读与趋势对比，方便理解。需要纸质报告的，可到检验科窗口凭就诊记录打印。报告出具后医生端也会收到提醒，如需调整用药将安排复诊并通知患者。',
    is_top = 0,
    publish_status = 2,
    publish_time = DATE_SUB(NOW(), INTERVAL 22 DAY),
    expire_time = NULL
WHERE deleted = 0 AND (notice_code = 'CON-EXAM-REPORT' OR title = '检查报告查询方式');

INSERT INTO hospital_announcement (
    notice_code, title, category, summary, content, is_top, publish_status, publish_time, deleted
)
SELECT
    'CON-ARCHIVE-CHRONIC',
    '健康档案与慢病随访',
    '便民服务',
    '高血压、糖尿病等慢病患者建档后定期随访提醒。',
    '本中心为辖区居民建立健康档案，高血压、糖尿病、慢阻肺等慢病患者纳入随访管理：定期复诊提醒、用药指导、血压血糖自测记录与趋势查看均可在患者端完成。首次建档请携带既往病历与用药清单到全科诊室，家庭医生团队将制定随访计划。健康档案仅本人与签约医生可见。',
    0, 2, DATE_SUB(NOW(), INTERVAL 26 DAY), 0
WHERE NOT EXISTS (
    SELECT 1 FROM hospital_announcement
    WHERE (title = '健康档案与慢病随访' AND deleted = 0) OR notice_code = 'CON-ARCHIVE-CHRONIC'
);

UPDATE hospital_announcement
SET category = '便民服务',
    summary = '高血压、糖尿病等慢病患者建档后定期随访提醒。',
    content = '本中心为辖区居民建立健康档案，高血压、糖尿病、慢阻肺等慢病患者纳入随访管理：定期复诊提醒、用药指导、血压血糖自测记录与趋势查看均可在患者端完成。首次建档请携带既往病历与用药清单到全科诊室，家庭医生团队将制定随访计划。健康档案仅本人与签约医生可见。',
    is_top = 0,
    publish_status = 2,
    publish_time = DATE_SUB(NOW(), INTERVAL 26 DAY),
    expire_time = NULL
WHERE deleted = 0 AND (notice_code = 'CON-ARCHIVE-CHRONIC' OR title = '健康档案与慢病随访');

-- 置顶只保留「门诊时间说明」这一条
UPDATE hospital_announcement
SET is_top = 0
WHERE deleted = 0 AND notice_code <> 'ANN-HOURS' AND is_top = 1;
