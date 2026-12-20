package com.clinic.module.clinic.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.clinic.common.BizException;
import com.clinic.common.ErrorCode;
import com.clinic.module.clinic.dto.QueueVO;
import com.clinic.module.clinic.support.VisitDoctorGuard;
import com.clinic.module.clinic.support.VisitStatuses;
import com.clinic.module.registration.service.RegistrationLifecycleService;
import com.clinic.security.LoginUser;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.sql.Date;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.Period;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 医生工作队列。列表和页签数量共用同一组 where 条件，避免“数字有、列表没有”。
 */
@Service
public class ClinicQueueService {
    private static final String FROM = """
            FROM registration r
            JOIN schedule s ON s.id=r.schedule_id AND s.deleted=0
            JOIN patient p ON p.id=r.patient_id AND p.deleted=0
            JOIN employee doc ON doc.id=r.doctor_id
            JOIN department d ON d.id=r.dept_id
            LEFT JOIN medical_record mr ON mr.reg_id=r.id AND mr.deleted=0
            """;
    private static final String VALID_UNTIL =
            "COALESCE(r.valid_until,TIMESTAMP(DATE_ADD(s.work_date,INTERVAL 6 DAY),'23:59:59'))";

    private final JdbcTemplate jdbc;
    private final VisitDoctorGuard doctorGuard;
    private final RegistrationLifecycleService registrationLifecycle;

    public ClinicQueueService(JdbcTemplate jdbc, VisitDoctorGuard doctorGuard,
                              RegistrationLifecycleService registrationLifecycle) {
        this.jdbc = jdbc;
        this.doctorGuard = doctorGuard;
        this.registrationLifecycle = registrationLifecycle;
    }

    public IPage<QueueVO> page(long page, long size, String tab, String keyword,
                               Long deptId, LoginUser user) {
        Long doctorId = requireDoctor(user);
        registrationLifecycle.touch();
        long safePage = Math.max(1, page);
        long safeSize = Math.min(100, Math.max(1, size));
        Scope scope = scope(tab, doctorId, keyword, deptId);
        Long total = jdbc.queryForObject("SELECT COUNT(*) " + FROM + scope.where(), Long.class,
                scope.args().toArray());
        List<Object> args = new ArrayList<>(scope.args());
        args.add(safeSize);
        args.add((safePage - 1) * safeSize);
        List<QueueVO> records = jdbc.query("""
                SELECT r.id,r.reg_no,r.patient_id,p.name patient_name,p.gender patient_gender,
                       p.birthday patient_birthday,p.phone patient_phone,
                       p.allergy_history,r.doctor_id,doc.name doctor_name,r.dept_id,d.dept_name,
                       r.schedule_id,s.work_date,s.time_slot,r.visit_status,r.reg_time,
                       r.valid_until,r.checkin_time,r.completed_time,r.reschedule_count,
                       mr.id record_id,mr.diagnosis,
                       CASE WHEN r.reg_fee<=0 OR EXISTS(
                           SELECT 1 FROM charge c WHERE c.reg_id=r.id AND c.pres_id IS NULL
                             AND c.exam_order_id IS NULL AND c.pay_status=2 AND c.reg_fee>0
                             AND c.deleted=0
                       ) THEN 1 ELSE 0 END fee_paid,
                       (SELECT COUNT(*) FROM exam_order eo WHERE eo.reg_id=r.id
                          AND eo.status NOT IN (5,6) AND eo.deleted=0) examination_count,
                       (SELECT COUNT(*) FROM prescription pr WHERE pr.reg_id=r.id
                          AND pr.deleted=0) prescription_count,
                       (SELECT COUNT(*) FROM exam_order eo WHERE eo.reg_id=r.id
                          AND eo.status NOT IN (5,6) AND eo.deleted=0) report_total,
                       (SELECT COUNT(*) FROM exam_order eo WHERE eo.reg_id=r.id
                          AND eo.status=4 AND eo.doctor_reviewed_time IS NULL
                          AND eo.deleted=0) report_ready,
                       (SELECT COUNT(*) FROM exam_order eo WHERE eo.reg_id=r.id
                          AND eo.status=4 AND eo.doctor_reviewed_time IS NOT NULL
                          AND eo.deleted=0) report_reviewed
                """ + FROM + scope.where() + scope.orderBy() + " LIMIT ? OFFSET ?",
                (rs, rowNum) -> {
                    LocalDate birthday = rs.getObject("patient_birthday", LocalDate.class);
                    int status = rs.getInt("visit_status");
                    int canonicalStatus = status == 3 || status == 8 ? VisitStatuses.IN_PROGRESS : status;
                    LocalDate workDate = rs.getObject("work_date", LocalDate.class);
                    LocalDateTime validUntil = rs.getObject("valid_until", LocalDateTime.class);
                    LocalDateTime checkinTime = rs.getObject("checkin_time", LocalDateTime.class);
                    int totalReports = rs.getInt("report_total");
                    int ready = rs.getInt("report_ready");
                    int reviewed = rs.getInt("report_reviewed");
                    String reportStatus = totalReports == 0 ? "NONE"
                            : ready > 0 ? "READY"
                            : reviewed < totalReports ? "UNREPORTED" : "VIEWED";
                    boolean assigned = doctorId.equals(rs.getLong("doctor_id"));
                    boolean canStart = assigned && canonicalStatus == VisitStatuses.WAITING
                            && validUntil != null && validUntil.isAfter(LocalDateTime.now())
                            && (workDate == null || !workDate.isAfter(LocalDate.now()) || checkinTime != null);
                    boolean canSupplement = assigned && canonicalStatus == VisitStatuses.WAITING
                            && checkinTime == null && workDate != null
                            && workDate.isBefore(LocalDate.now())
                            && validUntil != null && validUntil.isAfter(LocalDateTime.now());
                    return new QueueVO(
                            rs.getLong("id"), rs.getString("reg_no"), rs.getLong("patient_id"),
                            rs.getString("patient_name"), rs.getInt("patient_gender"),
                            birthday == null ? null : Period.between(birthday, LocalDate.now()).getYears(),
                            "no_show".equals(scope.tab()) ? rs.getString("patient_phone") : null,
                            rs.getString("allergy_history"), rs.getLong("doctor_id"),
                            rs.getString("doctor_name"), rs.getLong("dept_id"),
                            rs.getString("dept_name"), workDate, rs.getString("time_slot"),
                            canonicalStatus, rs.getObject("reg_time", LocalDateTime.class), assigned,
                            validUntil, checkinTime, rs.getObject("completed_time", LocalDateTime.class),
                            rs.getInt("reschedule_count"), RegistrationLifecycleService.remainingDays(
                                    validUntil, LocalDate.now()), rs.getInt("fee_paid") == 1,
                            canStart, canSupplement,
                            (Long) rs.getObject("record_id"), rs.getString("diagnosis"),
                            rs.getInt("examination_count"), rs.getInt("prescription_count"),
                            reportStatus, ready);
                }, args.toArray());
        Page<QueueVO> result = new Page<>(safePage, safeSize, total == null ? 0 : total);
        result.setRecords(records);
        return result;
    }

    public Map<String, Long> summary(String keyword, Long deptId, LoginUser user) {
        Long doctorId = requireDoctor(user);
        registrationLifecycle.touch();
        Map<String, Long> counts = new LinkedHashMap<>();
        counts.put("pending", count(scope("pending", doctorId, keyword, deptId)));
        counts.put("inProgress", count(scope("in_progress", doctorId, keyword, deptId)));
        counts.put("completed", count(scope("completed", doctorId, keyword, deptId)));
        counts.put("noShow", count(scope("no_show", doctorId, keyword, deptId)));
        return counts;
    }

    private long count(Scope scope) {
        Long value = jdbc.queryForObject("SELECT COUNT(*) " + FROM + scope.where(), Long.class,
                scope.args().toArray());
        return value == null ? 0 : value;
    }

    private Scope scope(String requestedTab, Long doctorId, String keyword, Long deptId) {
        String tab = normalizeTab(requestedTab);
        StringBuilder where = new StringBuilder(" WHERE r.deleted=0 AND r.doctor_id=? ");
        List<Object> args = new ArrayList<>();
        args.add(doctorId);
        switch (tab) {
            case "in_progress" -> where.append(" AND r.visit_status IN (2,3,8) ");
            case "completed" -> where.append("""
                     AND r.visit_status=4
                     AND r.completed_time>=CURDATE()
                     AND r.completed_time<DATE_ADD(CURDATE(),INTERVAL 1 DAY)
                    """);
            case "no_show" -> where.append(" AND r.visit_status=1 AND r.checkin_time IS NULL")
                    .append(" AND s.work_date<CURDATE() AND ")
                    .append(VALID_UNTIL).append(">=NOW() ");
            default -> where.append(" AND r.visit_status=1 AND ").append(VALID_UNTIL)
                    .append(">=NOW() AND (s.work_date=CURDATE() OR r.checkin_time IS NOT NULL) ");
        }
        if (StringUtils.hasText(keyword)) {
            String like = "%" + keyword.trim() + "%";
            where.append(" AND (p.name LIKE ? OR p.phone LIKE ? OR r.reg_no LIKE ?) ");
            args.add(like);
            args.add(like);
            args.add(like);
        }
        if (deptId != null) {
            where.append(" AND r.dept_id=? ");
            args.add(deptId);
        }
        String orderBy = switch (tab) {
            case "completed" -> " ORDER BY r.completed_time DESC,r.id DESC ";
            case "no_show" -> " ORDER BY s.work_date ASC,s.time_slot ASC,r.id ";
            case "in_progress" -> " ORDER BY r.reg_time ASC,r.id ";
            default -> """
                     ORDER BY CASE WHEN s.work_date=CURDATE() THEN 0
                                   WHEN s.work_date<CURDATE() THEN 1 ELSE 2 END,
                              s.work_date ASC,s.time_slot ASC,r.reg_time ASC,r.id
                    """;
        };
        return new Scope(tab, where.toString(), orderBy, args);
    }

    private String normalizeTab(String value) {
        if (!StringUtils.hasText(value)) {
            return "pending";
        }
        return switch (value.trim().toLowerCase()) {
            case "in_progress", "in-progress", "progress" -> "in_progress";
            case "completed", "done" -> "completed";
            case "no_show", "no-show", "noshow", "missed" -> "no_show";
            default -> "pending";
        };
    }

    private Long requireDoctor(LoginUser user) {
        Long doctorId = doctorGuard.employeeIdOf(user);
        if (user == null || !"doctor".equals(user.getRoleCode()) || doctorId == null) {
            throw new BizException(ErrorCode.FORBIDDEN, "仅绑定医生档案的接诊医生可以查看医生队列");
        }
        return doctorId;
    }

    private record Scope(String tab, String where, String orderBy, List<Object> args) {
    }
}
