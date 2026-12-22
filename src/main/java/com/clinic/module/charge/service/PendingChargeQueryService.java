package com.clinic.module.charge.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.clinic.module.basic.entity.Patient;
import com.clinic.module.basic.mapper.PatientMapper;
import com.clinic.module.charge.dto.PendingChargeLineVO;
import com.clinic.module.charge.dto.UnifiedPendingChargeVO;
import com.clinic.module.charge.entity.Charge;
import com.clinic.module.charge.mapper.ChargeMapper;
import com.clinic.module.clinic.entity.Prescription;
import com.clinic.module.clinic.entity.PrescriptionItem;
import com.clinic.module.clinic.mapper.PrescriptionItemMapper;
import com.clinic.module.clinic.mapper.PrescriptionMapper;
import com.clinic.module.exam.entity.ExamItem;
import com.clinic.module.exam.entity.ExamOrder;
import com.clinic.module.exam.entity.ExamOrderItem;
import com.clinic.module.exam.mapper.ExamItemMapper;
import com.clinic.module.exam.mapper.ExamOrderItemMapper;
import com.clinic.module.exam.mapper.ExamOrderMapper;
import com.clinic.module.registration.entity.Registration;
import com.clinic.module.registration.mapper.RegistrationMapper;
import com.clinic.module.registration.service.RegistrationLifecycleService;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class PendingChargeQueryService {

    private static final Set<String> KINDS = Set.of("registration", "prescription", "exam");

    private final ChargeMapper chargeMapper;
    private final PrescriptionMapper presMapper;
    private final PrescriptionItemMapper prescriptionItemMapper;
    private final ExamOrderMapper examOrderMapper;
    private final ExamOrderItemMapper examOrderItemMapper;
    private final ExamItemMapper examItemMapper;
    private final PatientMapper patientMapper;
    private final RegistrationMapper registrationMapper;
    private final RegistrationLifecycleService registrationLifecycle;

    public PendingChargeQueryService(ChargeMapper chargeMapper, PrescriptionMapper presMapper,
                                     PrescriptionItemMapper prescriptionItemMapper,
                                     ExamOrderMapper examOrderMapper,
                                     ExamOrderItemMapper examOrderItemMapper,
                                     ExamItemMapper examItemMapper,
                                     PatientMapper patientMapper,
                                     RegistrationMapper registrationMapper,
                                     RegistrationLifecycleService registrationLifecycle) {
        this.chargeMapper = chargeMapper;
        this.presMapper = presMapper;
        this.prescriptionItemMapper = prescriptionItemMapper;
        this.examOrderMapper = examOrderMapper;
        this.examOrderItemMapper = examOrderItemMapper;
        this.examItemMapper = examItemMapper;
        this.patientMapper = patientMapper;
        this.registrationMapper = registrationMapper;
        this.registrationLifecycle = registrationLifecycle;
    }

    public IPage<UnifiedPendingChargeVO> pendingUnified(long page, long size, String keyword,
                                                        String kind, String sort, Long patientId) {
        registrationLifecycle.expirePaymentDue();
        String normalizedKind = normalizeKind(kind);
        List<UnifiedPendingChargeVO> rows = new ArrayList<>();
        if (normalizedKind == null || "registration".equals(normalizedKind)) {
            rows.addAll(registrationRows(patientId));
        }
        if (normalizedKind == null || "prescription".equals(normalizedKind)) {
            rows.addAll(prescriptionRows(patientId));
        }
        if (normalizedKind == null || "exam".equals(normalizedKind)) {
            rows.addAll(examRows(patientId));
        }
        String normalizedKeyword = StringUtils.hasText(keyword)
                ? keyword.trim().toLowerCase(Locale.ROOT) : null;
        if (normalizedKeyword != null) {
            String kw = normalizedKeyword;
            rows = rows.stream().filter(row -> matchesKeyword(row, kw)).collect(Collectors.toList());
        }
        rows.sort(comparator(ascending(sort)));
        long safePage = Math.max(1, page);
        long safeSize = size <= 0 ? 10 : Math.min(size, 500);
        int total = rows.size();
        long offset = safePage - 1 > total ? total : (safePage - 1) * safeSize;
        int from = (int) Math.min(offset, total);
        int to = (int) Math.min((long) from + safeSize, total);
        Page<UnifiedPendingChargeVO> result = new Page<>(safePage, safeSize, total);
        result.setRecords(new ArrayList<>(rows.subList(from, to)));
        return result;
    }

    public static boolean ascending(String sort) {
        return sort != null && "asc".equalsIgnoreCase(sort.trim());
    }

    private String normalizeKind(String kind) {
        if (!StringUtils.hasText(kind)) {
            return null;
        }
        String normalized = kind.trim().toLowerCase(Locale.ROOT);
        return KINDS.contains(normalized) ? normalized : null;
    }

    private Comparator<UnifiedPendingChargeVO> comparator(boolean asc) {
        Comparator<LocalDateTime> baseTimeOrder = asc
                ? Comparator.naturalOrder() : Comparator.reverseOrder();
        Comparator<LocalDateTime> timeOrder = Comparator.nullsLast(baseTimeOrder);
        Comparator<String> numberOrder = Comparator.nullsLast(Comparator.<String>reverseOrder());
        Comparator<Long> idOrder = Comparator.nullsLast(Comparator.<Long>reverseOrder());
        return Comparator.comparing(UnifiedPendingChargeVO::createTime, timeOrder)
                .thenComparing(UnifiedPendingChargeVO::bizNo, numberOrder)
                .thenComparing(UnifiedPendingChargeVO::chargeKind, numberOrder)
                .thenComparing(this::businessId, idOrder);
    }

    private Long businessId(UnifiedPendingChargeVO row) {
        if (row.chargeId() != null) {
            return row.chargeId();
        }
        if (row.presId() != null) {
            return row.presId();
        }
        return row.examOrderId();
    }

    private boolean matchesKeyword(UnifiedPendingChargeVO row, String keyword) {
        return contains(row.patientName(), keyword)
                || contains(row.patientPhone(), keyword)
                || contains(row.bizNo(), keyword)
                || contains(row.chargeNo(), keyword)
                || contains(row.regNo(), keyword)
                || contains(row.diagnosis(), keyword)
                || contains(row.displayName(), keyword)
                || row.items().stream().anyMatch(item -> contains(item.name(), keyword));
    }

    private boolean contains(String value, String keyword) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(keyword);
    }

    private List<UnifiedPendingChargeVO> registrationRows(Long patientId) {
        List<Charge> charges = chargeMapper.selectList(Wrappers.<Charge>lambdaQuery()
                .eq(Charge::getPayStatus, 1)
                .eq(patientId != null, Charge::getPatientId, patientId)
                .isNotNull(Charge::getRegId)
                .isNull(Charge::getPresId)
                .isNull(Charge::getExamOrderId)
                .gt(Charge::getRegFee, BigDecimal.ZERO)
                .orderByAsc(Charge::getId));
        if (charges.isEmpty()) {
            return List.of();
        }
        Map<Long, Registration> registrations = registrationsOf(
                charges.stream().map(Charge::getRegId).filter(Objects::nonNull).distinct().toList());
        Map<Long, Patient> patients = patientsOf(
                charges.stream().map(Charge::getPatientId).filter(Objects::nonNull).distinct().toList());
        List<UnifiedPendingChargeVO> result = new ArrayList<>();
        for (Charge charge : charges) {
            Registration reg = registrations.get(charge.getRegId());
            Patient patient = patients.get(charge.getPatientId());
            BigDecimal regFee = nvl(charge.getRegFee());
            BigDecimal total = charge.getAmount() == null ? regFee : charge.getAmount();
            result.add(new UnifiedPendingChargeVO(
                    "registration", charge.getId(), null, null, null,
                    reg != null && StringUtils.hasText(reg.getRegNo()) ? reg.getRegNo() : charge.getChargeNo(),
                    charge.getChargeNo(), charge.getRegId(), reg == null ? null : reg.getRegNo(),
                    charge.getPatientId(), patient == null ? null : patient.getName(),
                    patient == null ? null : patient.getGender(),
                    patient == null ? null : patient.getPhone(),
                    "门诊挂号费", "门诊挂号费",
                    regFee, BigDecimal.ZERO, BigDecimal.ZERO, total,
                    charge.getCreateTime(), reg == null ? null : reg.getPaymentDeadline(),
                    false, List.of()));
        }
        return result;
    }

    private List<UnifiedPendingChargeVO> prescriptionRows(Long patientId) {
        List<Prescription> prescriptions = presMapper.selectList(Wrappers.<Prescription>lambdaQuery()
                .eq(Prescription::getStatus, 1)
                .eq(patientId != null, Prescription::getPatientId, patientId)
                .orderByAsc(Prescription::getId));
        if (prescriptions.isEmpty()) {
            return List.of();
        }
        List<Long> presIds = prescriptions.stream().map(Prescription::getId).toList();
        List<Long> regIds = prescriptions.stream().map(Prescription::getRegId)
                .filter(Objects::nonNull).distinct().toList();
        Map<Long, Registration> registrations = registrationsOf(regIds);
        Map<Long, Patient> patients = patientsOf(
                prescriptions.stream().map(Prescription::getPatientId).filter(Objects::nonNull).distinct().toList());
        Map<Long, List<PendingChargeLineVO>> itemsByPres = prescriptionItemMapper.selectList(
                        Wrappers.<PrescriptionItem>lambdaQuery()
                                .in(PrescriptionItem::getPresId, presIds)
                                .orderByAsc(PrescriptionItem::getId))
                .stream()
                .collect(Collectors.groupingBy(PrescriptionItem::getPresId, LinkedHashMap::new,
                        Collectors.mapping(item -> new PendingChargeLineVO(item.getMedicineName(), item.getQuantity()),
                                Collectors.toList())));
        Set<Long> separatedRegistration = new HashSet<>();
        if (!regIds.isEmpty()) {
            chargeMapper.selectList(Wrappers.<Charge>lambdaQuery()
                            .in(Charge::getRegId, regIds)
                            .isNull(Charge::getPresId)
                            .isNull(Charge::getExamOrderId)
                            .gt(Charge::getRegFee, BigDecimal.ZERO)
                            .in(Charge::getPayStatus, 1, 2))
                    .forEach(charge -> separatedRegistration.add(charge.getRegId()));
        }
        Map<Long, Long> firstPendingPresByReg = new LinkedHashMap<>();
        for (Prescription pres : prescriptions) {
            firstPendingPresByReg.putIfAbsent(pres.getRegId(), pres.getId());
        }
        Map<Long, BigDecimal> legacyRegFeeByPres = new HashMap<>();
        for (Prescription pres : prescriptions) {
            if (!Objects.equals(firstPendingPresByReg.get(pres.getRegId()), pres.getId())) {
                continue;
            }
            Registration reg = registrations.get(pres.getRegId());
            if (reg != null && reg.getRegFee() != null && reg.getRegFee().signum() > 0
                    && !separatedRegistration.contains(reg.getId())) {
                legacyRegFeeByPres.put(pres.getId(), reg.getRegFee());
            }
        }
        List<UnifiedPendingChargeVO> result = new ArrayList<>();
        for (Prescription pres : prescriptions) {
            Registration reg = registrations.get(pres.getRegId());
            Patient patient = patients.get(pres.getPatientId());
            BigDecimal regFee = legacyRegFeeByPres.getOrDefault(pres.getId(), BigDecimal.ZERO);
            BigDecimal presAmount = nvl(pres.getTotalAmount());
            String diagnosis = StringUtils.hasText(pres.getDiagnosis()) ? pres.getDiagnosis() : "处方";
            result.add(new UnifiedPendingChargeVO(
                    "prescription", null, pres.getId(), null,
                    pres.getPresNo(), pres.getPresNo(), null, pres.getRegId(), reg == null ? null : reg.getRegNo(),
                    pres.getPatientId(), patient == null ? null : patient.getName(),
                    patient == null ? null : patient.getGender(),
                    patient == null ? null : patient.getPhone(),
                    pres.getDiagnosis(), diagnosis,
                    regFee, presAmount, BigDecimal.ZERO, regFee.add(presAmount),
                    pres.getCreateTime(), null, false,
                    itemsByPres.getOrDefault(pres.getId(), List.of())));
        }
        return result;
    }

    private List<UnifiedPendingChargeVO> examRows(Long patientId) {
        List<ExamOrder> orders = examOrderMapper.selectList(Wrappers.<ExamOrder>lambdaQuery()
                .eq(ExamOrder::getStatus, 1)
                .eq(patientId != null, ExamOrder::getPatientId, patientId)
                .orderByAsc(ExamOrder::getId));
        if (orders.isEmpty()) {
            return List.of();
        }
        List<Long> orderIds = orders.stream().map(ExamOrder::getId).toList();
        Map<Long, List<ExamOrderItem>> itemsByOrder = examOrderItemMapper.selectList(
                        Wrappers.<ExamOrderItem>lambdaQuery()
                                .in(ExamOrderItem::getOrderId, orderIds)
                                .orderByAsc(ExamOrderItem::getId))
                .stream()
                .collect(Collectors.groupingBy(ExamOrderItem::getOrderId));
        List<Long> itemIds = itemsByOrder.values().stream().flatMap(List::stream)
                .map(ExamOrderItem::getItemId).filter(Objects::nonNull).distinct().toList();
        Map<Long, ExamItem> catalog = itemIds.isEmpty() ? Map.of()
                : examItemMapper.selectBatchIds(itemIds).stream()
                .collect(Collectors.toMap(ExamItem::getId, item -> item));
        Map<Long, Registration> registrations = registrationsOf(
                orders.stream().map(ExamOrder::getRegId).filter(Objects::nonNull).distinct().toList());
        Map<Long, Patient> patients = patientsOf(
                orders.stream().map(ExamOrder::getPatientId).filter(Objects::nonNull).distinct().toList());
        List<UnifiedPendingChargeVO> result = new ArrayList<>();
        for (ExamOrder order : orders) {
            List<ExamOrderItem> lines = itemsByOrder.getOrDefault(order.getId(), List.of());
            boolean fasting = lines.stream().anyMatch(line -> {
                ExamItem item = catalog.get(line.getItemId());
                return item != null && Integer.valueOf(1).equals(item.getFastingRequired());
            });
            List<PendingChargeLineVO> itemLines = lines.stream()
                    .map(line -> new PendingChargeLineVO(line.getItemName(), null))
                    .toList();
            String joinedNames = lines.stream().map(ExamOrderItem::getItemName)
                    .filter(StringUtils::hasText).collect(Collectors.joining("、"));
            String displayName = StringUtils.hasText(joinedNames) ? joinedNames : order.getOrderNo();
            String diagnosis = "检查：" + displayName + (fasting ? "（空腹）" : "");
            Registration reg = registrations.get(order.getRegId());
            Patient patient = patients.get(order.getPatientId());
            BigDecimal total = nvl(order.getTotalAmount());
            LocalDateTime createTime = order.getOrderedTime() != null
                    ? order.getOrderedTime() : order.getCreateTime();
            result.add(new UnifiedPendingChargeVO(
                    "exam", null, null, order.getId(), null,
                    order.getOrderNo(), null, order.getRegId(),
                    reg == null ? null : reg.getRegNo(),
                    order.getPatientId(), patient == null ? null : patient.getName(),
                    patient == null ? null : patient.getGender(),
                    patient == null ? null : patient.getPhone(),
                    diagnosis, displayName,
                    BigDecimal.ZERO, BigDecimal.ZERO, total, total,
                    createTime, null, fasting, itemLines));
        }
        return result;
    }

    private Map<Long, Registration> registrationsOf(List<Long> ids) {
        if (ids.isEmpty()) {
            return Map.of();
        }
        return registrationMapper.selectBatchIds(ids).stream()
                .collect(Collectors.toMap(Registration::getId, item -> item));
    }

    private Map<Long, Patient> patientsOf(List<Long> ids) {
        if (ids.isEmpty()) {
            return Map.of();
        }
        return patientMapper.selectBatchIds(ids).stream()
                .collect(Collectors.toMap(Patient::getId, item -> item));
    }

    private BigDecimal nvl(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }
}
