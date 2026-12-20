package com.clinic.module.record.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.clinic.common.BizException;
import com.clinic.common.ErrorCode;
import com.clinic.module.audit.service.AuditLogService;
import com.clinic.module.basic.entity.Patient;
import com.clinic.module.basic.mapper.PatientMapper;
import com.clinic.module.clinic.dto.CompletionAlertVO;
import com.clinic.module.clinic.dto.CompletionCheckVO;
import com.clinic.module.clinic.dto.CompleteVisitDTO;
import com.clinic.module.clinic.dto.VisitCompletionVO;
import com.clinic.module.clinic.entity.Prescription;
import com.clinic.module.clinic.entity.VisitCompletionLog;
import com.clinic.module.clinic.mapper.PrescriptionMapper;
import com.clinic.module.clinic.mapper.VisitCompletionLogMapper;
import com.clinic.module.clinic.support.VisitDoctorGuard;
import com.clinic.module.clinic.support.VisitStatuses;
import com.clinic.module.exam.entity.ExamOrder;
import com.clinic.module.exam.mapper.ExamOrderMapper;
import com.clinic.module.record.dto.MedicalRecordDTO;
import com.clinic.module.record.dto.MedicalRecordVO;
import com.clinic.module.record.entity.MedicalRecord;
import com.clinic.module.record.mapper.MedicalRecordMapper;
import com.clinic.module.registration.entity.Registration;
import com.clinic.module.registration.mapper.RegistrationMapper;
import com.clinic.security.LoginUser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

@Service
public class MedicalRecordService {
    private final MedicalRecordMapper mapper;
    private final RegistrationMapper registrationMapper;
    private final PatientMapper patientMapper;
    private final AuditLogService auditLogService;
    private final VisitDoctorGuard doctorGuard;
    private final PrescriptionMapper prescriptionMapper;
    private final ExamOrderMapper examOrderMapper;
    private final VisitCompletionLogMapper completionLogMapper;
    private final MedicalRecordArchiveService archiveService;

    public MedicalRecordService(MedicalRecordMapper mapper, RegistrationMapper registrationMapper,
                                PatientMapper patientMapper,
                                AuditLogService auditLogService, VisitDoctorGuard doctorGuard,
                                PrescriptionMapper prescriptionMapper, ExamOrderMapper examOrderMapper,
                                VisitCompletionLogMapper completionLogMapper,
                                MedicalRecordArchiveService archiveService) {
        this.mapper = mapper;
        this.registrationMapper = registrationMapper;
        this.patientMapper = patientMapper;
        this.auditLogService = auditLogService;
        this.doctorGuard = doctorGuard;
        this.prescriptionMapper = prescriptionMapper;
        this.examOrderMapper = examOrderMapper;
        this.completionLogMapper = completionLogMapper;
        this.archiveService = archiveService;
    }

    @Transactional
    public MedicalRecordVO ensureDraft(Long regId, LoginUser user) {
        Registration reg = requireReg(regId);
        doctorGuard.requireAssignedDoctor(reg, user);
        MedicalRecord record = byReg(regId);
        if (record != null) return toVO(record);
        record = new MedicalRecord();
        record.setRegId(regId); record.setPatientId(reg.getPatientId()); record.setDoctorId(reg.getDoctorId());
        Patient patient = patientMapper.selectById(reg.getPatientId());
        record.setAllergySnapshot(patient == null ? null : patient.getAllergyHistory());
        record.setStatus(1); record.setCreateBy(user == null ? null : user.getUsername());
        mapper.insert(record);
        return toVO(record);
    }

    @Transactional
    public MedicalRecordVO saveDraft(MedicalRecordDTO dto, LoginUser user) {
        Registration reg = requireRegForUpdate(dto.regId());
        doctorGuard.requireAssignedDoctor(reg, user);
        if (!VisitStatuses.isInProgress(reg.getVisitStatus())) {
            throw new BizException(ErrorCode.BIZ_ERROR, "只有正在接诊的挂号可以保存病历");
        }
        MedicalRecord record = byReg(dto.regId());
        if (record == null) record = new MedicalRecord();
        apply(record, dto);
        if (record.getId() == null) mapper.insert(record); else mapper.updateById(record);
        return toVO(record);
    }

    @Transactional
    public CompletionCheckVO completionCheck(Long regId, LoginUser user) {
        Registration reg = requireReg(regId);
        doctorGuard.requireAssignedDoctor(reg, user);
        return checkCompletion(reg);
    }

    @Transactional
    public VisitCompletionVO complete(Long regId, CompleteVisitDTO dto, LoginUser user) {
        Registration reg = requireRegForUpdate(regId);
        doctorGuard.requireAssignedDoctor(reg, user);
        if (!VisitStatuses.isInProgress(reg.getVisitStatus())) {
            throw new BizException(ErrorCode.BIZ_ERROR, "当前挂号不在接诊中，不能完成就诊");
        }
        MedicalRecord record = byReg(regId);
        CompletionCheckVO check = checkCompletion(reg);
        if (check.diagnosisMissing()) {
            throw new BizException(ErrorCode.BIZ_ERROR, "请先填写诊断并保存病历");
        }
        boolean confirmUnreported = dto != null && dto.confirmUnreported();
        boolean confirmUnpaid = dto != null && dto.confirmUnpaid();
        if (!check.unreportedExams().isEmpty() && !confirmUnreported) {
            throw new BizException(ErrorCode.BIZ_ERROR,
                    "仍有检查单未出报告，请选择等报告后再完成，或确认报告出来后复诊查看");
        }
        if (!check.unpaidCharges().isEmpty() && !confirmUnpaid) {
            throw new BizException(ErrorCode.BIZ_ERROR,
                    "仍有检查单或处方未缴费，请确认可继续完成就诊并保留待缴费记录");
        }
        LocalDateTime completedTime = LocalDateTime.now();
        int regUpdated = registrationMapper.update(null, Wrappers.<Registration>lambdaUpdate()
                .eq(Registration::getId, regId).in(Registration::getVisitStatus, 2, 3, 8)
                .set(Registration::getVisitStatus, VisitStatuses.COMPLETED)
                .set(Registration::getCompletedTime, completedTime)
                .set(Registration::getCompletedBy, user.getId()));
        if (regUpdated == 0) throw new BizException(ErrorCode.BIZ_ERROR, "挂号状态已变化，请刷新后重试");

        record.setStatus(2);
        record.setSignedTime(completedTime);
        mapper.updateById(record);
        // 完成前已经出具且医生当时可见的报告不产生“报告后提醒”；完成之后才出的报告才进入提醒。
        examOrderMapper.update(null, Wrappers.<ExamOrder>lambdaUpdate()
                .eq(ExamOrder::getRegId, regId)
                .eq(ExamOrder::getStatus, 4)
                .isNull(ExamOrder::getDoctorReviewedTime)
                .set(ExamOrder::getDoctorReviewedTime, completedTime)
                .set(ExamOrder::getDoctorReviewedBy, reg.getDoctorId()));

        VisitCompletionLog log = new VisitCompletionLog();
        log.setRegId(regId);
        log.setDoctorId(reg.getDoctorId());
        log.setCompletedBy(user.getId());
        log.setCompletedTime(completedTime);
        log.setAcknowledgedUnreported(confirmUnreported ? 1 : 0);
        log.setAcknowledgedUnpaid(confirmUnpaid ? 1 : 0);
        log.setUnreportedSnapshot(snapshot(check.unreportedExams()));
        log.setUnpaidSnapshot(snapshot(check.unpaidCharges()));
        log.setTotalUnpaid(check.totalUnpaid());
        completionLogMapper.insert(log);

        auditLogService.record("CLINIC", "COMPLETE_VISIT", "REGISTRATION", regId, reg.getRegNo(), user.getId(),
                "医生确认完成就诊；挂号ID：" + regId,
                "就诊阶段：接诊中",
                "就诊阶段：已完成；未出报告确认：" + confirmUnreported
                        + "；未缴费确认：" + confirmUnpaid
                        + "；未出报告：" + snapshot(check.unreportedExams())
                        + "；未缴费：" + snapshot(check.unpaidCharges()));
        return new VisitCompletionVO(regId, completedTime, confirmUnreported, confirmUnpaid,
                log.getUnreportedSnapshot(), log.getUnpaidSnapshot(), check.totalUnpaid());
    }

    public MedicalRecordVO current(Long regId, LoginUser user) {
        Registration registration = requireReg(regId);
        archiveService.requirePatientAccess(user, registration.getPatientId());
        return toVO(byReg(regId));
    }

    public void requirePatientAccess(LoginUser user, Long patientId) {
        archiveService.requirePatientAccess(user, patientId);
    }

    public List<MedicalRecordVO> recentForPatient(Long patientId, LoginUser user) {
        archiveService.requirePatientAccess(user, patientId);
        return mapper.selectList(Wrappers.<MedicalRecord>lambdaQuery().eq(MedicalRecord::getPatientId, patientId)
                .eq(MedicalRecord::getStatus, 2).orderByDesc(MedicalRecord::getSignedTime).last("LIMIT 5")).stream().map(this::toVO).toList();
    }

    public List<MedicalRecordVO> recentForDoctor(Long patientId, LoginUser user) {
        archiveService.requirePatientAccess(user, patientId);
        return mapper.selectList(Wrappers.<MedicalRecord>lambdaQuery()
                        .eq(MedicalRecord::getPatientId, patientId)
                        .orderByDesc(MedicalRecord::getCreateTime).last("LIMIT 5"))
                .stream().map(this::toVO).toList();
    }

    private void apply(MedicalRecord r, MedicalRecordDTO d) {
        r.setRegId(d.regId()); r.setChiefComplaint(d.chiefComplaint()); r.setPresentIllness(d.presentIllness());
        r.setPastHistory(d.pastHistory()); r.setAllergySnapshot(d.allergySnapshot()); r.setPhysicalExam(d.physicalExam());
        r.setTemperature(d.temperature()); r.setSystolicBp(d.systolicBp()); r.setDiastolicBp(d.diastolicBp());
        r.setPulse(d.pulse()); r.setRespiratoryRate(d.respiratoryRate()); r.setHeight(d.height()); r.setWeight(d.weight());
        r.setDiagnosis(d.diagnosis()); r.setDiagnosisCode(d.diagnosisCode());
        // 自动保存可能不带医嘱；空值不得抹掉已经写入的医嘱。清空医嘱需走明确的专门操作。
        if (StringUtils.hasText(d.advice())) {
            r.setAdvice(d.advice());
        }
        r.setStatus(1);
        if (r.getPatientId() == null) { Registration reg = requireReg(d.regId()); r.setPatientId(reg.getPatientId()); r.setDoctorId(reg.getDoctorId()); }
    }
    private Registration requireReg(Long id) { Registration r = registrationMapper.selectById(id); if (r == null) throw new BizException(ErrorCode.NOT_FOUND, "挂号不存在"); return r; }
    private Registration requireRegForUpdate(Long id) {
        Registration r = registrationMapper.selectByIdForUpdate(id);
        if (r == null) throw new BizException(ErrorCode.NOT_FOUND, "挂号不存在");
        return r;
    }
    private CompletionCheckVO checkCompletion(Registration reg) {
        MedicalRecord record = byReg(reg.getId());
        boolean diagnosisMissing = record == null || record.getDiagnosis() == null || record.getDiagnosis().isBlank();
        List<ExamOrder> exams = examOrderMapper.selectList(Wrappers.<ExamOrder>lambdaQuery()
                .eq(ExamOrder::getRegId, reg.getId()).orderByAsc(ExamOrder::getId));
        List<Prescription> prescriptions = prescriptionMapper.selectList(Wrappers.<Prescription>lambdaQuery()
                .eq(Prescription::getRegId, reg.getId()).orderByAsc(Prescription::getId));
        List<CompletionAlertVO> unreported = exams.stream()
                .filter(exam -> exam.getStatus() != null && exam.getStatus() >= 1 && exam.getStatus() <= 3)
                .map(exam -> new CompletionAlertVO(exam.getId(), exam.getOrderNo(),
                        exam.getTotalAmount(), examStatusName(exam.getStatus())))
                .toList();
        List<CompletionAlertVO> unpaid = new java.util.ArrayList<>();
        exams.stream().filter(exam -> Integer.valueOf(1).equals(exam.getStatus()))
                .forEach(exam -> unpaid.add(new CompletionAlertVO(exam.getId(), exam.getOrderNo(),
                        zero(exam.getTotalAmount()), "检查单待缴费")));
        prescriptions.stream().filter(pres -> Integer.valueOf(1).equals(pres.getStatus()))
                .forEach(pres -> unpaid.add(new CompletionAlertVO(pres.getId(), pres.getPresNo(),
                        zero(pres.getTotalAmount()), "处方待缴费")));
        BigDecimal totalUnpaid = unpaid.stream().map(CompletionAlertVO::amount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        return new CompletionCheckVO(diagnosisMissing, unreported, unpaid, totalUnpaid);
    }

    private String snapshot(List<CompletionAlertVO> alerts) {
        if (alerts.isEmpty()) {
            return "无";
        }
        return alerts.stream().map(alert -> alert.no() + "（" + alert.amount().toPlainString()
                        + "元，" + alert.status() + "）")
                .collect(Collectors.joining("、"));
    }

    private BigDecimal zero(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private String examStatusName(Integer status) {
        return switch (status == null ? 0 : status) {
            case 1 -> "待缴费未报告";
            case 2 -> "待检查";
            case 3 -> "检查中";
            default -> "未出报告";
        };
    }
    private MedicalRecord byReg(Long regId) { return mapper.selectOne(Wrappers.<MedicalRecord>lambdaQuery().eq(MedicalRecord::getRegId, regId).last("LIMIT 1")); }
    private MedicalRecordVO toVO(MedicalRecord r) { return r == null ? null : new MedicalRecordVO(r.getId(), r.getRegId(), r.getPatientId(), r.getDoctorId(), r.getChiefComplaint(), r.getPresentIllness(), r.getPastHistory(), r.getAllergySnapshot(), r.getPhysicalExam(), r.getTemperature(), r.getSystolicBp(), r.getDiastolicBp(), r.getPulse(), r.getRespiratoryRate(), r.getHeight(), r.getWeight(), r.getDiagnosis(), r.getDiagnosisCode(), r.getAdvice(), r.getStatus(), r.getSignedTime(), r.getCreateTime()); }
}
