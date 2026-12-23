package com.clinic.module.dashboard.service;

import com.clinic.common.BizException;
import com.clinic.common.ErrorCode;
import com.clinic.module.clinic.dto.ReportReminderVO;
import com.clinic.module.clinic.service.ReportReminderService;
import com.clinic.module.clinic.service.ClinicQueueService;
import com.clinic.module.dashboard.dto.DashboardBreakdownVO;
import com.clinic.module.dashboard.dto.DashboardCardVO;
import com.clinic.module.dashboard.dto.DashboardItemVO;
import com.clinic.module.dashboard.dto.DashboardItemsVO;
import com.clinic.module.pharmacy.dto.MedicineStockVO;
import com.clinic.module.pharmacy.service.PharmacyService;
import com.clinic.module.report.dto.ChartPointVO;
import com.clinic.module.report.service.ReportService;
import com.clinic.module.registration.service.RegistrationLifecycleService;
import com.clinic.module.registration.service.RegistrationService;
import com.clinic.security.LoginUser;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class DashboardService {
    private static final Map<String, List<String>> ROLE_CARDS = Map.of(
            "admin", List.of("admin-registrations-today", "admin-revenue-today", "admin-exceptions",
                    "admin-departments", "admin-employees", "admin-visit-trend"),
            "doctor", List.of("doctor-waiting", "doctor-in-progress", "doctor-no-show", "doctor-report-reminders",
                    "doctor-followups-today", "doctor-schedule"),
            "examiner", List.of("examiner-waiting", "examiner-reported-today", "examiner-overdue"),
            "pharmacist", List.of("pharmacist-dispense-pending", "pharmacist-stock-alerts",
                    "pharmacist-dispensed-today"),
            "cashier", List.of("cashier-pending-registration", "cashier-pending-exam", "cashier-pending-prescription",
                    "cashier-collected-today", "cashier-refunds-pending", "registrar-checkin-pending",
                    "registrar-tight-departments",
                    "registrar-cancellations-pending")
    );

    private final JdbcTemplate jdbc;
    private final ReportService reportService;
    private final ReportReminderService reminderService;
    private final PharmacyService pharmacyService;
    private final ClinicQueueService clinicQueueService;
    private final RegistrationLifecycleService registrationLifecycle;
    private final RegistrationService registrationService;

    public DashboardService(JdbcTemplate jdbc, ReportService reportService,
                            ReportReminderService reminderService, PharmacyService pharmacyService,
                            ClinicQueueService clinicQueueService,
                            RegistrationLifecycleService registrationLifecycle,
                            RegistrationService registrationService) {
        this.jdbc = jdbc;
        this.reportService = reportService;
        this.reminderService = reminderService;
        this.pharmacyService = pharmacyService;
        this.clinicQueueService = clinicQueueService;
        this.registrationLifecycle = registrationLifecycle;
        this.registrationService = registrationService;
    }

    public DashboardCardVO card(LoginUser user, String key) {
        return build(user, key).card();
    }

    public DashboardItemsVO items(LoginUser user, String key) {
        DashboardResult result = build(user, key);
        return new DashboardItemsVO(key, result.card().title(), result.card().subtitle(),
                result.card().filters(), result.items());
    }

    private DashboardResult build(LoginUser user, String key) {
        if (user == null || !ROLE_CARDS.getOrDefault(user.getRoleCode(), List.of()).contains(key)) {
            throw new BizException(ErrorCode.FORBIDDEN, "当前角色无权查看该工作台卡片");
        }
        return switch (key) {
            case "admin-registrations-today" -> adminRegistrationsToday();
            case "admin-revenue-today" -> adminRevenueToday();
            case "admin-exceptions" -> adminExceptions();
            case "admin-departments" -> adminDepartments();
            case "admin-employees" -> adminEmployees();
            case "admin-visit-trend" -> adminVisitTrend();
            case "doctor-waiting" -> doctorQueue(user, "doctor-waiting", "待接诊（今日及已签到）", "pending", "当前没有待接诊患者");
            case "doctor-in-progress" -> doctorQueue(user, "doctor-in-progress", "接诊中", "in_progress", "当前没有接诊中的患者");
            case "doctor-no-show" -> doctorQueue(user, "doctor-no-show", "爽约未到", "no_show", "当前没有有效期内未到的患者");
            case "doctor-report-reminders" -> doctorReportReminders(user);
            case "doctor-followups-today" -> doctorFollowUpsToday(user);
            case "doctor-schedule" -> doctorSchedule(user);
            case "examiner-waiting" -> examinerWaiting();
            case "examiner-reported-today" -> examinerReportedToday();
            case "examiner-overdue" -> examinerOverdue();
            case "pharmacist-dispense-pending" -> pharmacistDispensePending();
            case "pharmacist-stock-alerts" -> pharmacistStockAlerts();
            case "pharmacist-dispensed-today" -> pharmacistDispensedToday();
            case "cashier-pending-registration" -> cashierPendingRegistration();
            case "cashier-pending-exam" -> cashierPendingExam();
            case "cashier-pending-prescription" -> cashierPendingPrescription();
            case "cashier-collected-today" -> cashierCollectedToday();
            case "cashier-refunds-pending" -> cashierRefundsPending();
            case "registrar-checkin-pending" -> registrarCheckinPending();
            case "registrar-tight-departments" -> registrarTightDepartments();
            case "registrar-cancellations-pending" -> registrarCancellationsPending();
            default -> throw new BizException(ErrorCode.NOT_FOUND, "工作台卡片不存在");
        };
    }

    private DashboardResult adminRegistrationsToday() {
        String base = """
                FROM registration r JOIN schedule s ON s.id=r.schedule_id
                LEFT JOIN patient p ON p.id=r.patient_id LEFT JOIN department d ON d.id=r.dept_id
                LEFT JOIN employee e ON e.id=r.doctor_id
                WHERE r.deleted=0 AND s.deleted=0 AND s.work_date=CURDATE()
                """;
        long count = count("SELECT COUNT(*) " + base);
        return countResult("admin-registrations-today", "今日号源挂号量", count, "笔",
                count == 0 ? "今日暂无挂号" : "查看今日号源全部挂号（含退号/退费）", "info",
                List.of("日期：" + LocalDate.now()), List.of(),
                items("SELECT r.reg_no primaryText, COALESCE(p.name,'姓名待确认') secondaryText, " +
                                "CONCAT_WS(' · ',d.dept_name,e.name,s.time_slot) metaText, " +
                                "CASE r.visit_status WHEN 1 THEN '待接诊' WHEN 2 THEN '接诊中' WHEN 4 THEN '已完成' " +
                                "WHEN 5 THEN '已退号' WHEN 6 THEN '已退费' WHEN 7 THEN '已过期' " +
                                "WHEN 9 THEN '超时未缴取消' ELSE '处理中' END statusText " +
                                base + " ORDER BY r.reg_time DESC"));
    }

    private DashboardResult adminRevenueToday() {
        BigDecimal amount = decimal(jdbc.queryForObject("""
                SELECT COALESCE(SUM(amount),0) FROM charge
                WHERE deleted=0 AND pay_status=2 AND DATE(pay_time)=CURDATE()
                """, BigDecimal.class));
        List<DashboardItemVO> items = items("""
                SELECT c.charge_no primaryText, COALESCE(p.name,'姓名待确认') secondaryText,
                       CONCAT('¥',FORMAT(c.amount,2),' · ',DATE_FORMAT(c.pay_time,'%H:%i')) metaText,
                       '已支付' statusText
                FROM charge c LEFT JOIN patient p ON p.id=c.patient_id
                WHERE c.deleted=0 AND c.pay_status=2 AND DATE(c.pay_time)=CURDATE()
                ORDER BY c.pay_time DESC
                """);
        return new DashboardResult(card("admin-revenue-today", "今日营收", "¥" + amount.setScale(2),
                        "元", amount.signum() == 0 ? "今日暂无已收款项" : "点击查看今日收款明细",
                        "success", false, List.of(), List.of(), List.of("日期：" + LocalDate.now())), items);
    }

    private DashboardResult adminExceptions() {
        List<DashboardItemVO> items = new ArrayList<>();
        long conflicts = count("""
                SELECT COUNT(*) FROM schedule s
                WHERE s.deleted=0 AND s.work_date>=CURDATE()
                  AND (s.remain_num<0 OR s.remain_num>s.total_num OR s.remain_num <>
                      GREATEST(s.total_num-(SELECT COUNT(*) FROM registration r
                          WHERE r.schedule_id=s.id AND r.active_flag=1 AND r.deleted=0),0))
                """);
        if (conflicts > 0) {
            items.addAll(items("""
                    SELECT s.time_slot primaryText, CONCAT('余号 ',s.remain_num,' / 总数 ',s.total_num) secondaryText,
                           CONCAT(DATE_FORMAT(s.work_date,'%Y-%m-%d'),' · 排班ID ',s.id) metaText, '号源冲突' statusText
                    FROM schedule s WHERE s.deleted=0 AND s.work_date>=CURDATE()
                      AND (s.remain_num<0 OR s.remain_num>s.total_num OR s.remain_num <>
                          GREATEST(s.total_num-(SELECT COUNT(*) FROM registration r
                              WHERE r.schedule_id=s.id AND r.active_flag=1 AND r.deleted=0),0))
                    ORDER BY s.work_date DESC
                    """));
        }
        var stockPage = pharmacyService.stockPage(1, 10_000, null, true, null);
        long stockWarnings = stockPage.getTotal();
        for (MedicineStockVO stock : stockPage.getRecords()) {
            String warning = stock.warn() && stock.nearExpiryCount() > 0 ? "低库存 / 近效期"
                    : stock.warn() ? "低库存" : "近效期";
            items.add(new DashboardItemVO(stock.medName(), stock.spec(), "库存 " + stock.stockTotal(),
                    warning));
        }
        long auditAlerts = count("""
                SELECT COUNT(*) FROM operation_audit_log
                WHERE deleted=0 AND create_time>=DATE_SUB(NOW(),INTERVAL 7 DAY)
                  AND (module_code='ALERT' OR action_code LIKE '%ALERT%' OR action_code LIKE '%ANOMALY%')
                """);
        if (auditAlerts > 0) {
            items.addAll(items("""
                    SELECT summary primaryText, COALESCE(operator_name,'系统') secondaryText,
                           DATE_FORMAT(create_time,'%Y-%m-%d %H:%i') metaText, '审计告警' statusText
                    FROM operation_audit_log
                    WHERE deleted=0 AND create_time>=DATE_SUB(NOW(),INTERVAL 7 DAY)
                      AND (module_code='ALERT' OR action_code LIKE '%ALERT%' OR action_code LIKE '%ANOMALY%')
                    ORDER BY create_time DESC
                    """));
        }
        List<DashboardBreakdownVO> breakdown = List.of(
                new DashboardBreakdownVO("号源冲突", conflicts, "排班余号与有效挂号数不一致"),
                new DashboardBreakdownVO("库存预警", stockWarnings, "低库存、近效期或已过期"),
                new DashboardBreakdownVO("未处理审计告警", auditAlerts, "近 7 天异常审计事件"));
        long total = conflicts + stockWarnings + auditAlerts;
        DashboardCardVO card = card("admin-exceptions", "待处理异常", String.valueOf(total), "项",
                total == 0 ? "当前没有运营异常" : "点击查看异常明细", total == 0 ? "success" : "danger",
                total == 0, breakdown, List.of(), List.of("范围：号源冲突 / 库存预警 / 未处理审计告警"));
        return new DashboardResult(card, items);
    }

    private DashboardResult adminDepartments() {
        long count = count("SELECT COUNT(*) FROM department WHERE deleted=0");
        List<DashboardItemVO> items = items("""
                SELECT dept_name primaryText, COALESCE(location,'门诊') secondaryText,
                       CONCAT('排序 ',sort_no,' · ',CASE can_reg WHEN 1 THEN '开放挂号' ELSE '内部科室' END) metaText,
                       CASE status WHEN 1 THEN '启用' ELSE '停用' END statusText
                FROM department WHERE deleted=0 ORDER BY sort_no,id
                """);
        return countResult("admin-departments", "科室数量", count, "个",
                count == 0 ? "尚未配置科室" : "点击查看科室与挂号配置", "info",
                List.of("范围：全部科室", "状态按配置展示"), List.of(), items);
    }

    private DashboardResult adminEmployees() {
        long count = count("SELECT COUNT(*) FROM employee WHERE deleted=0 AND status=1");
        List<DashboardItemVO> items = items("""
                SELECT e.name primaryText, COALESCE(d.dept_name,'未分配科室') secondaryText,
                       CONCAT(COALESCE(e.title,'职工'),' · ',COALESCE(e.emp_no,'—')) metaText,
                       CASE e.emp_type WHEN 1 THEN '医生' ELSE '职工' END statusText
                FROM employee e LEFT JOIN department d ON d.id=e.dept_id
                WHERE e.deleted=0 AND e.status=1 ORDER BY e.id
                """);
        return countResult("admin-employees", "在职职工数量", count, "人",
                count == 0 ? "暂无在职职工" : "点击查看职工与科室分布", "info",
                List.of("状态：在职"), List.of(), items);
    }

    private DashboardResult adminVisitTrend() {
        List<ChartPointVO> trend = reportService.visitTrend(7);
        long sum = trend.stream().mapToLong(ChartPointVO::value).sum();
        List<DashboardItemVO> items = trend.stream()
                .map(point -> new DashboardItemVO(point.label(), point.value() + " 人",
                        "按就诊日期统计", "趋势点")).toList();
        DashboardCardVO card = new DashboardCardVO("admin-visit-trend", "近 7 天就诊趋势",
                String.valueOf(sum), "人次", "近 7 天合计，点击查看每日明细", "info",
                "/dashboard/details/admin-visit-trend", sum == 0, List.of(), trend,
                List.of("周期：近 7 天", "口径：挂号就诊日期"));
        return new DashboardResult(card, items);
    }

    private DashboardResult doctorQueue(LoginUser user, String key, String title,
                                        String tab, String emptyText) {
        Map<String, Long> counts = clinicQueueService.summary(null, null, user);
        String countKey = switch (tab) {
            case "in_progress" -> "inProgress";
            case "no_show" -> "noShow";
            default -> "pending";
        };
        long count = counts.getOrDefault(countKey, 0L);
        List<DashboardItemVO> items = clinicQueueService
                .page(1, 10, tab, null, null, user).getRecords().stream()
                .map(row -> new DashboardItemVO(
                        row.patientName() == null ? "姓名待确认" : row.patientName(),
                        row.regNo(),
                        (row.workDate() == null ? "日期待确认" : row.workDate()) + " "
                                + (row.timeSlot() == null ? "" : row.timeSlot()),
                        "no_show".equals(tab) ? "爽约未到"
                                : "pending".equals(tab) ? "待接诊" : "接诊中"))
                .toList();
        return countResult(key, title, count, "人", count == 0 ? emptyText : "点击直达对应队列页签",
                count == 0 ? "success" : "warning",
                List.of("医生：本人", "no_show".equals(tab) ? "仅统计有效期内爽约未到" : "与医生队列页签同口径"),
                List.of(), items);
    }

    private DashboardResult doctorRegistration(LoginUser user, String key, String title,
                                                int status, String emptyText) {
        long doctorId = doctorId(user);
        String base = """
                FROM registration r JOIN schedule s ON s.id=r.schedule_id
                LEFT JOIN patient p ON p.id=r.patient_id JOIN department d ON d.id=r.dept_id
                WHERE r.deleted=0 AND r.doctor_id=? AND s.work_date=CURDATE() AND r.visit_status=?
                """;
        long count = count("SELECT COUNT(*) " + base, doctorId, status);
        List<DashboardItemVO> items = items("SELECT r.reg_no primaryText,COALESCE(p.name,'姓名待确认') secondaryText," +
                        "CONCAT(d.dept_name,' · ',s.time_slot) metaText," +
                        "CASE r.visit_status WHEN 1 THEN '待接诊' ELSE '接诊中' END statusText " + base +
                        " ORDER BY r.reg_time", doctorId, status);
        return countResult(key, title, count, "人", count == 0 ? emptyText : "点击查看对应患者队列",
                count == 0 ? "success" : "warning", List.of("日期：" + LocalDate.now(), "医生：本人"),
                List.of(), items);
    }

    private DashboardResult doctorReportReminders(LoginUser user) {
        List<ReportReminderVO> reminders = reminderService.list(user);
        List<DashboardItemVO> items = reminders.stream().map(row -> new DashboardItemVO(
                row.examOrderNo(), row.patientName(), "原挂号 " + row.regNo(),
                "报告已出待查看")).toList();
        return countResult("doctor-report-reminders", "报告已出待查看", reminders.size(), "份",
                reminders.isEmpty() ? "完成后出具的新报告会出现在这里" : "点击查看报告与病历",
                reminders.isEmpty() ? "success" : "warning", List.of("状态：已完成且报告未查看"),
                List.of(), items);
    }

    private DashboardResult doctorFollowUpsToday(LoginUser user) {
        long doctorId = doctorId(user);
        String base = """
                FROM registration r JOIN schedule s ON s.id=r.schedule_id
                LEFT JOIN patient p ON p.id=r.patient_id
                WHERE r.deleted=0 AND r.doctor_id=? AND r.source=7
                  AND s.work_date=CURDATE() AND r.visit_status IN (1,2,4)
                """;
        long count = count("SELECT COUNT(*) " + base, doctorId);
        List<DashboardItemVO> items = items("""
                SELECT COALESCE(p.name,'姓名待确认') primaryText, r.reg_no secondaryText,
                       CONCAT(s.time_slot,' · ',COALESCE(r.follow_up_reason,'未填写原因')) metaText,
                       CASE r.visit_status WHEN 1 THEN '待就诊' WHEN 2 THEN '接诊中' ELSE '已完成' END statusText
                """ + base + " ORDER BY s.time_slot", doctorId);
        return countResult("doctor-followups-today", "今日复诊安排", count, "人",
                count == 0 ? "今天没有医生安排的复诊患者" : "点击查看今日复诊名单",
                count == 0 ? "success" : "info", List.of("日期：" + LocalDate.now(), "来源：医生复诊安排"),
                List.of(), items);
    }

    private DashboardResult doctorSchedule(LoginUser user) {
        long doctorId = doctorId(user);
        String base = """
                FROM schedule s LEFT JOIN department d ON d.id=s.dept_id
                WHERE s.deleted=0 AND s.doctor_id=? AND s.work_date BETWEEN CURDATE() AND DATE_ADD(CURDATE(),INTERVAL 6 DAY)
                  AND s.status<>3
                """;
        long count = count("SELECT COUNT(*) " + base, doctorId);
        List<DashboardItemVO> items = items("""
                SELECT CONCAT(DATE_FORMAT(s.work_date,'%m-%d'),' ',s.time_slot) primaryText,
                       COALESCE(d.dept_name,'门诊') secondaryText,
                       CONCAT('余 ',s.remain_num,' / ',s.total_num) metaText,
                       CASE WHEN s.work_date=CURDATE() THEN '今日排班' ELSE '未来排班' END statusText
                """ + base + " ORDER BY s.work_date,s.time_slot", doctorId);
        return countResult("doctor-schedule", "我的排班", count, "个",
                count == 0 ? "未来 7 天暂无排班" : "点击查看未来 7 天排班", "info",
                List.of("周期：未来 7 天", "医生：本人"), List.of(), items);
    }

    private DashboardResult examinerOrder(String key, String title, int status, String emptyText) {
        String where = " WHERE e.deleted=0 AND e.status=? ";
        long count = count("SELECT COUNT(*) FROM exam_order e" + where, status);
        List<DashboardItemVO> items = items("""
                SELECT e.order_no primaryText,COALESCE(p.name,'姓名待确认') secondaryText,
                       CONCAT('¥',FORMAT(e.total_amount,2),' · ',DATE_FORMAT(e.ordered_time,'%m-%d %H:%i')) metaText,
                       CASE e.status WHEN 2 THEN '待检查' ELSE '检查中' END statusText
                FROM exam_order e LEFT JOIN patient p ON p.id=e.patient_id
                """ + where + " ORDER BY e.ordered_time", status);
        return countResult(key, title, count, "张", count == 0 ? emptyText : "点击查看检查工作台",
                count == 0 ? "success" : "warning", List.of("状态：" + title), List.of(), items);
    }

    private DashboardResult examinerWaiting() {
        String where = " WHERE e.deleted=0 AND e.status IN (2,3) ";
        long count = count("SELECT COUNT(*) FROM exam_order e" + where);
        List<DashboardItemVO> items = items("""
                SELECT e.order_no primaryText,COALESCE(p.name,'姓名待确认') secondaryText,
                       CONCAT('¥',FORMAT(e.total_amount,2),' · ',DATE_FORMAT(e.ordered_time,'%m-%d %H:%i')) metaText,
                       CASE e.status WHEN 2 THEN '待检查' ELSE '检查中' END statusText
                FROM exam_order e LEFT JOIN patient p ON p.id=e.patient_id
                """ + where + " ORDER BY e.ordered_time");
        return countResult("examiner-waiting", "待检查", count, "张",
                count == 0 ? "当前没有待检查或检查中的单据" : "点击进入检查工作台",
                count == 0 ? "success" : "warning", List.of("状态：待检查 / 检查中"), List.of(), items);
    }

    private DashboardResult examinerReportedToday() {
        String where = " WHERE e.deleted=0 AND e.status=4 AND DATE(e.reported_time)=CURDATE() ";
        long count = count("SELECT COUNT(*) FROM exam_order e" + where);
        List<DashboardItemVO> items = items("""
                SELECT e.order_no primaryText,COALESCE(p.name,'姓名待确认') secondaryText,
                       CONCAT('出报告 ',DATE_FORMAT(e.reported_time,'%H:%i')) metaText,'已出报告' statusText
                FROM exam_order e LEFT JOIN patient p ON p.id=e.patient_id
                """ + where + " ORDER BY e.reported_time DESC");
        return countResult("examiner-reported-today", "今日已出报告", count, "张",
                count == 0 ? "今天还没有出具报告" : "点击查看今日报告", "info",
                List.of("日期：" + LocalDate.now(), "状态：已出报告"), List.of(), items);
    }

    private DashboardResult examinerOverdue() {
        String where = """
                 WHERE e.deleted=0 AND e.status IN (2,3)
                   AND DATE_ADD(e.ordered_time,INTERVAL (
                       SELECT COALESCE(MAX(i.report_hours),2) FROM exam_order_item oi
                       JOIN exam_item i ON i.id=oi.item_id WHERE oi.order_id=e.id
                   ) HOUR) < NOW()
                """;
        long count = count("SELECT COUNT(*) FROM exam_order e" + where);
        List<DashboardItemVO> items = items("""
                SELECT e.order_no primaryText,COALESCE(p.name,'姓名待确认') secondaryText,
                       CONCAT('开单 ',DATE_FORMAT(e.ordered_time,'%m-%d %H:%i')) metaText,'超时未出报告' statusText
                FROM exam_order e LEFT JOIN patient p ON p.id=e.patient_id
                """ + where + " ORDER BY e.ordered_time");
        return countResult("examiner-overdue", "超时未出报告", count, "张",
                count == 0 ? "当前没有超时检查单" : "请优先处理超时检查", count == 0 ? "success" : "danger",
                List.of("状态：待检查/检查中", "条件：超过项目报告时限"), List.of(), items);
    }

    private DashboardResult pharmacistDispensePending() {
        String where = " WHERE p.deleted=0 AND p.status=2 ";
        long count = count("SELECT COUNT(*) FROM prescription p" + where);
        List<DashboardItemVO> items = items("""
                SELECT p.pres_no primaryText,COALESCE(pt.name,'姓名待确认') secondaryText,
                       CONCAT('¥',FORMAT(p.total_amount,2),' · ',DATE_FORMAT(p.update_time,'%m-%d %H:%i')) metaText,
                       '待发药' statusText
                FROM prescription p LEFT JOIN patient pt ON pt.id=p.patient_id
                """ + where + " ORDER BY p.update_time");
        return countResult("pharmacist-dispense-pending", "待发药", count, "张",
                count == 0 ? "当前没有待发药处方" : "点击进入发药队列", count == 0 ? "success" : "warning",
                List.of("状态：已缴费待发药"), List.of(), items);
    }

    private DashboardResult pharmacistStockAlerts() {
        var page = pharmacyService.stockPage(1, 10_000, null, true, null);
        long expired = page.getRecords().stream().filter(stock -> stock.expiredCount() > 0).count();
        long near = page.getRecords().stream()
                .filter(stock -> stock.expiredCount() == 0 && stock.nearExpiryCount() > 0).count();
        long low = page.getRecords().stream()
                .filter(stock -> stock.expiredCount() == 0 && stock.nearExpiryCount() == 0 && stock.warn()).count();
        List<DashboardBreakdownVO> breakdown = List.of(
                new DashboardBreakdownVO("低库存", low, "未同时命中近效期或过期"),
                new DashboardBreakdownVO("近效期", near, "未同时命中已过期批次"),
                new DashboardBreakdownVO("已过期", expired, "每张药品按最高风险归入一类"));
        List<DashboardItemVO> items = page.getRecords().stream().map(stock -> new DashboardItemVO(
                stock.medName(), stock.spec(), "库存 " + stock.stockTotal() + " · 批次数 " + stock.batchCount(),
                stock.expiredCount() > 0 ? "已过期" : stock.nearExpiryCount() > 0 ? "近效期"
                        : stock.warn() ? "低库存" : "正常")).toList();
        return new DashboardResult(card("pharmacist-stock-alerts", "库存预警", String.valueOf(page.getTotal()),
                "种", page.getTotal() == 0 ? "当前库存充足，无预警药品" : "点击查看低库存与近效期批次",
                page.getTotal() == 0 ? "success" : "danger", page.getTotal() == 0,
                breakdown, List.of(), List.of("预警类型：低库存 / 近效期 / 已过期")), items);
    }

    private DashboardResult pharmacistDispensedToday() {
        String where = " WHERE p.deleted=0 AND p.status=3 AND DATE(p.update_time)=CURDATE() ";
        long count = count("SELECT COUNT(*) FROM prescription p" + where);
        List<DashboardItemVO> items = items("""
                SELECT p.pres_no primaryText,COALESCE(pt.name,'姓名待确认') secondaryText,
                       CONCAT('¥',FORMAT(p.total_amount,2),' · 已发药') metaText,'已完成' statusText
                FROM prescription p LEFT JOIN patient pt ON pt.id=p.patient_id
                """ + where + " ORDER BY p.update_time DESC");
        return countResult("pharmacist-dispensed-today", "今日已发药", count, "张",
                count == 0 ? "今天还没有完成发药" : "点击查看今日发药记录", "info",
                List.of("日期：" + LocalDate.now(), "状态：已发药"), List.of(), items);
    }

    private DashboardResult cashierPendingRegistration() {
        String where = """
                 WHERE c.deleted=0 AND c.reg_id IS NOT NULL AND c.pres_id IS NULL
                   AND c.exam_order_id IS NULL AND c.reg_fee>0 AND c.pay_status=1
                """;
        long count = count("SELECT COUNT(*) FROM charge c" + where);
        List<DashboardItemVO> items = items("""
                SELECT c.charge_no primaryText,COALESCE(pt.name,'姓名待确认') secondaryText,
                       CONCAT('挂号费 ¥',FORMAT(c.amount,2),' · ',DATE_FORMAT(c.create_time,'%m-%d %H:%i')) metaText,
                       '待缴挂号费' statusText
                FROM charge c LEFT JOIN patient pt ON pt.id=c.patient_id
                """ + where + " ORDER BY c.create_time");
        return countResult("cashier-pending-registration", "待收挂号费", count, "笔",
                count == 0 ? "当前没有待缴挂号费" : "点击查看待缴挂号费",
                count == 0 ? "success" : "warning",
                List.of("类型：挂号费", "状态：待缴费"), List.of(), items);
    }

    private DashboardResult cashierPendingExam() {
        String where = " WHERE e.deleted=0 AND e.status=1 ";
        long count = count("SELECT COUNT(*) FROM exam_order e" + where);
        List<DashboardItemVO> items = items("""
                SELECT e.order_no primaryText,COALESCE(p.name,'姓名待确认') secondaryText,
                       CONCAT('¥',FORMAT(e.total_amount,2),' · ',DATE_FORMAT(e.ordered_time,'%m-%d %H:%i')) metaText,
                       '检查待缴费' statusText
                FROM exam_order e LEFT JOIN patient p ON p.id=e.patient_id
                """ + where + " ORDER BY e.ordered_time");
        return countResult("cashier-pending-exam", "待收费检查", count, "张",
                count == 0 ? "当前没有待缴费检查单" : "点击查看待缴费检查单", count == 0 ? "success" : "warning",
                List.of("类型：检查费", "状态：待缴费"), List.of(), items);
    }

    private DashboardResult cashierPendingPrescription() {
        String where = " WHERE p.deleted=0 AND p.status=1 ";
        long count = count("SELECT COUNT(*) FROM prescription p" + where);
        List<DashboardItemVO> items = items("""
                SELECT p.pres_no primaryText,COALESCE(pt.name,'姓名待确认') secondaryText,
                       CONCAT('¥',FORMAT(p.total_amount,2),' · ',DATE_FORMAT(p.create_time,'%m-%d %H:%i')) metaText,
                       '药品待缴费' statusText
                FROM prescription p LEFT JOIN patient pt ON pt.id=p.patient_id
                """ + where + " ORDER BY p.create_time");
        return countResult("cashier-pending-prescription", "待收费药品", count, "张",
                count == 0 ? "当前没有待缴费处方" : "点击查看待缴费处方", count == 0 ? "success" : "warning",
                List.of("类型：处方药费", "状态：待缴费"), List.of(), items);
    }

    private DashboardResult cashierCollectedToday() {
        BigDecimal amount = decimal(jdbc.queryForObject("""
                SELECT COALESCE(SUM(amount),0) FROM charge
                WHERE deleted=0 AND pay_status=2 AND DATE(pay_time)=CURDATE()
                """, BigDecimal.class));
        long count = count("SELECT COUNT(*) FROM charge WHERE deleted=0 AND pay_status=2 AND DATE(pay_time)=CURDATE()");
        List<DashboardItemVO> items = items("""
                SELECT c.charge_no primaryText,COALESCE(p.name,'姓名待确认') secondaryText,
                       CONCAT('¥',FORMAT(c.amount,2),' · ',DATE_FORMAT(c.pay_time,'%H:%i')) metaText,'已收费' statusText
                FROM charge c LEFT JOIN patient p ON p.id=c.patient_id
                WHERE c.deleted=0 AND c.pay_status=2 AND DATE(c.pay_time)=CURDATE()
                ORDER BY c.pay_time DESC
                """);
        DashboardCardVO card = new DashboardCardVO("cashier-collected-today", "今日已收费",
                "¥" + amount.setScale(2), "元", count == 0 ? "今天还没有收费记录" : count + " 笔已收费",
                count == 0 ? "success" : "info", pathFor("cashier-collected-today"),
                count == 0, List.of(), List.of(), List.of("日期：" + LocalDate.now(), "状态：已支付"));
        return new DashboardResult(card, items);
    }

    private DashboardResult cashierRefundsPending() {
        String where = " WHERE rr.deleted=0 AND rr.status=1 ";
        long count = count("SELECT COUNT(*) FROM refund_request rr" + where);
        List<DashboardItemVO> items = items("""
                SELECT rr.request_no primaryText,COALESCE(pt.name,'姓名待确认') secondaryText,
                       CONCAT(COALESCE(ch.charge_no,'—'),' · ',DATE_FORMAT(rr.apply_time,'%m-%d %H:%i')) metaText,
                       '待审核退费' statusText
                FROM refund_request rr LEFT JOIN patient pt ON pt.id=rr.patient_id
                LEFT JOIN charge ch ON ch.id=rr.charge_id
                """ + where + " ORDER BY rr.apply_time");
        return countResult("cashier-refunds-pending", "待退费", count, "笔",
                count == 0 ? "当前没有待审核退费" : "点击查看退费申请", count == 0 ? "success" : "warning",
                List.of("状态：待审核退费"), List.of(), items);
    }

    private DashboardResult registrarCheckinPending() {
        registrationLifecycle.touch();
        var pending = registrationService.page(1, 100, null, null, null, true, null);
        long count = pending.getTotal();
        List<DashboardItemVO> items = pending.getRecords().stream()
                .map(row -> new DashboardItemVO(
                        row.regNo(),
                        row.patientName() == null ? "姓名待确认" : row.patientName(),
                        (row.workDate() == null ? "日期待确认" : row.workDate())
                                + " · " + (row.timeSlot() == null ? "时段待确认" : row.timeSlot()),
                        "待签到"))
                .toList();
        return countResult("registrar-checkin-pending", "今日待签到", count, "人",
                count == 0 ? "当前没有等待签到的有效挂号" : "点击查看有效期内待签到名单", count == 0 ? "success" : "warning",
                List.of("号源日：" + LocalDate.now() + "及以前", "状态：待签到且在有效期内"), List.of(), items);
    }

    private DashboardResult registrarTightDepartments() {
        List<DashboardItemVO> items = new ArrayList<>();
        jdbc.query("""
                SELECT d.dept_name,e.name doctor_name,s.work_date,s.time_slot,s.remain_num,s.total_num
                FROM schedule s JOIN department d ON d.id=s.dept_id AND d.deleted=0
                JOIN employee e ON e.id=s.doctor_id AND e.deleted=0
                WHERE s.deleted=0 AND s.work_date BETWEEN CURDATE() AND DATE_ADD(CURDATE(),INTERVAL 2 DAY)
                  AND s.status<>3
                  AND s.remain_num<=GREATEST(1,FLOOR(s.total_num*0.2))
                ORDER BY s.work_date,s.time_slot,d.id,e.id
                """, rs -> {
            items.add(new DashboardItemVO(rs.getString("dept_name") + " · " + rs.getString("doctor_name"),
                    rs.getObject("work_date", LocalDate.class) + " " + rs.getString("time_slot"),
                    "余号 " + rs.getInt("remain_num") + " / " + rs.getInt("total_num"),
                    "号源紧张"));
        });
        return countResult("registrar-tight-departments", "号源紧张时段", items.size(), "个",
                items.isEmpty() ? "未来 3 天没有号源紧张的时段" : "点击查看并处理紧张号源",
                items.isEmpty() ? "success" : "warning", List.of("周期：今天起 3 天", "条件：时段余量不超过 20%"),
                List.of(), items);
    }

    private DashboardResult registrarCancellationsPending() {
        String where = """
                 WHERE r.deleted=0 AND DATE(r.cancel_time)=CURDATE() AND r.visit_status=5
                   AND EXISTS (SELECT 1 FROM charge c WHERE c.reg_id=r.id AND c.pres_id IS NULL
                               AND c.exam_order_id IS NULL AND c.pay_status=2 AND c.deleted=0)
                """;
        long count = count("SELECT COUNT(*) FROM registration r" + where);
        List<DashboardItemVO> items = items("""
                SELECT r.reg_no primaryText,COALESCE(p.name,'姓名待确认') secondaryText,
                       CONCAT(COALESCE(r.cancel_reason,'患者退号'),' · ',DATE_FORMAT(r.cancel_time,'%H:%i')) metaText,
                       '待处理退号' statusText
                FROM registration r LEFT JOIN patient p ON p.id=r.patient_id
                """ + where + " ORDER BY r.cancel_time");
        return countResult("registrar-cancellations-pending", "退号待处理", count, "笔",
                count == 0 ? "当前没有待处理退号" : "点击查看待处理退号", count == 0 ? "success" : "warning",
                List.of("日期：" + LocalDate.now(), "条件：已退号且挂号费待退"), List.of(), items);
    }

    private DashboardResult countResult(String key, String title, long count, String unit,
                                        String subtitle, String tone, List<String> filters,
                                        List<DashboardBreakdownVO> breakdown,
                                        List<DashboardItemVO> items) {
        DashboardCardVO card = card(key, title, String.valueOf(count), unit, subtitle, tone,
                count == 0, breakdown, List.of(), filters);
        return new DashboardResult(card, items);
    }

    private DashboardCardVO card(String key, String title, String value, String unit,
                                 String subtitle, String tone, boolean empty,
                                 List<DashboardBreakdownVO> breakdown, List<ChartPointVO> trend,
                                 List<String> filters) {
        return new DashboardCardVO(key, title, value, unit, subtitle, tone,
                pathFor(key), empty, breakdown, trend, filters);
    }

    private String pathFor(String key) {
        return switch (key) {
            case "admin-registrations-today" -> "/registration";
            case "admin-revenue-today", "admin-visit-trend" -> "/report";
            case "admin-departments" -> "/basic/department";
            case "admin-employees" -> "/basic/employee";
            case "doctor-waiting" -> "/clinic/queue?tab=pending";
            case "doctor-in-progress" -> "/clinic/queue?tab=in_progress";
            case "doctor-no-show" -> "/clinic/queue?tab=no_show";
            case "doctor-report-reminders" -> "/clinic/queue?tab=completed";
            case "doctor-followups-today" -> "/clinic/queue?view=schedule&source=followup&date=" + LocalDate.now();
            case "doctor-schedule" -> "/schedule";
            case "examiner-waiting" -> "/exam/workbench?tab=waiting";
            case "examiner-reported-today" -> "/exam/workbench?tab=reports";
            case "examiner-overdue" -> "/exam/workbench?tab=waiting&overdue=1";
            case "pharmacist-dispense-pending" -> "/pharmacy/dispense?status=2";
            case "pharmacist-stock-alerts" -> "/pharmacy/stock?warnOnly=1";
            case "pharmacist-dispensed-today" -> "/pharmacy/dispense?status=3&date=" + LocalDate.now();
            case "cashier-pending-registration" -> "/charge?tab=pending&kind=registration";
            case "cashier-pending-exam" -> "/charge?tab=pending&kind=exam";
            case "cashier-pending-prescription" -> "/charge?tab=pending&kind=prescription";
            case "cashier-collected-today" -> "/charge?tab=records&date=" + LocalDate.now() + "&payStatus=2";
            case "cashier-refunds-pending" -> "/charge?tab=refunds";
            case "registrar-checkin-pending" -> "/registration?checkinPending=1&visitStatus=1";
            case "registrar-tight-departments" -> "/schedule?tight=1";
            case "registrar-cancellations-pending" ->
                    "/registration?cancelPending=1&visitStatus=5&date=" + LocalDate.now();
            default -> "/dashboard/details/" + key;
        };
    }

    private long doctorId(LoginUser user) {
        List<Long> ids = jdbc.query("SELECT id FROM employee WHERE user_id=? AND emp_type=1 AND deleted=0 LIMIT 1",
                (rs, rowNum) -> rs.getLong(1), user.getId());
        if (ids.isEmpty()) {
            throw new BizException(ErrorCode.FORBIDDEN, "当前账号未关联医生档案");
        }
        return ids.get(0);
    }

    private long count(String sql, Object... args) {
        Long value = jdbc.queryForObject(sql, Long.class, args);
        return value == null ? 0 : value;
    }

    private BigDecimal decimal(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private long number(Object value) {
        return value instanceof Number number ? number.longValue() : 0L;
    }

    private List<DashboardItemVO> items(String sql, Object... args) {
        return jdbc.query(sql, (rs, rowNum) -> new DashboardItemVO(
                rs.getString("primaryText"), rs.getString("secondaryText"),
                rs.getString("metaText"), rs.getString("statusText")), args);
    }

    private record DashboardResult(DashboardCardVO card, List<DashboardItemVO> items) {
    }
}
