package com.clinic.ai;

import com.clinic.module.exam.dto.ExamOrderVO;
import com.clinic.module.exam.entity.ExamOrder;
import com.clinic.module.exam.entity.ExamOrderItem;
import com.clinic.module.exam.service.ExamService;
import com.clinic.module.patient.dto.PatientPrescriptionVO;
import com.clinic.module.patient.dto.PatientRegistrationVO;
import com.clinic.module.patient.dto.PortalPrescriptionItemVO;
import com.clinic.module.patient.service.PatientPortalService;
import com.clinic.module.patient.support.PatientContext;
import com.clinic.module.registration.dto.DeptOptionVO;
import com.clinic.module.schedule.dto.DoctorScheduleVO;
import com.clinic.module.schedule.dto.SlotVO;
import com.clinic.security.LoginUser;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class AiToolService {
    private final ObjectMapper objectMapper;
    private final PatientPortalService portalService;
    private final ExamService examService;

    public AiToolService(ObjectMapper objectMapper, PatientPortalService portalService,
                         ExamService examService) {
        this.objectMapper = objectMapper;
        this.portalService = portalService;
        this.examService = examService;
    }

    public String execute(String name, JsonNode arguments, LoginUser user, Long patientId) {
        PatientContext.set(patientId);
        try {
            Object result = switch (name) {
                case "get_my_exam_reports" -> examReports(patientId);
                case "get_my_prescriptions" -> prescriptions(user);
                case "get_my_registrations" -> registrations(user);
                case "get_my_pending_charges" -> pendingCharges(user, patientId);
                case "search_schedules" -> schedules(arguments);
                case "get_departments" -> departments();
                default -> throw new IllegalArgumentException("该工具不可用");
            };
            return objectMapper.writeValueAsString(result);
        } catch (Exception exception) {
            throw new IllegalStateException("查询失败，请稍后重试");
        } finally {
            PatientContext.clear();
        }
    }

    private List<Map<String, Object>> examReports(Long patientId) {
        List<Map<String, Object>> reports = new ArrayList<>();
        for (ExamOrderVO vo : examService.byPatient(patientId)) {
            ExamOrder order = vo.order();
            if (order.getStatus() == null || order.getStatus() != 4) {
                continue;
            }
            Map<String, Object> report = new LinkedHashMap<>();
            report.put("orderNo", order.getOrderNo());
            report.put("reportTime", order.getReportedTime());
            report.put("source", order.getSource());
            List<Map<String, Object>> items = new ArrayList<>();
            for (ExamOrderItem item : vo.items()) {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("itemName", item.getItemName());
                row.put("resultValue", item.getResultValue());
                row.put("resultUnit", item.getResultUnit());
                row.put("referenceRange", item.getReferenceRange());
                row.put("abnormalFlag", item.getAbnormalFlag());
                row.put("abnormality", switch (item.getAbnormalFlag() == null ? 0 : item.getAbnormalFlag()) {
                    case 1 -> "偏高";
                    case 2 -> "偏低";
                    case 3 -> "异常";
                    default -> "正常";
                });
                row.put("conclusion", item.getConclusion());
                items.add(row);
            }
            report.put("items", items);
            reports.add(report);
        }
        return reports;
    }

    private List<Map<String, Object>> prescriptions(LoginUser user) {
        List<PatientPrescriptionVO> rows = portalService.prescriptions(1, 100, null, user).getRecords();
        List<Map<String, Object>> result = new ArrayList<>();
        for (PatientPrescriptionVO row : rows) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("presNo", row.presNo());
            item.put("diagnosis", row.diagnosis());
            item.put("advice", row.advice());
            item.put("status", switch (row.status() == null ? 0 : row.status()) {
                case 1 -> "待缴费";
                case 2 -> "已缴费待取药";
                case 3 -> "已发药";
                case 4 -> "已退费";
                default -> "未知";
            });
            item.put("createTime", row.createTime());
            List<Map<String, Object>> medicines = new ArrayList<>();
            for (PortalPrescriptionItemVO medicine : row.items()) {
                Map<String, Object> detail = new LinkedHashMap<>();
                detail.put("medicineName", medicine.medicineName());
                detail.put("spec", medicine.spec());
                detail.put("quantity", medicine.quantity());
                detail.put("dosage", medicine.dosage());
                detail.put("frequency", medicine.frequency());
                detail.put("days", medicine.days());
                medicines.add(detail);
            }
            item.put("medicines", medicines);
            result.add(item);
        }
        return result;
    }

    private List<Map<String, Object>> registrations(LoginUser user) {
        List<PatientRegistrationVO> rows = portalService.registrations(1, 100, null, user).getRecords();
        List<Map<String, Object>> result = new ArrayList<>();
        for (PatientRegistrationVO row : rows) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("regNo", row.regNo());
            item.put("deptName", row.deptName());
            item.put("doctorName", row.doctorName());
            item.put("workDate", row.workDate());
            item.put("timeSlot", row.timeSlot());
            item.put("status", switch (row.visitStatus() == null ? 0 : row.visitStatus()) {
                case 1 -> "待接诊";
                case 2 -> "接诊中";
                case 3 -> "已开方";
                case 4 -> "已完成";
                case 5 -> "已退号";
                case 6 -> "已退费";
                case 8 -> "待检查";
                default -> "未知";
            });
            result.add(item);
        }
        return result;
    }

    private Map<String, Object> pendingCharges(LoginUser user, Long patientId) {
        List<Map<String, Object>> items = new ArrayList<>();
        for (var charge : portalService.pendingRegistrationCharges(user)) {
            items.add(charge("挂号费", charge.chargeNo(), charge.totalAmount(), "挂号单 " + charge.regNo()));
        }
        for (PatientPrescriptionVO prescription : portalService.pendingCharges(user)) {
            items.add(charge("处方费", prescription.presNo(), prescription.totalAmount(),
                    prescription.diagnosis()));
        }
        for (ExamOrderVO exam : examService.byPatient(patientId)) {
            if (exam.order().getStatus() != null && exam.order().getStatus() == 1) {
                items.add(charge("检查费", exam.order().getOrderNo(), exam.order().getTotalAmount(),
                        exam.items().stream().map(ExamOrderItem::getItemName).reduce((a, b) -> a + "、" + b).orElse("检查")));
            }
        }
        BigDecimal total = items.stream()
                .map(item -> (BigDecimal) item.get("amount"))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("items", items);
        result.put("totalAmount", total);
        return result;
    }

    private Map<String, Object> charge(String category, String no, BigDecimal amount, String summary) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("category", category);
        item.put("chargeNo", no);
        item.put("amount", amount == null ? BigDecimal.ZERO : amount);
        item.put("summary", summary);
        return item;
    }

    private Map<String, Object> schedules(JsonNode arguments) {
        String departmentName = text(arguments, "departmentName");
        String dateText = text(arguments, "date");
        LocalDate date;
        try {
            date = StringUtils.hasText(dateText) ? LocalDate.parse(dateText) : LocalDate.now();
        } catch (DateTimeParseException ex) {
            throw new IllegalArgumentException("日期格式应为 yyyy-MM-dd");
        }
        if (date.isBefore(LocalDate.now())) {
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("date", date);
            result.put("message", "不能查询过去日期的号源");
            result.put("schedules", List.of());
            return result;
        }
        List<Map<String, Object>> schedules = new ArrayList<>();
        for (DeptOptionVO department : departments()) {
            String name = String.valueOf(department.name());
            if (StringUtils.hasText(departmentName) && !name.contains(departmentName.trim())) {
                continue;
            }
            for (DoctorScheduleVO doctor : portalService.schedules(department.id(), date)) {
                List<SlotVO> available = doctor.slots().stream()
                        .filter(slot -> slot.status() == 1 && slot.remainNum() > 0)
                        .filter(slot -> date.isAfter(LocalDate.now()) || !slotEnded(slot.timeSlot()))
                        .toList();
                if (available.isEmpty()) {
                    continue;
                }
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("departmentName", doctor.deptName());
                row.put("doctorName", doctor.doctorName());
                row.put("title", doctor.title());
                row.put("specialty", doctor.specialty());
                row.put("date", date);
                row.put("slots", available.stream().map(slot -> {
                    Map<String, Object> value = new LinkedHashMap<>();
                    value.put("timeSlot", slot.timeSlot());
                    value.put("remaining", slot.remainNum());
                    value.put("regFee", slot.regFee());
                    return value;
                }).toList());
                schedules.add(row);
            }
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("date", date);
        result.put("departmentName", departmentName);
        result.put("schedules", schedules);
        if (schedules.isEmpty()) {
            result.put("message", "该日期暂无可挂号源");
        }
        return result;
    }

    private List<DeptOptionVO> departments() {
        return portalService.departments();
    }

    private boolean slotEnded(String timeSlot) {
        if (!StringUtils.hasText(timeSlot)) {
            return false;
        }
        int separator = timeSlot.indexOf('-');
        if (separator < 0) {
            return false;
        }
        try {
            LocalTime end = LocalTime.parse(timeSlot.substring(separator + 1).trim());
            return !end.isAfter(LocalTime.now());
        } catch (RuntimeException ex) {
            return false;
        }
    }

    private String text(JsonNode arguments, String field) {
        if (arguments == null || !arguments.hasNonNull(field)) {
            return "";
        }
        return arguments.get(field).asText("").trim();
    }
}
