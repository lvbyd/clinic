package com.clinic.module.patient.service;

import com.clinic.common.BizException;
import com.clinic.common.ErrorCode;
import com.clinic.module.patient.dto.NotificationUnreadSummaryVO;
import com.clinic.module.registration.service.RegistrationLifecycleService;
import com.clinic.security.LoginUser;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Time;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

@Service
public class PatientExperienceService {
    private final JdbcTemplate jdbc;
    private final PatientAccessService access;
    private final RegistrationLifecycleService registrationLifecycle;

    public PatientExperienceService(JdbcTemplate jdbc, PatientAccessService access,
                                    RegistrationLifecycleService registrationLifecycle) {
        this.jdbc = jdbc;
        this.access = access;
        this.registrationLifecycle = registrationLifecycle;
    }

    private Long patient(LoginUser user) {
        return access.current(user.getId());
    }

    private Map<String, Object> one(String sql, Object... args) {
        List<Map<String, Object>> rows = jdbc.queryForList(sql, args);
        if (rows.isEmpty()) {
            throw new BizException(ErrorCode.NOT_FOUND, "记录不存在");
        }
        return rows.get(0);
    }

    private void ensureOwnBinding(LoginUser user) {
        Long own = access.ownPatientId(user.getId());
        Integer count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM patient_family
                WHERE account_user_id=? AND patient_id=? AND deleted=0
                """, Integer.class, user.getId(), own);
        if (count == null || count == 0) {
            jdbc.update("""
                    INSERT IGNORE INTO patient_family(account_user_id,patient_id,relation,is_default)
                    VALUES (?,?,'本人',1)
                    """, user.getId(), own);
        }
    }

    // ---------- 就诊人 ----------
    public List<Map<String, Object>> family(LoginUser user) {
        ensureOwnBinding(user);
        return jdbc.queryForList("""
                SELECT pf.id, p.id patientId, p.name, p.gender, p.birthday,
                       TIMESTAMPDIFF(YEAR,p.birthday,CURDATE()) age,
                       p.id_card idCard, p.phone contactPhone,
                       CASE WHEN pf.relation='本人' THEN
                           CASE WHEN u.username REGEXP '^1[0-9]{10}$' THEN u.username ELSE u.phone END
                           ELSE NULL END loginPhone,
                       p.phone, p.card_no cardNo,
                       pf.relation, pf.is_default isDefault
                FROM patient_family pf JOIN patient p ON p.id=pf.patient_id AND p.deleted=0
                JOIN sys_user u ON u.id=pf.account_user_id
                WHERE pf.account_user_id=? AND pf.deleted=0
                ORDER BY pf.is_default DESC, CASE pf.relation WHEN '本人' THEN 0 ELSE 1 END, pf.id
                """, user.getId());
    }

    @Transactional
    public void supplementIdentity(Long patientId, String value, LoginUser user) {
        ensureOwnBinding(user);
        List<Map<String, Object>> matches = jdbc.queryForList("""
                SELECT p.id,p.id_card,p.birthday FROM patient p
                JOIN patient_family pf ON pf.patient_id=p.id AND pf.deleted=0
                WHERE pf.account_user_id=? AND p.id=? AND p.deleted=0 FOR UPDATE
                """, user.getId(), patientId);
        if (matches.isEmpty()) {
            throw new BizException(ErrorCode.FORBIDDEN, "无权修改该就诊人档案");
        }
        Map<String, Object> patient = matches.get(0);
        if (StringUtils.hasText(Objects.toString(patient.get("id_card"), ""))) {
            throw new BizException(ErrorCode.BIZ_ERROR, "身份证已登记，如需修改请携带证件到门诊前台办理");
        }
        String idCard = required(value, "身份证号").trim().toUpperCase(Locale.ROOT);
        if (!validIdCard(idCard) || patient.get("birthday") == null
                || !patient.get("birthday").toString().replace("-", "").equals(idCard.substring(6, 14))) {
            throw new BizException(ErrorCode.PARAM_ERROR, "身份证号无效或与档案出生日期不匹配");
        }
        try {
            jdbc.update("UPDATE patient SET id_card=? WHERE id=?", idCard, patientId);
        } catch (DuplicateKeyException ex) {
            throw new BizException(ErrorCode.BIZ_ERROR, "该身份证号已关联其他就诊人档案");
        }
    }

    @Transactional
    public Long addFamily(Map<String, Object> dto, LoginUser user) {
        ensureOwnBinding(user);
        Integer count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM patient_family WHERE account_user_id=? AND deleted=0
                """, Integer.class, user.getId());
        if (count != null && count >= 5) {
            throw new BizException(ErrorCode.BIZ_ERROR, "每位账号最多绑定 5 位就诊人（含本人）");
        }
        String name = required(dto.get("name"), "姓名").trim();
        String idCard = required(dto.get("idCard"), "身份证号").trim().toUpperCase(Locale.ROOT);
        String phone = required(dto.get("phone"), "手机号").trim();
        String relation = required(dto.get("relation"), "关系").trim();
        if (!Set.of("父母", "父亲", "母亲", "配偶", "子女", "其他").contains(relation)) {
            relation = "其他";
        }
        if (!validIdCard(idCard)) {
            throw new BizException(ErrorCode.PARAM_ERROR, "身份证号格式不正确");
        }
        if (!phone.matches("^1\\d{10}$")) {
            throw new BizException(ErrorCode.PARAM_ERROR, "手机号格式不正确");
        }
        Integer gender = integer(dto.get("gender"), "性别");
        if (gender != 1 && gender != 2) {
            throw new BizException(ErrorCode.PARAM_ERROR, "请选择性别");
        }
        LocalDate birthday;
        try {
            birthday = LocalDate.parse(required(dto.get("birthday"), "出生日期").substring(0, 10));
        } catch (DateTimeParseException ex) {
            throw new BizException(ErrorCode.PARAM_ERROR, "出生日期格式不正确");
        }
        if (birthday.isAfter(LocalDate.now())
                || !birthday.toString().replace("-", "").equals(idCard.substring(6, 14))) {
            throw new BizException(ErrorCode.PARAM_ERROR, "出生日期与身份证号不一致");
        }
        Integer otherBinding = jdbc.queryForObject("""
                SELECT COUNT(*) FROM patient_family pf JOIN patient p ON p.id=pf.patient_id
                WHERE pf.account_user_id<>? AND p.id_card=? AND pf.deleted=0
                """, Integer.class, user.getId(), idCard);
        if (otherBinding != null && otherBinding > 0) {
            throw new BizException(ErrorCode.BIZ_ERROR, "该身份证号已绑定其他账号，不能重复绑定");
        }
        List<Long> patients = jdbc.query("SELECT id FROM patient WHERE id_card=? AND deleted=0 LIMIT 1",
                (rs, n) -> rs.getLong(1), idCard);
        Long patientId;
        if (patients.isEmpty()) {
            try {
                jdbc.update("""
                        INSERT INTO patient(name,gender,birthday,id_card,phone,create_time,deleted)
                        VALUES (?,?,?,?,?,NOW(),0)
                        """, name, gender, birthday, idCard, phone);
            } catch (DuplicateKeyException ex) {
                throw new BizException(ErrorCode.BIZ_ERROR, "就诊人档案正在创建，请稍后重试");
            }
            patientId = jdbc.queryForObject("SELECT id FROM patient WHERE id_card=? LIMIT 1", Long.class, idCard);
        } else {
            patientId = patients.get(0);
        }
        try {
            jdbc.update("""
                    INSERT INTO patient_family(account_user_id,patient_id,relation,is_default,deleted)
                    VALUES (?,?,?,0,0)
                    """, user.getId(), patientId, relation);
        } catch (DuplicateKeyException ex) {
            throw new BizException(ErrorCode.BIZ_ERROR, "该就诊人已绑定当前账号");
        }
        return patientId;
    }

    @Transactional
    public void defaultFamily(Long id, LoginUser user) {
        Integer count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM patient_family WHERE id=? AND account_user_id=? AND deleted=0
                """, Integer.class, id, user.getId());
        if (count == null || count == 0) {
            throw new BizException(ErrorCode.FORBIDDEN, "无权设置该就诊人");
        }
        jdbc.update("UPDATE patient_family SET is_default=0 WHERE account_user_id=? AND deleted=0", user.getId());
        jdbc.update("UPDATE patient_family SET is_default=1 WHERE id=? AND account_user_id=?", id, user.getId());
    }

    @Transactional
    public void removeFamily(Long id, LoginUser user) {
        Map<String, Object> row = one("""
                SELECT pf.relation,p.user_id patientUserId FROM patient_family pf
                JOIN patient p ON p.id=pf.patient_id
                WHERE pf.id=? AND pf.account_user_id=? AND pf.deleted=0
                """, id, user.getId());
        if ("本人".equals(row.get("relation"))
                || Objects.equals(asLong(row.get("patientUserId")), user.getId())) {
            throw new BizException(ErrorCode.BIZ_ERROR, "本人档案不可解绑");
        }
        jdbc.update("DELETE FROM patient_family WHERE id=? AND account_user_id=?", id, user.getId());
        Integer defaults = jdbc.queryForObject("""
                SELECT COUNT(*) FROM patient_family WHERE account_user_id=? AND is_default=1 AND deleted=0
                """, Integer.class, user.getId());
        if (defaults == null || defaults == 0) {
            jdbc.update("""
                    UPDATE patient_family SET is_default=1
                    WHERE account_user_id=? AND patient_id=? AND deleted=0
                    """, user.getId(), access.ownPatientId(user.getId()));
        }
    }

    // ---------- 到院签到与候诊 ----------
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Map<String, Object> checkin(Long registrationId, LoginUser user) {
        Long patientId = patient(user);
        checkinInternal(registrationId, patientId, user);
        return queue(registrationId, user);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Map<String, Object> registrarCheckin(Long registrationId, LoginUser user) {
        return checkinInternal(registrationId, null, user);
    }

    private Map<String, Object> checkinInternal(Long registrationId, Long ownerPatientId, LoginUser user) {
        registrationLifecycle.expirePaymentDue();
        registrationLifecycle.expireDue();
        Map<String, Object> reg = one("""
                SELECT r.id,r.patient_id patientId,r.doctor_id doctorId,r.visit_status visitStatus,
                       r.call_status callStatus,r.queue_no queueNo,
                       r.checkin_time checkinTime,r.valid_until validUntil,
                       s.work_date workDate,
                       CASE WHEN r.reg_fee<=0 OR EXISTS (
                           SELECT 1 FROM charge c WHERE c.reg_id=r.id AND c.pres_id IS NULL
                             AND c.exam_order_id IS NULL AND c.pay_status=2 AND c.reg_fee>0
                             AND c.deleted=0
                       ) THEN 1 ELSE 0 END feePaid
                FROM registration r JOIN schedule s ON s.id=r.schedule_id
                WHERE r.id=? AND r.deleted=0
                FOR UPDATE
                """, registrationId);
        if (ownerPatientId != null && !Objects.equals(asLong(reg.get("patientId")), ownerPatientId)) {
            throw new BizException(ErrorCode.FORBIDDEN, "挂号记录不属于当前就诊人");
        }
        LocalDateTime validUntil = asLocalDateTime(reg.get("validUntil"));
        if (asInt(reg.get("visitStatus")) == 9) {
            throw new BizException(ErrorCode.BIZ_ERROR, "挂号缴费已超时并自动取消，请重新挂号");
        }
        if (asInt(reg.get("visitStatus")) == 1 && validUntil == null) {
            throw new BizException(ErrorCode.BIZ_ERROR, "请先缴纳挂号费，缴费后挂号才会生效并可签到");
        }
        if (asInt(reg.get("visitStatus")) == 7
                || validUntil == null || !validUntil.isAfter(LocalDateTime.now())) {
            throw new BizException(ErrorCode.BIZ_ERROR, "挂号已过期，请重新挂号");
        }
        if (asInt(reg.get("visitStatus")) != 1) {
            throw new BizException(ErrorCode.BIZ_ERROR, "当前挂号状态不可签到");
        }
        LocalDate workDate = asLocalDate(reg.get("workDate"));
        if (workDate.isAfter(LocalDate.now())) {
            throw new BizException(ErrorCode.BIZ_ERROR, "尚未到号源日期，暂不能签到");
        }
        if (asInt(reg.get("feePaid")) != 1) {
            throw new BizException(ErrorCode.BIZ_ERROR, "请先缴纳挂号费，缴费后即可到院签到");
        }
        boolean missed = asInt(reg.get("callStatus")) == 2;
        // 普通重复签到保持原候诊号；只有明确“过号后重新签到”才允许重新排号。
        if (reg.get("checkinTime") != null && !missed) {
            return checkinResult(asLong(reg.get("id")), asLong(reg.get("doctorId")),
                    asInt(reg.get("queueNo")), asLocalDateTime(reg.get("checkinTime")));
        }
        Long doctorId = asLong(reg.get("doctorId"));
        // 以医生行作为当天签到的串行化锁，避免两个患者同时拿到相同 queue_no。
        jdbc.queryForObject("SELECT id FROM employee WHERE id=? FOR UPDATE", Long.class, doctorId);
        LocalDate today = LocalDate.now();
        // 医生行锁已串行化同一医生的签到；查询在 READ_COMMITTED 下取最新已提交快照，
        // 不会像 REPEATABLE READ 那样在锁等待后仍看不到前一笔签到。
        List<Integer> queueNumbers = jdbc.query("""
                SELECT COALESCE(r.queue_no,0) FROM registration r
                WHERE r.doctor_id=? AND DATE(r.checkin_time)=? AND r.checkin_time IS NOT NULL
                  AND r.deleted=0
                """, (rs, rowNum) -> rs.getInt(1), doctorId, today);
        int next = queueNumbers.stream().mapToInt(Integer::intValue).max().orElse(0) + 1;
        if (missed) {
            List<Long> waiting = jdbc.query("""
                    SELECT r.id FROM registration r
                    WHERE r.doctor_id=? AND DATE(r.checkin_time)=? AND r.checkin_time IS NOT NULL
                      AND r.call_status=0 AND r.visit_status IN (1,2) AND r.deleted=0
                    """, (rs, rowNum) -> rs.getLong(1), doctorId, today);
            next = Math.min(4, waiting.size() + 1);
            jdbc.update("""
                    UPDATE registration r
                    SET r.queue_no=r.queue_no+1
                    WHERE r.doctor_id=? AND DATE(r.checkin_time)=? AND r.queue_no>=? AND r.call_status=0
                      AND r.visit_status IN (1,2) AND r.deleted=0
                    """, doctorId, today, next);
        }
        int updated = jdbc.update("""
                UPDATE registration SET checkin_time=NOW(),queue_no=?,call_status=0
                WHERE id=? AND visit_status=1 AND deleted=0
                """, next, registrationId);
        if (updated == 0) {
            throw new BizException(ErrorCode.BIZ_ERROR, "挂号状态已变化，请刷新后重试");
        }
        return checkinResult(registrationId, doctorId, next, LocalDateTime.now());
    }

    private Map<String, Object> checkinResult(Long registrationId, Long doctorId,
                                               Integer queueNo, LocalDateTime checkinTime) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("registrationId", registrationId);
        result.put("doctorId", doctorId);
        result.put("queueNo", queueNo);
        result.put("checkinTime", checkinTime);
        result.put("checkedIn", true);
        return result;
    }

    public Map<String, Object> queue(Long registrationId, LoginUser user) {
        Long patientId = patient(user);
        Map<String, Object> reg = one("""
                SELECT r.id,r.patient_id patientId,r.doctor_id doctorId,r.queue_no queueNo,
                       r.call_status callStatus,r.call_time callTime,r.checkin_time checkinTime,
                       s.work_date workDate
                FROM registration r JOIN schedule s ON s.id=r.schedule_id
                WHERE r.id=? AND r.deleted=0
                """, registrationId);
        if (!Objects.equals(asLong(reg.get("patientId")), patientId)) {
            throw new BizException(ErrorCode.FORBIDDEN, "挂号记录不属于当前就诊人");
        }
        LocalDate workDate = asLocalDate(reg.get("workDate"));
        LocalDateTime callTime = asLocalDateTime(reg.get("callTime"));
        int callStatus = asInt(reg.get("callStatus"));
        if (callStatus == 1 && callTime != null && callTime.plusMinutes(10).isBefore(LocalDateTime.now())) {
            jdbc.update("UPDATE registration SET call_status=2 WHERE id=?", registrationId);
            callStatus = 2;
        }
        Integer currentNo = jdbc.queryForObject("""
                SELECT COALESCE(MAX(queue_no),0) FROM registration
                WHERE doctor_id=? AND call_status=1 AND checkin_time IS NOT NULL
                  AND DATE(checkin_time)=CURDATE()
                """, Integer.class, reg.get("doctorId"));
        Integer ahead = 0;
        if (reg.get("queueNo") != null) {
            ahead = jdbc.queryForObject("""
                    SELECT COUNT(*) FROM registration r
                    WHERE r.doctor_id=? AND DATE(r.checkin_time)=CURDATE() AND r.checkin_time IS NOT NULL
                      AND r.call_status=0 AND r.visit_status IN (1,2) AND r.queue_no<?
                      AND r.id<>?
                    """, Integer.class, reg.get("doctorId"),
                    reg.get("queueNo"), registrationId);
        }
        Double average = jdbc.queryForObject("""
                SELECT AVG(TIMESTAMPDIFF(MINUTE,m.create_time,m.signed_time))
                FROM registration r JOIN medical_record m ON m.reg_id=r.id
                WHERE r.doctor_id=? AND r.visit_status=4 AND DATE(m.create_time)=?
                  AND m.signed_time IS NOT NULL AND TIMESTAMPDIFF(MINUTE,m.create_time,m.signed_time) BETWEEN 1 AND 60
                """, Double.class, reg.get("doctorId"), workDate);
        int perPerson = average == null ? 10 : Math.max(1, (int) Math.round(average));
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("registrationId", registrationId);
        out.put("checkedIn", reg.get("checkinTime") != null);
        out.put("queueNo", reg.get("queueNo"));
        out.put("currentNo", currentNo == null ? 0 : currentNo);
        out.put("ahead", ahead == null ? 0 : ahead);
        out.put("estimatedMinutes", (ahead == null ? 0 : ahead) * perPerson);
        out.put("estimated", true);
        out.put("callStatus", callStatus);
        out.put("near", reg.get("checkinTime") != null && callStatus != 2 && (ahead == null || ahead == 0));
        out.put("message", callStatus == 2 ? "已过号，请重新签到"
                : reg.get("checkinTime") == null ? "到院后请签到"
                : callStatus == 1 ? "请尽快到诊室门口候诊"
                : (ahead == null || ahead == 0) ? "即将叫到您，请到诊室门口等候" : "请留意叫号");
        out.put("workDate", workDate);
        return out;
    }

    public List<Map<String, Object>> doctorQueue(Long doctorId, LoginUser user) {
        Long ownDoctor = currentDoctor(user);
        if (doctorId != null && !doctorId.equals(ownDoctor)) {
            throw new BizException(ErrorCode.FORBIDDEN, "只能查看自己的队列");
        }
        return jdbc.queryForList("""
                SELECT r.id registrationId,p.name patientName,s.work_date workDate,r.queue_no queueNo,
                       r.checkin_time checkinTime,r.call_status callStatus,r.call_time callTime,r.visit_status visitStatus
                FROM registration r JOIN schedule s ON s.id=r.schedule_id JOIN patient p ON p.id=r.patient_id
                WHERE r.doctor_id=? AND r.checkin_time IS NOT NULL
                  AND r.checkin_time>=CURDATE() AND r.checkin_time<DATE_ADD(CURDATE(),INTERVAL 1 DAY)
                  AND r.visit_status IN (1,2)
                ORDER BY r.checkin_time,r.queue_no,r.id
                """, ownDoctor);
    }

    @Transactional
    public Long callNext(Long doctorId, LoginUser user) {
        Long ownDoctor = currentDoctor(user);
        if (doctorId != null && !doctorId.equals(ownDoctor)) {
            throw new BizException(ErrorCode.FORBIDDEN, "只能叫自己的患者");
        }
        jdbc.update("""
                UPDATE registration SET call_status=2
                WHERE doctor_id=? AND call_status=1 AND call_time<DATE_SUB(NOW(),INTERVAL 10 MINUTE)
                """, ownDoctor);
        List<Long> next = jdbc.query("""
                SELECT r.id FROM registration r JOIN schedule s ON s.id=r.schedule_id
                WHERE r.doctor_id=? AND r.checkin_time IS NOT NULL
                  AND r.checkin_time>=CURDATE() AND r.checkin_time<DATE_ADD(CURDATE(),INTERVAL 1 DAY)
                  AND r.call_status=0 AND r.visit_status=1
                ORDER BY r.checkin_time,r.queue_no,r.id LIMIT 1
                """, (rs, n) -> rs.getLong(1), ownDoctor);
        if (next.isEmpty()) {
            throw new BizException(ErrorCode.BIZ_ERROR, "当前没有候诊患者");
        }
        jdbc.update("UPDATE registration SET call_status=1,call_time=NOW() WHERE id=?", next.get(0));
        return next.get(0);
    }

    // ---------- 消息与收藏 ----------
    private static final String NOTIFICATION_CATEGORY_SQL = """
            (CASE
                WHEN type IN ('VISIT_REMIND','REG_SUCCESS','REG_RESCHEDULE') THEN 'visitReminders'
                WHEN type IN ('EXAM_PAY','RX_PAY','RX_PICKUP','REFUND') THEN 'payment'
                WHEN type = 'EXAM_REPORT' THEN 'report'
                WHEN type IN ('FOLLOW_UP','CONSULT_REPLY','CONSULTATION_REPLY','ONLINE_REPLY') THEN 'followUp'
                ELSE 'system'
            END)
            """;

    public Map<String, Object> notifications(LoginUser user, int page, int size,
                                             Boolean unread, String category) {
        registrationLifecycle.touch();
        Long selectedPatientId = patient(user);
        int safePage = Math.max(1, page);
        int safeSize = Math.min(50, Math.max(1, size));
        String where = "user_id=? AND patient_id=? AND deleted=0"
                + (Boolean.TRUE.equals(unread) ? " AND is_read=0" : "");
        List<Object> args = new ArrayList<>();
        args.add(user.getId());
        args.add(selectedPatientId);
        String normalizedCategory = normalizeNotificationCategory(category);
        if (normalizedCategory != null) {
            where += " AND " + NOTIFICATION_CATEGORY_SQL.trim() + "=?";
            args.add(normalizedCategory);
        }
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM notification WHERE " + where,
                Long.class, args.toArray());
        List<Object> rowArgs = new ArrayList<>(args);
        rowArgs.add(safeSize);
        rowArgs.add((safePage - 1) * safeSize);
        List<Map<String, Object>> records = jdbc.queryForList("""
                SELECT id,patient_id patientId,type,title,content,link_path linkPath,
                       business_id businessId,is_read isRead,create_time createTime
                FROM notification""" + " WHERE " + where + " ORDER BY create_time DESC,id DESC LIMIT ? OFFSET ?",
                rowArgs.toArray());
        return Map.of("records", records, "total", total == null ? 0 : total,
                "current", safePage, "size", safeSize, "summary", notificationSummary(user));
    }

    public long unread(LoginUser user) {
        return notificationSummary(user).total();
    }

    public NotificationUnreadSummaryVO notificationSummary(LoginUser user) {
        registrationLifecycle.touch();
        Long selectedPatientId = patient(user);
        Map<String, Object> row = jdbc.queryForMap("""
                SELECT COUNT(*) total,
                       COALESCE(SUM(CASE WHEN type IN ('VISIT_REMIND','REG_SUCCESS','REG_RESCHEDULE') THEN 1 ELSE 0 END),0) visitReminders,
                       COALESCE(SUM(CASE WHEN type IN ('EXAM_PAY','RX_PAY','RX_PICKUP','REFUND') THEN 1 ELSE 0 END),0) payment,
                       COALESCE(SUM(CASE WHEN type = 'EXAM_REPORT' THEN 1 ELSE 0 END),0) report,
                       COALESCE(SUM(CASE WHEN type IN ('FOLLOW_UP','CONSULT_REPLY','CONSULTATION_REPLY','ONLINE_REPLY') THEN 1 ELSE 0 END),0) followUp,
                       COALESCE(SUM(CASE WHEN type NOT IN
                           ('VISIT_REMIND','REG_SUCCESS','REG_RESCHEDULE','EXAM_PAY','RX_PAY','RX_PICKUP','REFUND',
                            'EXAM_REPORT','FOLLOW_UP','CONSULT_REPLY','CONSULTATION_REPLY','ONLINE_REPLY')
                           THEN 1 ELSE 0 END),0) systemCount
                FROM notification
                WHERE user_id=? AND patient_id=? AND deleted=0 AND is_read=0
                """, user.getId(), selectedPatientId);
        return new NotificationUnreadSummaryVO(asLong(row.get("total")),
                asLong(row.get("visitReminders")), asLong(row.get("payment")),
                asLong(row.get("report")), asLong(row.get("followUp")),
                asLong(row.get("systemCount")));
    }

    public NotificationUnreadSummaryVO read(Long id, LoginUser user) {
        Long selectedPatientId = patient(user);
        int changed = jdbc.update("""
                UPDATE notification SET is_read=1
                WHERE id=? AND user_id=? AND patient_id=? AND deleted=0
                """, id, user.getId(), selectedPatientId);
        if (changed == 0) {
            throw new BizException(ErrorCode.FORBIDDEN, "消息不存在或不属于当前账号");
        }
        return notificationSummary(user);
    }

    public NotificationUnreadSummaryVO readAll(LoginUser user) {
        Long selectedPatientId = patient(user);
        jdbc.update("""
                UPDATE notification SET is_read=1
                WHERE user_id=? AND patient_id=? AND is_read=0 AND deleted=0
                """, user.getId(), selectedPatientId);
        return notificationSummary(user);
    }

    private String normalizeNotificationCategory(String category) {
        if (!StringUtils.hasText(category) || "all".equalsIgnoreCase(category.trim())) {
            return null;
        }
        return switch (category.trim()) {
            case "visit", "visitReminders" -> "visitReminders";
            case "payment" -> "payment";
            case "report" -> "report";
            case "followUp", "follow_up" -> "followUp";
            case "system" -> "system";
            default -> throw new BizException(ErrorCode.PARAM_ERROR, "消息分类不正确");
        };
    }

    public void publish(Long accountUserId, Long patientId, String type, String title,
                        String content, String link, Long businessId) {
        Long recipientId = resolveNotificationAccount(accountUserId, patientId);
        if (recipientId == null) return;
        String dedupeKey = businessId == null ? null
                : ("VISIT_REMIND".equals(type)
                    ? type + ":" + LocalDate.now() + ":" + businessId
                    : type + ":" + businessId);
        jdbc.update("""
                INSERT IGNORE INTO notification
                (user_id,patient_id,type,title,content,link_path,business_id,dedupe_key,create_time)
                VALUES (?,?,?,?,?,?,?,?,NOW())
                """, recipientId, patientId, type, title, content, link, businessId, dedupeKey);
    }

    public void publishReschedule(Long accountUserId, Long patientId, Long registrationId,
                                  int rescheduleCount, String content) {
        Long recipientId = resolveNotificationAccount(accountUserId, patientId);
        if (recipientId == null) return;
        jdbc.update("""
                INSERT IGNORE INTO notification
                (user_id,patient_id,type,title,content,link_path,business_id,dedupe_key,create_time,deleted)
                VALUES (?,?,'REG_RESCHEDULE','挂号改期成功',?,'/patient/appointments',?,?,NOW(),0)
                """, recipientId, patientId, content, registrationId,
                "REG_RESCHEDULE:" + registrationId + ":" + rescheduleCount);
    }

    private Long resolveNotificationAccount(Long accountUserId, Long patientId) {
        if (accountUserId != null) return accountUserId;
        if (patientId == null) return null;
        List<Long> own = jdbc.query("SELECT user_id FROM patient WHERE id=? AND user_id IS NOT NULL AND deleted=0",
                (rs, rowNum) -> rs.getLong(1), patientId);
        if (!own.isEmpty()) return own.get(0);
        List<Long> managed = jdbc.query("""
                SELECT account_user_id FROM patient_family
                WHERE patient_id=? AND deleted=0
                ORDER BY is_default DESC,update_time DESC,id DESC LIMIT 1
                """, (rs, rowNum) -> rs.getLong(1), patientId);
        return managed.isEmpty() ? null : managed.get(0);
    }

    public List<Map<String, Object>> favorites(LoginUser user) {
        return jdbc.queryForList("""
                SELECT e.id doctorId,e.name doctorName,e.title,e.specialty,d.id deptId,d.dept_name deptName,
                       (SELECT COUNT(DISTINCT s.work_date) FROM schedule s WHERE s.doctor_id=e.id AND s.work_date BETWEEN CURDATE()
                        AND DATE_ADD(CURDATE(),INTERVAL 6 DAY) AND s.status=1 AND s.remain_num>0) availableDays
                FROM doctor_favorite f JOIN employee e ON e.id=f.doctor_id JOIN department d ON d.id=e.dept_id
                WHERE f.user_id=? AND f.deleted=0 ORDER BY f.create_time DESC
                """, user.getId());
    }

    public void favorite(Long doctorId, LoginUser user) {
        Integer exists = jdbc.queryForObject("SELECT COUNT(*) FROM employee WHERE id=? AND emp_type=1 AND deleted=0",
                Integer.class, doctorId);
        if (exists == null || exists == 0) throw new BizException(ErrorCode.NOT_FOUND, "医生不存在");
        jdbc.update("""
                INSERT INTO doctor_favorite(user_id,doctor_id,deleted) VALUES (?,?,0)
                ON DUPLICATE KEY UPDATE deleted=0,create_time=NOW()
                """, user.getId(), doctorId);
    }

    public void unfavorite(Long doctorId, LoginUser user) {
        jdbc.update("DELETE FROM doctor_favorite WHERE user_id=? AND doctor_id=?", user.getId(), doctorId);
    }

    // ---------- 检查预约 ----------
    private Map<String, Object> ownedExamOrder(Long orderId, LoginUser user, boolean lock) {
        Map<String, Object> order = one("""
                SELECT o.id,o.patient_id patientId,o.status,o.appoint_date appointDate,
                       o.appoint_slot appointSlot,o.reschedule_count rescheduleCount
                FROM exam_order o WHERE o.id=? AND o.deleted=0
                """ + (lock ? " FOR UPDATE" : ""), orderId);
        if (!Objects.equals(asLong(order.get("patientId")), patient(user))) {
            throw new BizException(ErrorCode.FORBIDDEN, "检查单不属于当前就诊人");
        }
        return order;
    }

    public List<Map<String, Object>> slots(Long orderId, LocalDate date, LoginUser user) {
        Map<String, Object> order = ownedExamOrder(orderId, user, false);
        if (asInt(order.get("status")) != 2 && asInt(order.get("status")) != 3) {
            throw new BizException(ErrorCode.BIZ_ERROR, "检查单缴费后才能预约");
        }
        LocalDate target = date == null ? LocalDate.now().plusDays(1) : date;
        if (target.isBefore(LocalDate.now())) {
            throw new BizException(ErrorCode.BIZ_ERROR, "不能预约过去的日期");
        }
        Integer category = jdbc.queryForObject("""
                SELECT MIN(i.category) FROM exam_order_item oi JOIN exam_item i ON i.id=oi.item_id
                WHERE oi.order_id=? AND i.need_appoint=1 AND oi.deleted=0
                """, Integer.class, orderId);
        if (category == null) {
            return List.of();
        }
        return jdbc.queryForList("""
                SELECT c.slot_time slotTime,c.capacity,
                       c.capacity-(SELECT COUNT(*) FROM exam_order o
                         WHERE o.appoint_date=? AND o.appoint_slot=c.slot_time AND o.status IN (2,3)
                           AND o.deleted=0 AND o.id<>?) remaining
                FROM exam_slot_config c
                WHERE c.item_category=? AND c.enabled=1
                ORDER BY c.slot_time
                """, target, orderId, category);
    }

    @Transactional
    public void appoint(Long orderId, Map<String, Object> dto, LoginUser user, boolean reschedule) {
        Map<String, Object> order = ownedExamOrder(orderId, user, true);
        if (asInt(order.get("status")) != 2 && asInt(order.get("status")) != 3) {
            throw new BizException(ErrorCode.BIZ_ERROR, "检查单缴费后才能预约");
        }
        LocalDate date = asLocalDate(required(dto.get("date"), "预约日期"));
        String slot = required(dto.get("slot"), "预约时段").trim();
        if (date.isBefore(LocalDate.now())) {
            throw new BizException(ErrorCode.BIZ_ERROR, "不能预约过去的日期");
        }
        if (reschedule) {
            if (asInt(order.get("rescheduleCount")) >= 1) {
                throw new BizException(ErrorCode.BIZ_ERROR, "每个检查预约仅可改期 1 次");
            }
            LocalDate oldDate = order.get("appointDate") == null ? null : asLocalDate(order.get("appointDate"));
            if (oldDate == null) {
                throw new BizException(ErrorCode.BIZ_ERROR, "当前检查尚未预约");
            }
            if (!oldDate.isAfter(LocalDate.now())) {
                throw new BizException(ErrorCode.BIZ_ERROR, "就诊日当天不可改期");
            }
        }
        Map<String, Object> slotInfo = one("""
                SELECT c.capacity,c.capacity-(SELECT COUNT(*) FROM exam_order o
                    WHERE o.appoint_date=? AND o.appoint_slot=? AND o.status IN (2,3)
                      AND o.deleted=0 AND o.id<>?) remaining
                FROM exam_slot_config c
                WHERE c.slot_time=? AND c.enabled=1 AND c.item_category=(
                    SELECT MIN(i.category) FROM exam_order_item oi JOIN exam_item i ON i.id=oi.item_id
                    WHERE oi.order_id=? AND i.need_appoint=1 AND oi.deleted=0)
                LIMIT 1 FOR UPDATE
                """, date, slot, orderId, slot, orderId);
        if (asInt(slotInfo.get("remaining")) <= 0) {
            throw new BizException(ErrorCode.BIZ_ERROR, "该时段已约满，请选择其他时段");
        }
        jdbc.update("""
                UPDATE exam_order SET appoint_date=?,appoint_slot=?,appoint_reminded=0,
                    reschedule_count=reschedule_count+? WHERE id=?
                """, date, slot, reschedule ? 1 : 0, orderId);
    }

    public int releaseMissedAppointments() {
        List<Map<String, Object>> missed = jdbc.queryForList("""
                SELECT o.id,o.patient_id patientId,p.user_id userId
                FROM exam_order o JOIN patient p ON p.id=o.patient_id
                WHERE o.status=2 AND o.appoint_date<CURDATE() AND o.deleted=0
                """);
        for (Map<String, Object> row : missed) {
            jdbc.update("""
                    UPDATE exam_order SET appoint_date=NULL,appoint_slot=NULL WHERE id=?
                    """, row.get("id"));
            publish(asLong(row.get("userId")), asLong(row.get("patientId")), "SYSTEM",
                    "检查预约已释放", "您有一项预约检查未到检，原时段已释放，请重新预约。",
                    "/patient/exams", asLong(row.get("id")));
        }
        return missed.size();
    }

    public int sendVisitReminders() {
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT r.id registrationId,r.patient_id patientId,p.user_id userId,s.work_date workDate,
                       s.time_slot timeSlot,e.name doctorName,d.dept_name deptName
                FROM registration r JOIN patient p ON p.id=r.patient_id
                JOIN schedule s ON s.id=r.schedule_id JOIN employee e ON e.id=r.doctor_id
                JOIN department d ON d.id=r.dept_id
                WHERE r.deleted=0 AND r.visit_status IN (1,2)
                  AND s.work_date IN (CURDATE(),DATE_ADD(CURDATE(),INTERVAL 1 DAY))
                """);
        for (Map<String, Object> row : rows) {
            boolean today = LocalDate.now().equals(asLocalDate(row.get("workDate")));
            publish(asLong(row.get("userId")), asLong(row.get("patientId")), "VISIT_REMIND",
                    today ? "今日就诊提醒" : "明日就诊提醒",
                    row.get("deptName") + " · " + row.get("doctorName") + "，" + row.get("timeSlot")
                            + "。请带好就诊资料并提前到院。",
                    "/patient/appointments", asLong(row.get("registrationId")));
        }
        return rows.size();
    }

    // ---------- 电子发票 ----------
    @Transactional
    public Map<String, Object> invoice(Long chargeId, LoginUser user) {
        Map<String, Object> charge = one("""
                SELECT c.id,c.charge_no chargeNo,c.patient_id patientId,c.reg_id regId,c.pres_id presId,
                       c.exam_order_id examOrderId,c.reg_fee regFee,c.pres_amount presAmount,
                       c.exam_amount examAmount,c.amount,c.pay_type payType,c.pay_time payTime,
                       c.invoice_no invoiceNo,c.invoice_time invoiceTime,p.name patientName
                FROM charge c JOIN patient p ON p.id=c.patient_id
                WHERE c.id=? AND c.deleted=0
                """, chargeId);
        if (!Objects.equals(asLong(charge.get("patientId")), patient(user))) {
            throw new BizException(ErrorCode.FORBIDDEN, "收费单不属于当前就诊人");
        }
        if (charge.get("invoiceNo") == null) {
            String no = "INV" + LocalDate.now().format(java.time.format.DateTimeFormatter.BASIC_ISO_DATE)
                    + String.format("%06d", chargeId);
            jdbc.update("UPDATE charge SET invoice_no=COALESCE(invoice_no,?),invoice_time=COALESCE(invoice_time,NOW())"
                    + " WHERE id=?", no, chargeId);
            charge.put("invoiceNo", no);
            charge.put("invoiceTime", LocalDateTime.now());
        }
        List<Map<String, Object>> details = new ArrayList<>();
        if (positive(charge.get("regFee"))) {
            details.add(Map.of("name", "门诊挂号费", "amount", charge.get("regFee")));
        }
        if (charge.get("presId") != null) {
            details.addAll(jdbc.queryForList("""
                    SELECT medicine_name name,spec,quantity,unit_price unitPrice,subtotal amount
                    FROM prescription_item WHERE pres_id=? AND deleted=0 ORDER BY id
                    """, charge.get("presId")));
        }
        if (charge.get("examOrderId") != null) {
            details.addAll(jdbc.queryForList("""
                    SELECT item_name name,price,1 quantity,price unitPrice,price amount
                    FROM exam_order_item WHERE order_id=? AND deleted=0 ORDER BY id
                    """, charge.get("examOrderId")));
        }
        BigDecimal total = decimal(charge.get("amount"));
        charge.put("details", details);
        charge.put("payMethod", switch (asInt(charge.get("payType"))) {
            case 1 -> "现金"; case 2 -> "微信"; case 3 -> "支付宝"; case 4 -> "医保"; default -> "其他";
        });
        charge.put("amountInChinese", chineseMoney(total));
        return charge;
    }

    // ---------- 就诊评价 ----------
    @Transactional
    public Long evaluate(Map<String, Object> dto, LoginUser user) {
        Long regId = asLong(dto.get("registrationId"));
        if (regId == null) throw new BizException(ErrorCode.PARAM_ERROR, "缺少挂号记录");
        Map<String, Object> reg = one("""
                SELECT r.id,r.patient_id patientId,r.doctor_id doctorId,r.visit_status visitStatus,
                       COALESCE(m.signed_time,r.update_time,r.reg_time) completedTime
                FROM registration r LEFT JOIN medical_record m ON m.reg_id=r.id WHERE r.id=?
                """, regId);
        if (!Objects.equals(asLong(reg.get("patientId")), patient(user))) {
            throw new BizException(ErrorCode.FORBIDDEN, "不能评价他人的就诊");
        }
        if (asInt(reg.get("visitStatus")) != 4) {
            throw new BizException(ErrorCode.BIZ_ERROR, "就诊完成后才能评价");
        }
        LocalDateTime completed = asLocalDateTime(reg.get("completedTime"));
        if (completed == null || completed.plusDays(7).isBefore(LocalDateTime.now())) {
            throw new BizException(ErrorCode.BIZ_ERROR, "已超过就诊后 7 天的评价期限");
        }
        int score = asInt(dto.get("score"));
        if (score < 1 || score > 5) throw new BizException(ErrorCode.PARAM_ERROR, "评分必须在 1 到 5 星之间");
        Object tags = dto.get("tags");
        List<String> tagList = new ArrayList<>();
        if (tags instanceof Iterable<?> list) {
            for (Object value : list) tagList.add(String.valueOf(value));
        }
        String tagText = tagList.isEmpty() ? Objects.toString(tags, "") : String.join(",", tagList);
        String content = Objects.toString(dto.get("content"), "").trim();
        try {
            jdbc.update("""
                    INSERT INTO visit_evaluation(registration_id,patient_id,doctor_id,score,tags,content)
                    VALUES (?,?,?,?,?,?)
                    """, regId, reg.get("patientId"), reg.get("doctorId"), score, tagText, content);
        } catch (DuplicateKeyException ex) {
            throw new BizException(ErrorCode.BIZ_ERROR, "本次就诊已经评价，提交后不可修改");
        }
        return regId;
    }

    public Map<String, Object> doctorEvaluations(LoginUser user) {
        Long doctorId = currentDoctor(user);
        Map<String, Object> summary = one("""
                SELECT COUNT(*) total,COALESCE(ROUND(AVG(score),2),0) averageScore
                FROM visit_evaluation WHERE doctor_id=? AND deleted=0
                """, doctorId);
        summary.put("distribution", jdbc.queryForList("""
                SELECT score,COUNT(*) count FROM visit_evaluation
                WHERE doctor_id=? AND deleted=0 GROUP BY score ORDER BY score
                """, doctorId));
        summary.put("list", jdbc.queryForList("""
                SELECT id,score,tags,content,create_time createTime
                FROM visit_evaluation WHERE doctor_id=? AND deleted=0 ORDER BY create_time DESC LIMIT 100
                """, doctorId));
        return summary;
    }

    public List<Map<String, Object>> satisfactionReport() {
        return jdbc.queryForList("""
                SELECT d.id deptId,d.dept_name deptName,COUNT(v.id) evaluations,
                       COALESCE(ROUND(AVG(v.score),2),0) satisfaction
                FROM department d LEFT JOIN employee e ON e.dept_id=d.id AND e.deleted=0
                LEFT JOIN visit_evaluation v ON v.doctor_id=e.id AND v.deleted=0
                WHERE d.deleted=0 GROUP BY d.id,d.dept_name
                HAVING evaluations>0 ORDER BY satisfaction DESC,evaluations DESC
                """);
    }

    // ---------- 症状自查 ----------
    public Map<String, Object> triageOptions() {
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT id,body_part bodyPart,symptom,urgency FROM symptom_rule
                WHERE status=1 ORDER BY sort_no,id
                """);
        Map<String, List<Map<String, Object>>> tree = new LinkedHashMap<>();
        for (Map<String, Object> row : rows) {
            tree.computeIfAbsent(String.valueOf(row.get("bodyPart")), k -> new ArrayList<>())
                    .add(Map.of("id", row.get("id"), "symptom", row.get("symptom"),
                            "urgency", row.get("urgency")));
        }
        return Map.of("tree", tree);
    }

    public Map<String, Object> triage(Map<String, Object> dto) {
        Object raw = dto.get("symptoms");
        List<String> symptoms = raw instanceof Iterable<?> values
                ? new ArrayList<>(values instanceof Set<?> ? Set.of() : List.of())
                : List.of();
        symptoms.clear();
        if (raw instanceof Iterable<?> values) {
            for (Object value : values) symptoms.add(String.valueOf(value).trim());
        }
        if (symptoms.isEmpty()) throw new BizException(ErrorCode.PARAM_ERROR, "请至少选择一个症状");
        String placeholders = String.join(",", java.util.Collections.nCopies(symptoms.size(), "?"));
        List<Map<String, Object>> rules = jdbc.queryForList("""
                SELECT r.symptom,r.urgency,r.advice,d.id deptId,d.dept_name deptName,d.location
                FROM symptom_rule r LEFT JOIN department d ON d.id=r.dept_id
                WHERE r.status=1 AND r.symptom IN (""" + placeholders + ") ORDER BY r.sort_no",
                symptoms.toArray());
        if (rules.isEmpty()) {
            throw new BizException(ErrorCode.PARAM_ERROR,
                    "未匹配到可自查的症状，请核对选择或到门诊分诊台由护士协助判断");
        }
        boolean emergency = rules.stream().anyMatch(r -> "急症".equals(r.get("urgency")));
        Map<Long, Map<String, Object>> departments = new LinkedHashMap<>();
        for (Map<String, Object> rule : rules) {
            if (rule.get("deptId") == null) continue;
            Long deptId = asLong(rule.get("deptId"));
            Map<String, Object> dept = departments.computeIfAbsent(deptId, id -> {
                Map<String, Object> value = new LinkedHashMap<>();
                value.put("deptId", id);
                value.put("deptName", rule.get("deptName"));
                value.put("location", rule.get("location"));
                value.put("hits", 0);
                value.put("symptoms", new ArrayList<String>());
                return value;
            });
            dept.put("hits", asInt(dept.get("hits")) + 1);
            ((List<String>) dept.get("symptoms")).add(String.valueOf(rule.get("symptom")));
        }
        List<Map<String, Object>> recommendations = departments.values().stream()
                .sorted(Comparator.<Map<String, Object>>comparingInt(m -> asInt(m.get("hits"))).reversed())
                .toList();
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("emergency", emergency);
        result.put("recommendations", recommendations);
        result.put("advice", emergency ? "症状可能提示急症，请立即拨打 120 或前往急诊。"
                : "结果按症状与科室规则匹配。自查结果不能替代医生诊断，如有胸痛、呼吸困难等急症请立即拨打 120。");
        result.put("matched", rules.stream().map(r -> r.get("symptom")).distinct().toList());
        return result;
    }

    // ---------- 自助开单 ----------
    public List<Map<String, Object>> selfExamItems() {
        return jdbc.queryForList("""
                SELECT id,item_code itemCode,item_name itemName,price,unit,specimen,
                       fasting_required fastingRequired,interpret_high interpretHigh,interpret_low interpretLow
                FROM exam_item WHERE self_service=1 AND status=1 AND deleted=0 ORDER BY sort_no,id
                """);
    }

    @Transactional
    public Long selfExamOrder(Map<String, Object> dto, LoginUser user) {
        Long patientId = patient(user);
        Object raw = dto.get("itemIds");
        List<Long> ids = new ArrayList<>();
        if (raw instanceof Iterable<?> values) {
            for (Object value : values) ids.add(asLong(value));
        }
        ids = ids.stream().distinct().toList();
        if (ids.isEmpty()) throw new BizException(ErrorCode.PARAM_ERROR, "请选择检查项目");
        String marks = String.join(",", java.util.Collections.nCopies(ids.size(), "?"));
        List<Map<String, Object>> items = jdbc.queryForList(
                "SELECT id,price,item_name itemName FROM exam_item WHERE id IN (" + marks
                        + ") AND self_service=1 AND status=1 AND deleted=0", ids.toArray());
        if (items.size() != ids.size()) throw new BizException(ErrorCode.BIZ_ERROR, "包含不可自助开立的项目");
        for (Map<String, Object> item : items) {
            List<Map<String, Object>> recent = jdbc.queryForList("""
                    SELECT o.id FROM exam_order o JOIN exam_order_item oi ON oi.order_id=o.id
                    WHERE o.patient_id=? AND oi.item_id=? AND o.source='自助开单'
                      AND o.create_time>=DATE_SUB(NOW(),INTERVAL 7 DAY) AND o.deleted=0
                    ORDER BY o.id DESC LIMIT 1
                    """, patientId, item.get("id"));
            if (!recent.isEmpty() && !Boolean.TRUE.equals(dto.get("confirmRepeat"))) {
                throw new BizException(ErrorCode.BIZ_ERROR,
                        item.get("itemName") + " 7 天内已开单，如确需复查请勾选确认后重新提交");
            }
        }
        Long lastReg = jdbc.query("""
                SELECT id FROM registration WHERE patient_id=? AND visit_status=4 AND deleted=0
                ORDER BY id DESC LIMIT 1
                """, (rs, n) -> rs.getLong(1), patientId).stream().findFirst().orElse(null);
        if (lastReg == null) {
            List<Long> regs = jdbc.query("""
                    SELECT r.id FROM registration r WHERE r.patient_id=? ORDER BY r.id DESC LIMIT 1
                    """, (rs, n) -> rs.getLong(1), patientId);
            lastReg = regs.isEmpty() ? 0L : regs.get(0);
        }
        Long doctorId = jdbc.query("""
                SELECT id FROM employee WHERE emp_no='D001' LIMIT 1
                """, (rs, n) -> rs.getLong(1)).stream().findFirst()
                .orElseThrow(() -> new BizException(ErrorCode.BIZ_ERROR, "便民门诊医生未配置"));
        BigDecimal total = items.stream().map(i -> decimal(i.get("price"))).reduce(BigDecimal.ZERO, BigDecimal::add);
        String orderNo = "SE" + System.currentTimeMillis() + String.format("%03d", (int) (patientId % 1000));
        jdbc.update("""
                INSERT INTO exam_order(order_no,reg_id,patient_id,doctor_id,total_amount,status,source,ordered_time,create_time,deleted)
                VALUES (?,?,?,?,?,1,'自助开单',NOW(),NOW(),0)
                """, orderNo, lastReg, patientId, doctorId, total);
        Long orderId = jdbc.queryForObject("SELECT id FROM exam_order WHERE order_no=? FOR UPDATE", Long.class, orderNo);
        for (Map<String, Object> item : items) {
            jdbc.update("""
                    INSERT INTO exam_order_item(order_id,item_id,item_name,price,unit,reference_range,result_unit,status,create_time,deleted)
                    SELECT ?,i.id,i.item_name,i.price,i.unit,i.reference_range,i.result_unit,1,NOW(),0
                    FROM exam_item i WHERE i.id=?
                    """, orderId, item.get("id"));
        }
        publish(user.getId(), patientId, "EXAM_PAY", "自助检查单待缴费",
                "检查单 " + orderNo + " 已创建，请完成缴费。", "/patient/prescriptions", orderId);
        return orderId;
    }

    // ---------- 在线复诊 ----------
    public List<Map<String, Object>> consultationDoctors(LoginUser user) {
        return jdbc.queryForList("""
                SELECT e.id doctorId,e.name doctorName,e.title,e.specialty,d.dept_name deptName,
                       MAX(COALESCE(r.completed_time, (SELECT m.signed_time FROM medical_record m WHERE m.reg_id=r.id AND m.deleted=0), r.reg_time)) lastVisit
                FROM registration r JOIN employee e ON e.id=r.doctor_id JOIN department d ON d.id=e.dept_id
                WHERE r.patient_id=? AND r.visit_status=4 AND r.deleted=0
                  AND COALESCE(r.completed_time, (SELECT m.signed_time FROM medical_record m WHERE m.reg_id=r.id AND m.deleted=0), r.reg_time)
                      >= DATE_SUB(NOW(),INTERVAL 180 DAY)
                GROUP BY e.id,e.name,e.title,e.specialty,d.dept_name ORDER BY lastVisit DESC
                """, patient(user));
    }

    @Transactional
    public Long startConsultation(Map<String, Object> dto, LoginUser user) {
        Long patientId = patient(user);
        Long doctorId = asLong(dto.get("doctorId"));
        List<Long> regs = jdbc.query("""
                SELECT r.id FROM registration r LEFT JOIN medical_record m ON m.reg_id=r.id AND m.deleted=0
                WHERE r.patient_id=? AND r.doctor_id=? AND r.visit_status=4
                  AND COALESCE(r.completed_time,m.signed_time,r.reg_time)>=DATE_SUB(NOW(),INTERVAL 180 DAY)
                  AND r.deleted=0 ORDER BY r.id DESC LIMIT 1
                """, (rs, n) -> rs.getLong(1), patientId, doctorId);
        if (regs.isEmpty()) throw new BizException(ErrorCode.BIZ_ERROR,
                "仅 180 天内向该医生完成过面诊的患者可以发起在线复诊");
        String content = required(dto.get("content"), "病情描述").trim();
        jdbc.update("""
                INSERT INTO online_consultation(patient_id,doctor_id,registration_id,status,last_message_time)
                VALUES (?,?,?,'待回复',NOW())
                """, patientId, doctorId, regs.get(0));
        Long id = jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
        jdbc.update("""
                INSERT INTO consultation_message(consultation_id,sender_type,content) VALUES (?,'患者',?)
                """, id, content);
        return id;
    }

    public List<Map<String, Object>> patientConsultations(LoginUser user) {
        jdbc.update("""
                UPDATE online_consultation SET status='已结束'
                WHERE status='待回复' AND create_time<DATE_SUB(NOW(),INTERVAL 48 HOUR)
                """);
        return jdbc.queryForList("""
                SELECT c.id,c.status,c.create_time createTime,c.last_message_time lastMessageTime,
                       e.id doctorId,e.name doctorName,d.dept_name deptName
                FROM online_consultation c JOIN employee e ON e.id=c.doctor_id
                JOIN department d ON d.id=e.dept_id
                WHERE c.patient_id=? AND c.deleted=0 ORDER BY c.create_time DESC
                """, patient(user));
    }

    public void patientMessage(Long consultationId, Map<String, Object> dto, LoginUser user) {
        Map<String, Object> row = one("SELECT patient_id patientId,status FROM online_consultation WHERE id=? AND deleted=0",
                consultationId);
        if (!Objects.equals(asLong(row.get("patientId")), patient(user))) {
            throw new BizException(ErrorCode.FORBIDDEN, "不能访问他人的复诊会话");
        }
        if ("已结束".equals(row.get("status"))) throw new BizException(ErrorCode.BIZ_ERROR, "复诊会话已结束");
        jdbc.update("INSERT INTO consultation_message(consultation_id,sender_type,content) VALUES (?,'患者',?)",
                consultationId, required(dto.get("content"), "消息").trim());
        jdbc.update("UPDATE online_consultation SET status='待回复',last_message_time=NOW() WHERE id=?", consultationId);
    }

    public List<Map<String, Object>> doctorConsultations(LoginUser user) {
        jdbc.update("""
                UPDATE online_consultation SET status='已结束'
                WHERE status='待回复' AND create_time<DATE_SUB(NOW(),INTERVAL 48 HOUR)
                """);
        return jdbc.queryForList("""
                SELECT c.id,c.status,c.create_time createTime,c.last_message_time lastMessageTime,
                       p.name patientName,p.gender patientGender,
                       TIMESTAMPDIFF(YEAR,p.birthday,CURDATE()) age,
                       (SELECT COUNT(*) FROM consultation_message m WHERE m.consultation_id=c.id AND m.sender_type='患者') messages
                FROM online_consultation c JOIN patient p ON p.id=c.patient_id
                WHERE c.doctor_id=? AND c.deleted=0 ORDER BY c.status='待回复' DESC,c.last_message_time DESC
                """, currentDoctor(user));
    }

    public Map<String, Object> consultationMessages(Long id, LoginUser user, boolean doctor) {
        Map<String, Object> consult;
        if (doctor) {
            consult = one("SELECT id,patient_id patientId,doctor_id doctorId,status FROM online_consultation WHERE id=? AND doctor_id=?",
                    id, currentDoctor(user));
        } else {
            consult = one("SELECT id,patient_id patientId,doctor_id doctorId,status FROM online_consultation WHERE id=? AND patient_id=?",
                    id, patient(user));
        }
        consult.put("messages", jdbc.queryForList("""
                SELECT id,sender_type senderType,content,create_time createTime
                FROM consultation_message WHERE consultation_id=? AND deleted=0 ORDER BY create_time,id
                """, id));
        return consult;
    }

    public void doctorReply(Long id, Map<String, Object> dto, LoginUser user) {
        Long doctorId = currentDoctor(user);
        Map<String, Object> consult = one(
                "SELECT id,patient_id patientId FROM online_consultation WHERE id=? AND doctor_id=?", id, doctorId);
        String content = required(dto.get("content"), "回复").trim();
        jdbc.update("INSERT INTO consultation_message(consultation_id,sender_type,content) VALUES (?,'医生',?)",
                id, content);
        Long messageId = jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
        jdbc.update("UPDATE online_consultation SET status='已回复',last_message_time=NOW() WHERE id=?", id);
        publish(null, asLong(consult.get("patientId")), "CONSULT_REPLY", "医生回复了在线复诊",
                "医生已回复您的在线复诊咨询：" + (content.length() > 120 ? content.substring(0, 120) + "…" : content),
                "/patient/consultation?consultationId=" + id, messageId);
    }

    @Transactional
    public void prescribe(Long id, Map<String, Object> dto, LoginUser user) {
        Long doctorId = currentDoctor(user);
        Map<String, Object> consult = one("""
                SELECT id,patient_id patientId,doctor_id doctorId,registration_id registrationId,status
                FROM online_consultation WHERE id=? AND doctor_id=? FOR UPDATE
                """, id, doctorId);
        if (Set.of("已开方", "已结束").contains(consult.get("status"))) {
            throw new BizException(ErrorCode.BIZ_ERROR, "本次复诊已开方或已结束");
        }
        String medicine = required(dto.get("medicine"), "续方药品").trim();
        if (!medicine.matches("^[\\u4e00-\\u9fa5A-Za-z0-9\\s·-]{2,64}$")) {
            throw new BizException(ErrorCode.PARAM_ERROR, "药品名称格式不正确");
        }
        Integer allowed = jdbc.queryForObject("""
                SELECT COUNT(*) FROM prescription_item pi JOIN prescription p ON p.id=pi.pres_id
                JOIN online_consultation c ON c.registration_id=p.reg_id
                WHERE pi.medicine_name LIKE CONCAT('%',?,'%') AND c.id=? AND pi.deleted=0
                """, Integer.class, medicine, id);
        boolean chronicCommon = medicine.matches(
                ".*(氨氯地平|硝苯地平|缬沙坦|厄贝沙坦|美托洛尔|二甲双胍|胰岛素|阿托伐他汀|瑞舒伐他汀|左甲状腺素).*");
        if ((allowed == null || allowed == 0) && !chronicCommon) {
            throw new BizException(ErrorCode.BIZ_ERROR, "续方仅限原处方药品或经审核的慢病常用药");
        }
        List<Map<String, Object>> medicines = jdbc.queryForList("""
                SELECT id,med_name medicineName,price FROM medicine
                WHERE status=1 AND deleted=0 AND (med_name LIKE CONCAT('%',?,'%') OR generic_name LIKE CONCAT('%',?,'%'))
                ORDER BY id LIMIT 1
                """, medicine, medicine);
        if (medicines.isEmpty()) throw new BizException(ErrorCode.BIZ_ERROR, "药品目录中未找到该续方药品");
        Map<String, Object> drug = medicines.get(0);
        Map<String, Object> doctor = one("""
                SELECT dept_id deptId FROM employee WHERE id=? AND deleted=0
                """, doctorId);
        jdbc.update("""
                INSERT INTO schedule(doctor_id,dept_id,work_date,time_slot,total_num,remain_num,reg_fee,version,status,create_time,deleted)
                VALUES (?,?,CURDATE(),?,1,0,0,0,3,NOW(),0)
                """, doctorId, doctor.get("deptId"), "ZX" + id + "-" + (System.currentTimeMillis() % 1000));
        Long scheduleId = jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
        String regNo = "CR" + id + System.currentTimeMillis();
        jdbc.update("""
                INSERT INTO registration(reg_no,patient_id,doctor_id,dept_id,schedule_id,reg_fee,source,visit_status,
                    active_flag,reg_time,valid_until,reschedule_count,operator_id,create_time,deleted)
                VALUES (?,?,?,?,?,0,3,2,1,NOW(),
                    TIMESTAMP(DATE_ADD(CURDATE(),INTERVAL 6 DAY),'23:59:59'),0,?,NOW(),0)
                """, regNo, consult.get("patientId"), doctorId, doctor.get("deptId"), scheduleId, user.getId());
        Long regId = jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
        jdbc.update("""
                INSERT INTO medical_record(reg_id,patient_id,doctor_id,diagnosis,advice,status,signed_time,create_time,deleted)
                VALUES (?,?,?,'在线复诊续方','按原就诊方案继续用药；出现不适或病情变化请及时线下面诊',2,NOW(),NOW(),0)
                """, regId, consult.get("patientId"), doctorId);
        Long recordId = jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
        String presNo = "CP" + id + System.currentTimeMillis();
        jdbc.update("""
                INSERT INTO prescription(pres_no,reg_id,record_id,patient_id,doctor_id,diagnosis,advice,total_amount,
                    status,create_time,create_by,deleted)
                VALUES (?,?,?,?,?,'在线复诊续方','请核对用法用量，完成缴费后按医嘱取药',?,1,NOW(),?,0)
                """, presNo, regId, recordId, consult.get("patientId"), doctorId,
                drug.get("price"), user.getUsername());
        Long prescriptionId = jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
        jdbc.update("""
                INSERT INTO prescription_item(pres_id,medicine_id,medicine_name,quantity,unit_price,dosage,frequency,
                    days,subtotal,create_time,deleted)
                SELECT ?,m.id,m.med_name,1,m.price,'遵医嘱','按原处方',7,m.price,NOW(),0 FROM medicine m WHERE m.id=?
                """, prescriptionId, drug.get("id"));
        jdbc.update("INSERT INTO consultation_message(consultation_id,sender_type,content) VALUES (?,'医生',?)",
                id, "已开具续方 " + presNo + "：" + drug.get("medicineName") + "；请到“缴费取药”完成缴费。");
        jdbc.update("""
                UPDATE online_consultation SET status='已开方',prescription_id=?,last_message_time=NOW() WHERE id=?
                """, prescriptionId, id);
        List<Map<String, Object>> owner = jdbc.queryForList("""
                SELECT user_id userId FROM patient WHERE id=? LIMIT 1
                """, consult.get("patientId"));
        if (!owner.isEmpty()) {
            publish(asLong(owner.get(0).get("userId")), asLong(consult.get("patientId")), "RX_PAY",
                    "在线复诊续方待缴费", "医生已开具续方 " + presNo + "，请核对药品并完成缴费。",
                    "/patient/prescriptions", prescriptionId);
        }
    }

    // ---------- 健康档案与用药提醒 ----------
    public List<Map<String, Object>> archive(LoginUser user) {
        Long patientId = patient(user);
        List<Map<String, Object>> visits = jdbc.queryForList("""
                SELECT r.id registrationId,r.reg_no regNo,COALESCE(s.work_date,DATE(m.signed_time)) visitDate,r.visit_status visitStatus,
                       d.dept_name deptName,e.name doctorName,
                       COALESCE(m.diagnosis,'') diagnosis,COALESCE(m.advice,'') advice
                FROM medical_record m JOIN registration r ON r.id=m.reg_id
                LEFT JOIN schedule s ON s.id=r.schedule_id
                LEFT JOIN department d ON d.id=r.dept_id LEFT JOIN employee e ON e.id=r.doctor_id
                WHERE m.patient_id=? AND m.deleted=0 AND m.status=2 AND r.visit_status=4
                  AND r.deleted=0 ORDER BY visitDate DESC,r.id DESC LIMIT 100
                """, patientId);
        for (Map<String, Object> visit : visits) {
            Long regId = asLong(visit.get("registrationId"));
            visit.put("prescriptions", jdbc.queryForList("""
                    SELECT p.id prescriptionId,p.status,p.pres_no presNo,pi.medicine_name medicineName,pi.quantity,pi.dosage,pi.frequency
                    FROM prescription p JOIN prescription_item pi ON pi.pres_id=p.id
                    WHERE p.reg_id=? AND p.deleted=0 AND pi.deleted=0
                    """, regId));
            visit.put("exams", jdbc.queryForList("""
                    SELECT o.order_no orderNo,oi.item_name itemName,oi.result_value resultValue,oi.abnormal_flag abnormalFlag
                    FROM exam_order o JOIN exam_order_item oi ON oi.order_id=o.id
                    WHERE o.reg_id=? AND o.deleted=0 AND oi.deleted=0
                    """, regId));
            visit.put("charges", jdbc.queryForList("""
                    SELECT charge_no chargeNo,amount,pay_status payStatus,pay_type payType
                    FROM charge WHERE reg_id=? AND deleted=0 ORDER BY id
                    """, regId));
        }
        return visits;
    }

    public List<Map<String, Object>> healthRecords(LoginUser user, String type) {
        String sql = """
                SELECT id,patient_id patientId,type,value1,value2,measured_at measuredAt,note
                FROM health_record WHERE patient_id=? AND deleted=0
                """ + (StringUtils.hasText(type) ? " AND type=?" : "") + " ORDER BY measured_at DESC,id DESC";
        return StringUtils.hasText(type)
                ? jdbc.queryForList(sql, patient(user), type)
                : jdbc.queryForList(sql, patient(user));
    }

    public Long addHealthRecord(Map<String, Object> dto, LoginUser user) {
        String type = required(dto.get("type"), "记录类型");
        if (!Set.of("血压", "血糖", "体重").contains(type)) {
            throw new BizException(ErrorCode.PARAM_ERROR, "仅支持血压、血糖和体重记录");
        }
        BigDecimal value1 = decimal(dto.get("value1"));
        BigDecimal value2 = dto.get("value2") == null ? null : decimal(dto.get("value2"));
        if ("血压".equals(type) && (value1.doubleValue() < 40 || value1.doubleValue() > 260
                || value2 == null || value2.doubleValue() < 20 || value2.doubleValue() > 180)) {
            throw new BizException(ErrorCode.PARAM_ERROR, "血压数值超出可记录范围");
        }
        LocalDateTime measured = dto.get("measuredAt") == null ? LocalDateTime.now()
                : asLocalDateTime(dto.get("measuredAt"));
        jdbc.update("""
                INSERT INTO health_record(patient_id,type,value1,value2,measured_at,note)
                VALUES (?,?,?,?,?,?)
                """, patient(user), type, value1, value2, measured, Objects.toString(dto.get("note"), ""));
        return jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }

    public List<Map<String, Object>> reminders(LoginUser user) {
        return jdbc.queryForList("""
                SELECT r.id,r.prescription_id prescriptionId,r.remind_time remindTime,r.enabled,
                       p.pres_no presNo,GROUP_CONCAT(DISTINCT pi.medicine_name) medicines
                FROM medication_reminder r JOIN prescription p ON p.id=r.prescription_id
                LEFT JOIN prescription_item pi ON pi.pres_id=p.id
                WHERE r.patient_id=? GROUP BY r.id,p.id
                ORDER BY r.remind_time
                """, patient(user));
    }

    public Long saveReminder(Map<String, Object> dto, LoginUser user) {
        Long prescriptionId = asLong(dto.get("prescriptionId"));
        Integer count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM prescription WHERE id=? AND patient_id=? AND status>=3 AND deleted=0
                """, Integer.class, prescriptionId, patient(user));
        if (count == null || count == 0) throw new BizException(ErrorCode.BIZ_ERROR, "处方发药后才能设置用药提醒");
        LocalTime time;
        try {
            time = LocalTime.parse(Objects.toString(dto.get("time"), "08:00"));
        } catch (Exception ex) {
            throw new BizException(ErrorCode.PARAM_ERROR, "提醒时间格式应为 HH:mm");
        }
        jdbc.update("""
                INSERT INTO medication_reminder(patient_id,prescription_id,remind_time,enabled)
                VALUES (?,?,?,1)
                ON DUPLICATE KEY UPDATE remind_time=VALUES(remind_time),enabled=1,last_sent_date=NULL
                """, patient(user), prescriptionId, Time.valueOf(time));
        return prescriptionId;
    }

    public int sendDueReminders() {
        List<Map<String, Object>> due = jdbc.queryForList("""
                SELECT r.id,r.patient_id patientId,p.user_id userId,
                       (SELECT GROUP_CONCAT(medicine_name) FROM prescription_item pi WHERE pi.pres_id=r.prescription_id) medicines
                FROM medication_reminder r JOIN patient p ON p.id=r.patient_id
                WHERE r.enabled=1 AND r.remind_time<=CURTIME()
                  AND (r.last_sent_date IS NULL OR r.last_sent_date<CURDATE())
                """);
        for (Map<String, Object> row : due) {
            publish(asLong(row.get("userId")), asLong(row.get("patientId")), "SYSTEM", "用药提醒",
                    "请按医嘱服用：" + Objects.toString(row.get("medicines"), "今日处方药品"), "/patient/archive",
                    asLong(row.get("id")) * 100_000_000L
                            + Long.parseLong(LocalDate.now().format(java.time.format.DateTimeFormatter.BASIC_ISO_DATE)));
            jdbc.update("UPDATE medication_reminder SET last_sent_date=CURDATE() WHERE id=?", row.get("id"));
        }
        return due.size();
    }

    public Map<String, Object> examTrend(String itemCode, LoginUser user) {
        Long patientId = patient(user);
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT o.reported_time resultDate,oi.result_value resultValue,oi.result_unit resultUnit,
                       oi.reference_range referenceRange,oi.abnormal_flag abnormalFlag
                FROM exam_order o JOIN exam_order_item oi ON oi.order_id=o.id
                JOIN exam_item i ON i.id=oi.item_id
                WHERE o.patient_id=? AND i.item_code=? AND o.status=4 AND oi.status=3
                  AND o.deleted=0 AND oi.deleted=0
                ORDER BY o.reported_time,o.id
                """, patientId, itemCode);
        List<Map<String, Object>> source = jdbc.queryForList("""
                SELECT item_code itemCode,item_name itemName,reference_range referenceRange,
                       interpret_high interpretHigh,interpret_low interpretLow
                FROM exam_item WHERE item_code=? AND deleted=0 LIMIT 1
                """, itemCode);
        if (source.isEmpty()) throw new BizException(ErrorCode.NOT_FOUND, "检查项目不存在");
        Map<String, Object> result = new LinkedHashMap<>(source.get(0));
        result.put("rows", rows);
        result.put("hasEnoughHistory", rows.size() > 1);
        String high = Objects.toString(source.get(0).get("interpretHigh"), "");
        String low = Objects.toString(source.get(0).get("interpretLow"), "");
        result.put("interpretHigh", high);
        result.put("interpretLow", low);
        return result;
    }

    // ---------- 科普文章 ----------
    public List<Map<String, Object>> articles() {
        return jdbc.queryForList("""
                SELECT id,title,summary,category,cover,publish_time publishTime
                FROM hospital_announcement WHERE publish_status=2 AND deleted=0 AND category='科普'
                  AND (expire_time IS NULL OR expire_time>NOW())
                ORDER BY publish_time DESC,id DESC
                """);
    }

    public Map<String, Object> article(Long id) {
        return one("""
                SELECT id,title,summary,category,content,cover,publish_time publishTime
                FROM hospital_announcement WHERE id=? AND publish_status=2 AND deleted=0
                """, id);
    }

    private Long currentDoctor(LoginUser user) {
        List<Long> ids = jdbc.query("SELECT id FROM employee WHERE user_id=? AND emp_type=1 AND deleted=0 LIMIT 1",
                (rs, n) -> rs.getLong(1), user.getId());
        if (ids.isEmpty()) throw new BizException(ErrorCode.FORBIDDEN, "当前账号未关联医生档案");
        return ids.get(0);
    }

    private boolean positive(Object value) {
        return value != null && decimal(value).signum() > 0;
    }

    private BigDecimal decimal(Object value) {
        try {
            return value instanceof BigDecimal d ? d : new BigDecimal(String.valueOf(value));
        } catch (Exception ex) {
            throw new BizException(ErrorCode.PARAM_ERROR, "金额或数值格式不正确");
        }
    }

    private String chineseMoney(BigDecimal amount) {
        BigDecimal value = amount.setScale(2, RoundingMode.HALF_UP);
        long fen = value.movePointRight(2).longValueExact();
        long yuan = fen / 100;
        int jiao = (int) ((fen / 10) % 10);
        int cent = (int) (fen % 10);
        String digits = "零壹贰叁肆伍陆柒捌玖";
        String units = "仟佰拾亿仟佰拾万仟佰拾元角分";
        String nums = String.format("%012d%02d", yuan, jiao * 10 + cent);
        StringBuilder result = new StringBuilder();
        boolean zero = false;
        int start = units.length() - nums.length();
        for (int i = 0; i < nums.length(); i++) {
            int n = nums.charAt(i) - '0';
            int pos = i + start;
            if (n == 0) {
                zero = true;
            } else {
                if (zero && result.length() > 0 && result.charAt(result.length() - 1) != '零') result.append('零');
                result.append(digits.charAt(n)).append(units.charAt(pos));
                zero = false;
            }
        }
        String text = result.toString().replace("零元", "元").replaceAll("零{2,}", "零");
        return (text.isBlank() ? "零元" : text) + "整";
    }
    private String required(Object value, String label) {
        if (value == null || !StringUtils.hasText(String.valueOf(value))) {
            throw new BizException(ErrorCode.PARAM_ERROR, "请填写" + label);
        }
        return String.valueOf(value);
    }

    private Integer integer(Object value, String label) {
        try {
            return value instanceof Number n ? n.intValue() : Integer.valueOf(String.valueOf(value));
        } catch (Exception ex) {
            throw new BizException(ErrorCode.PARAM_ERROR, label + "格式不正确");
        }
    }

    private Long asLong(Object value) {
        return value instanceof Number n ? n.longValue() : value == null ? null : Long.valueOf(value.toString());
    }

    private int asInt(Object value) {
        return value instanceof Number n ? n.intValue() : value == null ? 0 : Integer.parseInt(value.toString());
    }

    private LocalDate asLocalDate(Object value) {
        if (value instanceof LocalDate d) return d;
        if (value instanceof java.sql.Date d) return d.toLocalDate();
        return LocalDate.parse(value.toString().substring(0, 10));
    }

    private LocalDateTime asLocalDateTime(Object value) {
        if (value instanceof LocalDateTime t) return t;
        if (value instanceof Timestamp t) return t.toLocalDateTime();
        return value == null ? null : LocalDateTime.parse(value.toString().replace(' ', 'T'));
    }

    private boolean validIdCard(String value) {
        if (!value.matches("^[1-9]\\d{5}(18|19|20)\\d{2}(0[1-9]|1[0-2])"
                + "(0[1-9]|[12]\\d|3[01])\\d{3}[\\dX]$")) return false;
        try {
            LocalDate.parse(value.substring(6, 14), java.time.format.DateTimeFormatter.BASIC_ISO_DATE);
        } catch (Exception ex) {
            return false;
        }
        int[] weights = {7, 9, 10, 5, 8, 4, 2, 1, 6, 3, 7, 9, 10, 5, 8, 4, 2};
        char[] codes = {'1', '0', 'X', '9', '8', '7', '6', '5', '4', '3', '2'};
        int sum = 0;
        for (int i = 0; i < 17; i++) sum += (value.charAt(i) - '0') * weights[i];
        return codes[sum % 11] == value.charAt(17);
    }
}
