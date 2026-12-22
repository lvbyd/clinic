package com.clinic.module.exam.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.clinic.common.BizException;
import com.clinic.common.ErrorCode;
import com.clinic.module.audit.service.AuditLogService;
import com.clinic.module.charge.entity.Charge;
import com.clinic.module.charge.mapper.ChargeMapper;
import com.clinic.module.clinic.support.VisitDoctorGuard;
import com.clinic.module.clinic.support.VisitStatuses;
import com.clinic.module.exam.dto.CreateExamOrderDTO;
import com.clinic.module.exam.dto.ExamOrderVO;
import com.clinic.module.exam.dto.RecordExamItemDTO;
import com.clinic.module.exam.entity.ExamItem;
import com.clinic.module.exam.entity.ExamOrder;
import com.clinic.module.exam.entity.ExamOrderItem;
import com.clinic.module.exam.mapper.ExamItemMapper;
import com.clinic.module.exam.mapper.ExamOrderItemMapper;
import com.clinic.module.exam.mapper.ExamOrderMapper;
import com.clinic.module.payment.service.PaymentService;
import com.clinic.module.record.entity.MedicalRecord;
import com.clinic.module.record.mapper.MedicalRecordMapper;
import com.clinic.module.record.service.MedicalRecordArchiveService;
import com.clinic.module.patient.service.PatientExperienceService;
import com.clinic.module.registration.entity.Registration;
import com.clinic.module.registration.mapper.RegistrationMapper;
import com.clinic.security.LoginUser;
import com.clinic.module.basic.entity.Patient;
import com.clinic.module.basic.mapper.PatientMapper;
import com.clinic.module.basic.entity.Employee;
import com.clinic.module.basic.mapper.EmployeeMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.Period;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class ExamService {
    private final ExamItemMapper itemMapper;
    private final ExamOrderMapper orderMapper;
    private final ExamOrderItemMapper orderItemMapper;
    private final MedicalRecordMapper recordMapper;
    private final RegistrationMapper registrationMapper;
    private final ChargeMapper chargeMapper;
    private final PaymentService paymentService;
    private final AuditLogService auditLogService;
    private final PatientMapper patientMapper;
    private final EmployeeMapper employeeMapper;
    private final PatientExperienceService experienceService;
    private final VisitDoctorGuard doctorGuard;
    private final MedicalRecordArchiveService archiveService;

    public ExamService(ExamItemMapper itemMapper, ExamOrderMapper orderMapper,
                       ExamOrderItemMapper orderItemMapper, MedicalRecordMapper recordMapper,
                       RegistrationMapper registrationMapper, ChargeMapper chargeMapper,
                       PaymentService paymentService, AuditLogService auditLogService,
                       PatientMapper patientMapper, EmployeeMapper employeeMapper,
                       PatientExperienceService experienceService, VisitDoctorGuard doctorGuard,
                       MedicalRecordArchiveService archiveService) {
        this.itemMapper = itemMapper; this.orderMapper = orderMapper; this.orderItemMapper = orderItemMapper;
        this.recordMapper = recordMapper; this.registrationMapper = registrationMapper;
        this.chargeMapper = chargeMapper; this.paymentService = paymentService; this.auditLogService = auditLogService;
        this.patientMapper = patientMapper;
        this.employeeMapper = employeeMapper;
        this.experienceService = experienceService;
        this.doctorGuard = doctorGuard;
        this.archiveService = archiveService;
    }

    @Transactional
    public ExamOrderVO create(CreateExamOrderDTO dto, LoginUser user) {
        Registration reg = registrationMapper.selectByIdForUpdate(dto.regId());
        if (reg == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "挂号不存在");
        }
        doctorGuard.requireAssignedDoctor(reg, user);
        if (!VisitStatuses.isInProgress(reg.getVisitStatus())) {
            throw new BizException(ErrorCode.BIZ_ERROR, "只有正在接诊的挂号可以开检查单");
        }
        if (reg.getRegFee() != null && reg.getRegFee().signum() > 0
                && chargeMapper.selectCount(Wrappers.<Charge>lambdaQuery()
                .eq(Charge::getRegId, reg.getId())
                .isNull(Charge::getPresId).isNull(Charge::getExamOrderId)
                .gt(Charge::getRegFee, BigDecimal.ZERO).eq(Charge::getPayStatus, 2)) == 0) {
            throw new BizException(ErrorCode.BIZ_ERROR,
                    "挂号费当前未缴或已退费，不能开具检查单；请患者重新挂号并缴费");
        }
        List<ExamItem> items = itemMapper.selectBatchIds(dto.itemIds());
        if (items.size() != dto.itemIds().stream().distinct().count()) throw new BizException(ErrorCode.BIZ_ERROR, "检查项目不存在");
        BigDecimal total = items.stream().map(ExamItem::getPrice).reduce(BigDecimal.ZERO, BigDecimal::add).setScale(2, RoundingMode.HALF_UP);
        ExamOrder order = new ExamOrder();
        order.setOrderNo("E" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"))
                + ThreadLocalRandom.current().nextInt(100, 999));
        order.setRegId(dto.regId()); order.setRecordId(dto.recordId()); order.setPatientId(reg.getPatientId());
        order.setDoctorId(reg.getDoctorId()); order.setTotalAmount(total); order.setStatus(1); order.setOrderedTime(LocalDateTime.now());
        order.setCreateBy(user.getUsername()); orderMapper.insert(order);
        List<ExamOrderItem> rows = new ArrayList<>();
        for (ExamItem item : items) {
            ExamOrderItem row = new ExamOrderItem(); row.setOrderId(order.getId()); row.setItemId(item.getId());
            row.setItemName(item.getItemName()); row.setPrice(item.getPrice()); row.setUnit(item.getUnit());
            row.setResultUnit(item.getResultUnit());
            row.setReferenceRange(item.getReferenceRange()); row.setStatus(1); row.setAbnormalFlag(0);
            orderItemMapper.insert(row); rows.add(row);
        }
        auditLogService.record("EXAM", "ORDER", "EXAM_ORDER", order.getId(), order.getOrderNo(), user.getId(),
                "医生开具检查单；挂号ID：" + reg.getId(),
                "挂号：" + reg.getRegNo() + "；状态：无",
                "检查单：" + order.getOrderNo() + "；状态：待缴费；金额：" + total);
        try {
            Patient p = patientMapper.selectById(reg.getPatientId());
            if (p != null) experienceService.publish(p.getUserId(), p.getId(), "EXAM_PAY",
                    "检查单待缴费", items.stream().map(ExamItem::getItemName).collect(Collectors.joining("、"))
                            + "，合计 ¥" + total, "/patient/prescriptions", order.getId());
        } catch (RuntimeException ignored) {
            // 消息写入失败不回滚开单主流程
        }
        return toVO(order, rows);
    }

    @Transactional
    public void pay(Long orderId, Integer payType, String idempotencyKey, LoginUser user) {
        payInternal(orderId, payType, idempotencyKey, user, 1);
    }

    @Transactional
    public void paySelf(Long orderId, Integer payType, LoginUser user) {
        Long selectedId = com.clinic.module.patient.support.PatientContext.get();
        Patient patient = selectedId == null
                ? patientMapper.selectOne(Wrappers.<Patient>lambdaQuery()
                    .eq(Patient::getUserId, user.getId()).last("LIMIT 1"))
                : patientMapper.selectById(selectedId);
        ExamOrder order = orderMapper.selectById(orderId);
        if (patient == null || order == null || !patient.getId().equals(order.getPatientId())) {
            throw new BizException(ErrorCode.FORBIDDEN, "检查单不属于当前患者");
        }
        payInternal(orderId, payType, "patient-exam-pay:" + order.getOrderNo(), user, 2);
    }

    private void payInternal(Long orderId, Integer payType, String idempotencyKey,
                             LoginUser user, int channel) {
        ExamOrder order = orderMapper.selectById(orderId);
        if (order == null) throw new BizException(ErrorCode.NOT_FOUND, "检查单不存在");
        if (order.getStatus() == 2 || order.getStatus() == 3 || order.getStatus() == 4) return;
        if (order.getStatus() != 1) throw new BizException(ErrorCode.BIZ_ERROR, "检查单当前不可缴费");
        Charge charge = new Charge(); charge.setChargeNo("CE" + order.getOrderNo()); charge.setPatientId(order.getPatientId());
        charge.setRegId(order.getRegId()); charge.setExamOrderId(orderId); charge.setExamAmount(order.getTotalAmount());
        charge.setRegFee(BigDecimal.ZERO); charge.setPresAmount(BigDecimal.ZERO); charge.setAmount(order.getTotalAmount());
        charge.setPayType(payType == null ? 1 : payType); charge.setChannel(channel); charge.setPayStatus(2);
        charge.setCashierId(user.getId()); charge.setPayTime(LocalDateTime.now()); chargeMapper.insert(charge);
        paymentService.record(charge.getId(), order.getPatientId(), order.getTotalAmount(), charge.getPayType(),
                user.getId(), idempotencyKey == null ? "exam:" + orderId : idempotencyKey);
        int changed = orderMapper.update(null, Wrappers.<ExamOrder>lambdaUpdate().eq(ExamOrder::getId, orderId)
                .eq(ExamOrder::getStatus, 1).set(ExamOrder::getStatus, 2).set(ExamOrder::getPaidTime, LocalDateTime.now()));
        if (changed == 0) throw new BizException(ErrorCode.BIZ_ERROR, "检查单状态已变化");
    }

    @Transactional
    public void record(Long orderId, RecordExamItemDTO dto, LoginUser user) {
        recordBatch(orderId, List.of(dto), user);
    }

    @Transactional
    public void recordBatch(Long orderId, List<RecordExamItemDTO> dtos, LoginUser user) {
        ExamOrder order = orderMapper.selectById(orderId);
        if (order == null || (order.getStatus() != 2 && order.getStatus() != 3)) {
            throw new BizException(ErrorCode.BIZ_ERROR, "仅待检查或检查中的单据可录入结果");
        }
        if (dtos == null || dtos.isEmpty()) throw new BizException(ErrorCode.PARAM_ERROR, "请录入全部检查项目");
        List<ExamOrderItem> orderItems = orderItemMapper.selectList(Wrappers.<ExamOrderItem>lambdaQuery()
                .eq(ExamOrderItem::getOrderId, orderId));
        if (orderItems.size() != dtos.size()
                || dtos.stream().map(RecordExamItemDTO::itemId).distinct().count() != dtos.size()) {
            throw new BizException(ErrorCode.PARAM_ERROR, "批量报告必须一次包含本检查单的全部项目");
        }
        Map<Long, ExamOrderItem> byItem = orderItems.stream()
                .collect(Collectors.toMap(ExamOrderItem::getItemId, Function.identity()));
        Map<Long, ExamItem> catalog = itemMapper.selectBatchIds(byItem.keySet()).stream()
                .collect(Collectors.toMap(ExamItem::getId, Function.identity()));
        for (RecordExamItemDTO dto : dtos) {
            ExamOrderItem row = byItem.get(dto.itemId());
            if (row == null) throw new BizException(ErrorCode.NOT_FOUND, "检查明细不存在：" + dto.itemId());
            ExamItem definition = catalog.get(dto.itemId());
            String dictionaryUnit = definition == null ? null : definition.getResultUnit();
            String fixedUnit = StringUtils.hasText(dictionaryUnit)
                    ? dictionaryUnit.trim() : row.getResultUnit();
            row.setResultValue(dto.resultValue());
            row.setResultUnit(StringUtils.hasText(fixedUnit)
                    ? fixedUnit : (StringUtils.hasText(dto.resultUnit()) ? dto.resultUnit().trim() : null));
            row.setConclusion(dto.conclusion());
            row.setAbnormalFlag(dto.abnormalFlag() == null ? inferAbnormal(row.getReferenceRange(), dto.resultValue()) : dto.abnormalFlag());
            row.setExaminerId(user.getId()); row.setExaminedTime(LocalDateTime.now());
            row.setReportedTime(LocalDateTime.now()); row.setStatus(3); orderItemMapper.updateById(row);
        }
        long remaining = orderItemMapper.selectCount(Wrappers.<ExamOrderItem>lambdaQuery().eq(ExamOrderItem::getOrderId, orderId).ne(ExamOrderItem::getStatus, 3));
        if (remaining == 0) {
            orderMapper.update(null, Wrappers.<ExamOrder>lambdaUpdate().eq(ExamOrder::getId, orderId)
                    .in(ExamOrder::getStatus, 2, 3)
                    .set(ExamOrder::getStatus, 4).set(ExamOrder::getReportedTime, LocalDateTime.now()));
        }
        auditLogService.record("EXAM", "REPORT", "EXAM_ORDER", orderId, order.getOrderNo(), user.getId(),
                "检查项目批量出具报告", "状态：待检查", "报告项目数：" + dtos.size());
        try {
            Patient p = patientMapper.selectById(order.getPatientId());
            boolean abnormal = dtos.stream().anyMatch(d -> d.abnormalFlag() != null && d.abnormalFlag() != 0);
            if (p != null) experienceService.publish(p.getUserId(), p.getId(), "EXAM_REPORT",
                    abnormal ? "检查报告已出：建议挂号复诊" : "检查报告已出",
                    "检查单 " + order.getOrderNo() + " 已出报告" + (abnormal ? "，存在异常指标，建议咨询医生。" : "。"),
                    "/patient/exams", orderId);
        } catch (RuntimeException ignored) {
            // 消息写入失败不回滚报告主流程
        }
    }

    public List<ExamOrderVO> queue(Integer status) {
        return queue(status, false);
    }

    public List<ExamOrderVO> queue(Integer status, Boolean overdue) {
        var wrapper = Wrappers.<ExamOrder>lambdaQuery().orderByAsc(ExamOrder::getOrderedTime);
        if (Boolean.TRUE.equals(overdue)) {
            wrapper.in(ExamOrder::getStatus, 2, 3).apply("""
                    DATE_ADD(ordered_time, INTERVAL (
                        SELECT COALESCE(MAX(i.report_hours),2)
                        FROM exam_order_item oi JOIN exam_item i ON i.id=oi.item_id
                        WHERE oi.order_id=exam_order.id AND oi.deleted=0
                    ) HOUR) < NOW()
                    """);
        } else {
            wrapper.eq(status != null, ExamOrder::getStatus, status);
        }
        return list(wrapper);
    }
    public List<ExamOrderVO> byRegistration(Long regId, LoginUser user) {
        Registration registration = registrationMapper.selectById(regId);
        if (registration == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "挂号不存在");
        }
        List<ExamOrderVO> rows = list(Wrappers.<ExamOrder>lambdaQuery()
                .eq(ExamOrder::getRegId, regId).orderByDesc(ExamOrder::getId));
        if (user != null && "examiner".equals(user.getRoleCode())) {
            Employee examiner = employeeMapper.selectOne(Wrappers.<Employee>lambdaQuery()
                    .eq(Employee::getUserId, user.getId())
                    .last("LIMIT 1"));
            if (examiner == null || examiner.getDeptId() == null) {
                throw new BizException(ErrorCode.FORBIDDEN, "当前检验师账号未关联检查科室");
            }
            if (rows.isEmpty()) return List.of();
            List<Long> ownItemIds = itemMapper.selectList(Wrappers.<ExamItem>lambdaQuery()
                            .eq(ExamItem::getDeptId, examiner.getDeptId()))
                    .stream().map(ExamItem::getId).toList();
            List<ExamOrderVO> visible = rows.stream().map(order -> {
                List<ExamOrderItem> ownItems = order.items().stream()
                        .filter(item -> ownItemIds.contains(item.getItemId())).toList();
                return ownItems.isEmpty() ? null : new ExamOrderVO(order.order(), ownItems,
                        order.patientName(), order.patientGender(), order.patientAge(),
                        order.doctorName(), order.fastingRequired());
            }).filter(java.util.Objects::nonNull).toList();
            if (visible.isEmpty()) {
                throw new BizException(ErrorCode.FORBIDDEN,
                        "无权查看该挂号的检查单：检验师仅可查看本科室检查项目");
            }
            return visible;
        }
        archiveService.requirePatientAccess(user, registration.getPatientId());
        return rows;
    }
    public List<ExamOrderVO> byPatient(Long patientId) { return list(Wrappers.<ExamOrder>lambdaQuery().eq(ExamOrder::getPatientId, patientId).orderByDesc(ExamOrder::getId)); }
    public List<ExamOrderVO> myOrders(LoginUser user) {
        Long selectedId = com.clinic.module.patient.support.PatientContext.get();
        Patient patient = selectedId == null
                ? patientMapper.selectOne(Wrappers.<Patient>lambdaQuery()
                    .eq(Patient::getUserId, user.getId()).last("LIMIT 1"))
                : patientMapper.selectById(selectedId);
        if (patient == null) throw new BizException(ErrorCode.FORBIDDEN, "患者档案未绑定");
        return byPatient(patient.getId());
    }
    public List<ExamOrderVO> pendingForCharge(String keyword) {
        var wrapper = Wrappers.<ExamOrder>lambdaQuery().eq(ExamOrder::getStatus, 1)
                .orderByAsc(ExamOrder::getOrderedTime);
        List<ExamOrderVO> rows = list(wrapper);
        if (keyword == null || keyword.isBlank()) return rows;
        String kw = keyword.trim().toLowerCase();
        return rows.stream().filter(row -> (row.patientName() != null && row.patientName().toLowerCase().contains(kw))
                || row.order().getOrderNo().toLowerCase().contains(kw)
                || row.items().stream().anyMatch(item -> item.getItemName().toLowerCase().contains(kw))).toList();
    }
    private List<ExamOrderVO> list(com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<ExamOrder> wrapper) {
        List<ExamOrder> orders = orderMapper.selectList(wrapper); if (orders.isEmpty()) return List.of();
        Map<Long,List<ExamOrderItem>> items = orderItemMapper.selectList(Wrappers.<ExamOrderItem>lambdaQuery()
                .in(ExamOrderItem::getOrderId, orders.stream().map(ExamOrder::getId).toList()))
                .stream().collect(Collectors.groupingBy(ExamOrderItem::getOrderId));
        return orders.stream().map(o -> toVO(o, items.getOrDefault(o.getId(), List.of()))).toList();
    }

    private ExamOrderVO toVO(ExamOrder order, List<ExamOrderItem> items) {
        Patient patient = patientMapper.selectById(order.getPatientId());
        Employee doctor = order.getDoctorId() == null ? null : employeeMapper.selectById(order.getDoctorId());
        Integer age = patient == null || patient.getBirthday() == null ? null
                : Period.between(patient.getBirthday(), LocalDate.now()).getYears();
        List<Long> itemIds = items.stream().map(ExamOrderItem::getItemId).filter(java.util.Objects::nonNull).toList();
        Map<Long, ExamItem> catalog = itemIds.isEmpty() ? Map.of()
                : itemMapper.selectBatchIds(itemIds).stream()
                .collect(Collectors.toMap(ExamItem::getId, Function.identity()));
        boolean fasting = items.stream().anyMatch(item -> {
            ExamItem source = catalog.get(item.getItemId());
            return source != null && Integer.valueOf(1).equals(source.getFastingRequired());
        });
        items.forEach(item -> {
            ExamItem source = catalog.get(item.getItemId());
            if (source != null) item.setItemCode(source.getItemCode());
        });
        return new ExamOrderVO(order, items, patient == null ? null : patient.getName(),
                patient == null ? null : patient.getGender(), age,
                doctor == null ? null : doctor.getName(), fasting);
    }
    private int inferAbnormal(String range, String value) {
        return ExamResultRules.inferAbnormal(range, value);
    }
}
