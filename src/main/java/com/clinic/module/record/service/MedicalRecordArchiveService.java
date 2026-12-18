package com.clinic.module.record.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.clinic.common.BizException;
import com.clinic.common.ErrorCode;
import com.clinic.module.basic.entity.Department;
import com.clinic.module.basic.entity.Employee;
import com.clinic.module.basic.entity.Patient;
import com.clinic.module.basic.mapper.DepartmentMapper;
import com.clinic.module.basic.mapper.EmployeeMapper;
import com.clinic.module.basic.mapper.PatientMapper;
import com.clinic.module.clinic.dto.PrescriptionItemVO;
import com.clinic.module.clinic.dto.PrescriptionVO;
import com.clinic.module.clinic.entity.Prescription;
import com.clinic.module.clinic.entity.PrescriptionItem;
import com.clinic.module.clinic.mapper.PrescriptionItemMapper;
import com.clinic.module.clinic.mapper.PrescriptionMapper;
import com.clinic.module.clinic.support.VisitDoctorGuard;
import com.clinic.module.exam.dto.ExamOrderVO;
import com.clinic.module.exam.entity.ExamOrder;
import com.clinic.module.exam.entity.ExamOrderItem;
import com.clinic.module.exam.mapper.ExamOrderItemMapper;
import com.clinic.module.exam.mapper.ExamOrderMapper;
import com.clinic.module.patient.service.PatientAccessService;
import com.clinic.module.record.dto.MedicalRecordDetailVO;
import com.clinic.module.record.dto.MedicalRecordSummaryVO;
import com.clinic.module.record.entity.MedicalRecord;
import com.clinic.module.record.mapper.MedicalRecordArchiveMapper;
import com.clinic.module.record.mapper.MedicalRecordMapper;
import com.clinic.module.registration.entity.Registration;
import com.clinic.module.registration.mapper.RegistrationMapper;
import com.clinic.module.schedule.entity.Schedule;
import com.clinic.module.schedule.mapper.ScheduleMapper;
import com.clinic.security.LoginUser;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.time.Period;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class MedicalRecordArchiveService {
    private static final int MAX_PAGE_SIZE = 30;

    private final MedicalRecordArchiveMapper archiveMapper;
    private final MedicalRecordMapper recordMapper;
    private final RegistrationMapper registrationMapper;
    private final PatientMapper patientMapper;
    private final PatientAccessService patientAccessService;
    private final VisitDoctorGuard doctorGuard;
    private final EmployeeMapper employeeMapper;
    private final DepartmentMapper departmentMapper;
    private final ScheduleMapper scheduleMapper;
    private final ExamOrderMapper examOrderMapper;
    private final ExamOrderItemMapper examOrderItemMapper;
    private final PrescriptionMapper prescriptionMapper;
    private final PrescriptionItemMapper prescriptionItemMapper;

    public MedicalRecordArchiveService(MedicalRecordArchiveMapper archiveMapper,
                                       MedicalRecordMapper recordMapper,
                                       RegistrationMapper registrationMapper,
                                       PatientMapper patientMapper,
                                       PatientAccessService patientAccessService,
                                       VisitDoctorGuard doctorGuard,
                                       EmployeeMapper employeeMapper,
                                       DepartmentMapper departmentMapper,
                                       ScheduleMapper scheduleMapper,
                                       ExamOrderMapper examOrderMapper,
                                       ExamOrderItemMapper examOrderItemMapper,
                                       PrescriptionMapper prescriptionMapper,
                                       PrescriptionItemMapper prescriptionItemMapper) {
        this.archiveMapper = archiveMapper;
        this.recordMapper = recordMapper;
        this.registrationMapper = registrationMapper;
        this.patientMapper = patientMapper;
        this.patientAccessService = patientAccessService;
        this.doctorGuard = doctorGuard;
        this.employeeMapper = employeeMapper;
        this.departmentMapper = departmentMapper;
        this.scheduleMapper = scheduleMapper;
        this.examOrderMapper = examOrderMapper;
        this.examOrderItemMapper = examOrderItemMapper;
        this.prescriptionMapper = prescriptionMapper;
        this.prescriptionItemMapper = prescriptionItemMapper;
    }

    public IPage<MedicalRecordSummaryVO> page(LoginUser user, Long requestedPatientId,
                                              Integer year, String keyword,
                                              long page, long size) {
        Long patientId = resolvePatientAccess(user, requestedPatientId);
        if (year != null && (year < 1900 || year > LocalDate.now().getYear() + 1)) {
            throw new BizException(ErrorCode.PARAM_ERROR, "就诊年份不正确");
        }
        long safePage = Math.max(1, page);
        long safeSize = Math.min(MAX_PAGE_SIZE, Math.max(1, size));
        String normalizedKeyword = StringUtils.hasText(keyword) ? keyword.trim() : null;
        IPage<MedicalRecordSummaryVO> result = archiveMapper.selectArchivePage(
                new Page<>(safePage, safeSize), patientId, year, normalizedKeyword);
        result.getRecords().forEach(row -> {
            row.setHasExamReport(Boolean.TRUE.equals(row.getHasExamReport()));
            row.setHasPrescription(Boolean.TRUE.equals(row.getHasPrescription()));
            row.setFollowUpScheduled(Boolean.TRUE.equals(row.getFollowUpScheduled()));
        });
        return result;
    }

    public MedicalRecordDetailVO detail(Long recordId, LoginUser user) {
        MedicalRecord record = recordId == null ? null : recordMapper.selectById(recordId);
        if (record == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "病历不存在");
        }
        resolvePatientAccess(user, record.getPatientId());
        Registration registration = registrationMapper.selectById(record.getRegId());
        if (registration == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "病历关联的挂号不存在");
        }
        if (!Integer.valueOf(2).equals(record.getStatus())
                || !Integer.valueOf(4).equals(registration.getVisitStatus())) {
            throw new BizException(ErrorCode.NOT_FOUND, "该病历尚未完成，暂不可查看");
        }

        Patient patient = patientMapper.selectById(record.getPatientId());
        Employee doctor = employeeMapper.selectById(record.getDoctorId());
        Department department = departmentMapper.selectById(registration.getDeptId());
        Schedule schedule = scheduleMapper.selectById(registration.getScheduleId());
        LocalDate visitDate = schedule == null ? null : schedule.getWorkDate();
        if (visitDate == null && record.getSignedTime() != null) {
            visitDate = record.getSignedTime().toLocalDate();
        }
        Integer age = patient == null || patient.getBirthday() == null ? null
                : Period.between(patient.getBirthday(), LocalDate.now()).getYears();

        List<ExamOrderVO> exams = examOrders(registration, patient, doctor, age);
        List<PrescriptionVO> prescriptions = prescriptions(registration, patient, doctor);
        boolean canArrange = user != null && "doctor".equals(user.getRoleCode())
                && doctorGuard.isAssignedDoctor(registration, user);
        return new MedicalRecordDetailVO(record.getId(), record.getRegId(), registration.getRegNo(),
                record.getPatientId(), patient == null ? null : patient.getName(),
                patient == null ? null : patient.getGender(), age,
                patient == null ? null : patient.getPhone(),
                patient == null ? null : patient.getAllergyHistory(), record.getAllergySnapshot(),
                record.getDoctorId(), doctor == null ? null : doctor.getName(),
                registration.getDeptId(), department == null ? null : department.getDeptName(),
                visitDate, schedule == null ? null : schedule.getTimeSlot(),
                registration.getVisitStatus(), record.getStatus(),
                record.getChiefComplaint(), record.getPresentIllness(), record.getPastHistory(),
                record.getPhysicalExam(), record.getTemperature(), record.getSystolicBp(),
                record.getDiastolicBp(), record.getPulse(), record.getRespiratoryRate(),
                record.getHeight(), record.getWeight(), record.getDiagnosis(),
                record.getDiagnosisCode(), record.getAdvice(), record.getSignedTime(),
                record.getCreateTime(), exams, prescriptions, canArrange);
    }

    /**
     * 供旧的按挂号读取接口复用，防止通过改 URL 绕过归档详情接口的归属校验。
     */
    public void requirePatientAccess(LoginUser user, Long patientId) {
        resolvePatientAccess(user, patientId);
    }

    private Long resolvePatientAccess(LoginUser user, Long requestedPatientId) {
        if (user == null) {
            throw new BizException(ErrorCode.FORBIDDEN, "无权查看该患者病历");
        }
        if ("patient".equals(user.getRoleCode())) {
            return patientAccessService.resolve(user, requestedPatientId);
        }
        if ("admin".equals(user.getRoleCode())) {
            if (requestedPatientId == null) {
                throw new BizException(ErrorCode.PARAM_ERROR, "请选择患者");
            }
            if (patientMapper.selectById(requestedPatientId) == null) {
                throw new BizException(ErrorCode.NOT_FOUND, "患者不存在");
            }
            return requestedPatientId;
        }
        if (!"doctor".equals(user.getRoleCode())) {
            throw new BizException(ErrorCode.FORBIDDEN, "无权查看该患者病历");
        }
        if (requestedPatientId == null) {
            throw new BizException(ErrorCode.PARAM_ERROR, "请选择患者");
        }
        Employee doctor = doctorGuard.employeeOf(user);
        if (doctor == null) {
            throw new BizException(ErrorCode.FORBIDDEN, "当前账号未关联医生档案，无权查看患者病历");
        }
        boolean directlyRelated = registrationMapper.selectCount(Wrappers.<Registration>lambdaQuery()
                .eq(Registration::getPatientId, requestedPatientId)
                .eq(Registration::getDoctorId, doctor.getId())) > 0;
        boolean departmentRelated = doctor.getDeptId() != null
                && registrationMapper.selectCount(Wrappers.<Registration>lambdaQuery()
                .eq(Registration::getPatientId, requestedPatientId)
                .eq(Registration::getDeptId, doctor.getDeptId())) > 0;
        if (!directlyRelated && !departmentRelated) {
            throw new BizException(ErrorCode.FORBIDDEN,
                    "无权查看该患者病历：仅可查看本人接诊或本科室接诊过的患者");
        }
        return requestedPatientId;
    }

    private List<ExamOrderVO> examOrders(Registration registration, Patient patient,
                                         Employee doctor, Integer age) {
        List<ExamOrder> orders = examOrderMapper.selectList(Wrappers.<ExamOrder>lambdaQuery()
                .eq(ExamOrder::getRegId, registration.getId())
                .orderByDesc(ExamOrder::getId));
        if (orders.isEmpty()) {
            return List.of();
        }
        Map<Long, List<ExamOrderItem>> items = examOrderItemMapper.selectList(
                        Wrappers.<ExamOrderItem>lambdaQuery().in(ExamOrderItem::getOrderId,
                                orders.stream().map(ExamOrder::getId).toList()))
                .stream().collect(Collectors.groupingBy(ExamOrderItem::getOrderId));
        return orders.stream().map(order -> new ExamOrderVO(order,
                items.getOrDefault(order.getId(), List.of()),
                patient == null ? null : patient.getName(),
                patient == null ? null : patient.getGender(), age,
                doctor == null ? null : doctor.getName(), false)).toList();
    }

    private List<PrescriptionVO> prescriptions(Registration registration, Patient patient,
                                               Employee doctor) {
        List<Prescription> rows = prescriptionMapper.selectList(Wrappers.<Prescription>lambdaQuery()
                .eq(Prescription::getRegId, registration.getId())
                .orderByDesc(Prescription::getId));
        if (rows.isEmpty()) {
            return List.of();
        }
        Map<Long, List<PrescriptionItem>> items = prescriptionItemMapper.selectList(
                        Wrappers.<PrescriptionItem>lambdaQuery().in(PrescriptionItem::getPresId,
                                rows.stream().map(Prescription::getId).toList()))
                .stream().collect(Collectors.groupingBy(PrescriptionItem::getPresId));
        return rows.stream().map(pres -> new PrescriptionVO(pres.getId(), pres.getPresNo(),
                pres.getRegId(), patient == null ? null : patient.getName(),
                doctor == null ? null : doctor.getName(), pres.getDiagnosis(), pres.getAdvice(),
                pres.getTotalAmount(), pres.getStatus(), pres.getCreateTime(),
                items.getOrDefault(pres.getId(), Collections.emptyList()).stream()
                        .map(item -> new PrescriptionItemVO(item.getMedicineId(),
                                item.getMedicineName(), item.getSpec(), item.getQuantity(),
                                item.getUnitPrice(), item.getDosage(), item.getFrequency(),
                                item.getDays(), item.getSubtotal()))
                        .toList())).toList();
    }
}
