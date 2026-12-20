package com.clinic.module.registration.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.clinic.module.audit.service.AuditLogService;
import com.clinic.module.clinic.support.VisitStatuses;
import com.clinic.module.payment.service.PaymentService;
import com.clinic.module.registration.entity.Registration;
import com.clinic.module.registration.mapper.RegistrationMapper;
import com.clinic.module.schedule.service.ScheduleService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.BadSqlGrammarException;
import org.springframework.dao.TransientDataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.math.BigDecimal;
import java.util.List;

/**
 * 挂号有效期的唯一业务口径。列表、签到、接诊等入口都先触发同一套惰性处理：
 * 过期挂号转到独立状态 7，并为次日起的爽约挂号生成一次幂等提醒。
 */
@Service
public class RegistrationLifecycleService {
    private static final Logger log = LoggerFactory.getLogger(RegistrationLifecycleService.class);

    private final RegistrationMapper registrationMapper;
    private final ScheduleService scheduleService;
    private final AuditLogService auditLogService;
    private final PaymentService paymentService;
    private final JdbcTemplate jdbc;
    private final TransactionTemplate transactionTemplate;
    private final int paymentTimeoutMinutes;

    public RegistrationLifecycleService(RegistrationMapper registrationMapper,
                                        ScheduleService scheduleService,
                                        AuditLogService auditLogService,
                                        PaymentService paymentService,
                                        JdbcTemplate jdbc,
                                        PlatformTransactionManager transactionManager,
                                        @Value("${clinic.registration.payment-timeout-minutes:30}")
                                        int paymentTimeoutMinutes) {
        this.registrationMapper = registrationMapper;
        this.scheduleService = scheduleService;
        this.auditLogService = auditLogService;
        this.paymentService = paymentService;
        this.jdbc = jdbc;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
        this.paymentTimeoutMinutes = Math.max(1, paymentTimeoutMinutes);
    }

    public static LocalDateTime validUntil(LocalDate workDate) {
        return workDate.plusDays(6).atTime(23, 59, 59);
    }

    public static boolean isExpired(Registration registration, LocalDateTime now) {
        return registration == null || registration.getValidUntil() == null
                || !registration.getValidUntil().isAfter(now);
    }

    public static int remainingDays(LocalDateTime validUntil, LocalDate today) {
        if (validUntil == null) {
            return 0;
        }
        return (int) Math.max(0, ChronoUnit.DAYS.between(today, validUntil.toLocalDate()));
    }

    public LocalDateTime paymentDeadline(LocalDateTime regTime) {
        return regTime.plusMinutes(paymentTimeoutMinutes);
    }

    public int paymentTimeoutMinutes() {
        return paymentTimeoutMinutes;
    }

    /**
     * 查询时惰性执行，防重复由条件更新和 notification.dedupe_key 双重保证。
     */
    public void touch() {
        transactionTemplate.executeWithoutResult(status -> {
            expirePaymentDueInternal();
            expireDueInternal();
        });
        try {
            // 提醒是可由下一次读取补做的旁路动作，单独成事务，不能拖垮队列/工作台读取。
            // 并发请求仍可能同时写同一个唯一键，输掉锁的一方由下一次读取或已成功的请求完成提醒。
            transactionTemplate.executeWithoutResult(status -> remindNoShowsInternal());
        } catch (TransientDataAccessException concurrentReminder) {
            log.debug("跳过本轮并发爽约提醒生成，后续读取会幂等补齐", concurrentReminder);
        } catch (BadSqlGrammarException schemaMismatch) {
            log.error("爽约提醒已跳过：notification 缺少 m20 创建的 dedupe_key/唯一索引。"
                    + "请按 README 顺序执行 m20 → m21 → m22 后重试", schemaMismatch);
        }
    }

    @Transactional
    public void expireDue() {
        expireDueInternal();
    }

    /**
     * 未缴费挂号只保留 payment_deadline，不占医生有效预约。超时后进入独立状态 9。
     */
    @Transactional
    public void expirePaymentDue() {
        expirePaymentDueInternal();
    }

    private void expirePaymentDueInternal() {
        LocalDateTime now = LocalDateTime.now();
        List<Registration> due = registrationMapper.selectList(Wrappers.<Registration>lambdaQuery()
                .eq(Registration::getVisitStatus, VisitStatuses.WAITING)
                .isNull(Registration::getValidUntil)
                .isNotNull(Registration::getPaymentDeadline)
                .le(Registration::getPaymentDeadline, now));
        for (Registration registration : due) {
            int changed = registrationMapper.update(null, Wrappers.<Registration>lambdaUpdate()
                    .eq(Registration::getId, registration.getId())
                    .eq(Registration::getVisitStatus, VisitStatuses.WAITING)
                    .isNull(Registration::getValidUntil)
                    .le(Registration::getPaymentDeadline, now)
                    .set(Registration::getVisitStatus, VisitStatuses.PAYMENT_TIMED_OUT)
                    .set(Registration::getCancelReason, "超时未缴费自动取消")
                    .set(Registration::getCancelTime, now)
                    .set(Registration::getActiveFlag, null));
            if (changed == 0) {
                continue;
            }
            if (Integer.valueOf(1).equals(registration.getActiveFlag())) {
                scheduleService.release(registration.getScheduleId());
            }
            jdbc.update("""
                    UPDATE charge SET pay_status=4,update_time=NOW()
                    WHERE reg_id=? AND pres_id IS NULL AND exam_order_id IS NULL
                      AND pay_status=1 AND deleted=0
                    """, registration.getId());
            auditLogService.record("REGISTRATION", "PAYMENT_TIMEOUT_CANCEL", "REGISTRATION",
                    registration.getId(), registration.getRegNo(), null,
                    "未缴费挂号超过缴费时限自动取消",
                    "状态=待缴费；缴费截止=" + registration.getPaymentDeadline(),
                    "状态=超时已取消；号源名额已释放");
        }
    }

    private void expireDueInternal() {
        LocalDateTime now = LocalDateTime.now();
        List<Registration> due = registrationMapper.selectList(Wrappers.<Registration>lambdaQuery()
                .eq(Registration::getVisitStatus, VisitStatuses.WAITING)
                .isNull(Registration::getCheckinTime)
                .isNotNull(Registration::getValidUntil)
                .le(Registration::getValidUntil, now));
        for (Registration registration : due) {
            int changed = registrationMapper.update(null, Wrappers.<Registration>lambdaUpdate()
                    .eq(Registration::getId, registration.getId())
                    .eq(Registration::getVisitStatus, VisitStatuses.WAITING)
                    .isNull(Registration::getCheckinTime)
                    .le(Registration::getValidUntil, now)
                    .set(Registration::getVisitStatus, VisitStatuses.EXPIRED)
                    .set(Registration::getCancelReason, "挂号已过期")
                    .set(Registration::getActiveFlag, null));
            if (changed == 0) {
                continue;
            }
            if (Integer.valueOf(1).equals(registration.getActiveFlag())) {
                scheduleService.release(registration.getScheduleId());
            }
            closeRegistrationCharge(registration);
            auditLogService.record("REGISTRATION", "EXPIRE", "REGISTRATION",
                    registration.getId(), registration.getRegNo(), null,
                    "挂号超过有效期自动失效",
                    "状态=待就诊；有效期至=" + registration.getValidUntil(),
                    "状态=已过期；号源名额已释放");
        }
    }

    private void closeRegistrationCharge(Registration registration) {
        List<RegistrationCharge> charges = jdbc.query("""
                SELECT id,patient_id,amount,pay_status FROM charge
                WHERE reg_id=? AND pres_id IS NULL AND exam_order_id IS NULL
                  AND reg_fee>0 AND deleted=0 AND pay_status IN (1,2)
                """, (rs, rowNum) -> new RegistrationCharge(
                rs.getLong("id"), rs.getLong("patient_id"),
                rs.getBigDecimal("amount"), rs.getInt("pay_status")), registration.getId());
        for (RegistrationCharge charge : charges) {
            if (charge.payStatus() == 1) {
                jdbc.update("""
                        UPDATE charge SET pay_status=4,update_time=NOW()
                        WHERE id=? AND pay_status=1 AND deleted=0
                        """, charge.id());
            } else {
                int changed = jdbc.update("""
                        UPDATE charge SET pay_status=3,refund_time=NOW(),refund_reason='挂号已过期',
                            update_time=NOW()
                        WHERE id=? AND pay_status=2 AND deleted=0
                        """, charge.id());
                if (changed > 0) {
                    paymentService.refund(charge.id(), charge.patientId(), charge.amount(),
                            null, "挂号已过期自动退回挂号费");
                }
            }
        }
    }

    /**
     * 不使用通用 VISIT_REMIND 的“按日去重”，而是按挂号永久去重，确保同一挂号只提醒一次。
     */
    @Transactional
    public void remindNoShows() {
        remindNoShowsInternal();
    }

    private void remindNoShowsInternal() {
        LocalDate today = LocalDate.now();
        LocalDateTime now = LocalDateTime.now();
        List<NoShowReminder> rows = jdbc.query("""
                SELECT r.id,r.patient_id patient_id,r.reg_no,s.work_date,r.valid_until,
                       p.user_id account_user_id,
                       (SELECT f.account_user_id FROM patient_family f
                        WHERE f.patient_id=r.patient_id AND f.deleted=0
                        ORDER BY f.is_default DESC,f.update_time DESC,f.id DESC LIMIT 1) managed_user_id
                FROM registration r
                JOIN schedule s ON s.id=r.schedule_id AND s.deleted=0
                JOIN patient p ON p.id=r.patient_id AND p.deleted=0
                WHERE r.deleted=0 AND r.visit_status=1 AND r.checkin_time IS NULL
                  AND s.work_date < ? AND r.valid_until >= ?
                """, (rs, rowNum) -> new NoShowReminder(
                rs.getLong("id"), rs.getLong("patient_id"), rs.getString("reg_no"),
                rs.getObject("work_date", LocalDate.class),
                rs.getObject("valid_until", LocalDateTime.class),
                (Long) rs.getObject("account_user_id"), (Long) rs.getObject("managed_user_id")),
                today, now);
        for (NoShowReminder row : rows) {
            Long recipient = row.accountUserId() != null ? row.accountUserId() : row.managedUserId();
            if (recipient == null) {
                continue;
            }
            String content = "您 " + monthDay(row.workDate()) + "的挂号未就诊，可在有效期内重新选择时间或直接到院就诊，"
                    + "有效期至 " + monthDay(row.validUntil().toLocalDate());
            String dedupeKey = "NO_SHOW_REMIND:" + row.id();
            jdbc.update("""
                    INSERT IGNORE INTO notification
                    (user_id,patient_id,type,title,content,link_path,business_id,dedupe_key,create_time,deleted)
                    VALUES (?,?,'VISIT_REMIND','挂号未就诊提醒',?,'/patient/appointments',?,?,NOW(),0)
                    """, recipient, row.patientId(), content, row.id(), dedupeKey);
        }
    }

    private String monthDay(LocalDate date) {
        return date.getMonthValue() + " 月 " + date.getDayOfMonth() + " 日";
    }

    private record NoShowReminder(Long id, Long patientId, String regNo, LocalDate workDate,
                                  LocalDateTime validUntil, Long accountUserId, Long managedUserId) {
    }

    private record RegistrationCharge(Long id, Long patientId, BigDecimal amount, int payStatus) {
    }
}
