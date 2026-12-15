package com.clinic.module.record.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.clinic.common.BizException;
import com.clinic.common.ErrorCode;
import com.clinic.module.audit.service.AuditLogService;
import com.clinic.module.basic.entity.Employee;
import com.clinic.module.basic.entity.Patient;
import com.clinic.module.basic.mapper.EmployeeMapper;
import com.clinic.module.basic.mapper.PatientMapper;
import com.clinic.module.record.dto.MedicalRecordDTO;
import com.clinic.module.record.dto.MedicalRecordVO;
import com.clinic.module.record.entity.MedicalRecord;
import com.clinic.module.record.mapper.MedicalRecordMapper;
import com.clinic.module.registration.entity.Registration;
import com.clinic.module.registration.mapper.RegistrationMapper;
import com.clinic.security.LoginUser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDateTime;
import java.util.List;

@Service
public class MedicalRecordService {
    private final MedicalRecordMapper mapper;
    private final RegistrationMapper registrationMapper;
    private final PatientMapper patientMapper;
    private final EmployeeMapper employeeMapper;
    private final AuditLogService auditLogService;

    public MedicalRecordService(MedicalRecordMapper mapper, RegistrationMapper registrationMapper,
                                PatientMapper patientMapper, EmployeeMapper employeeMapper,
                                AuditLogService auditLogService) {
        this.mapper = mapper;
        this.registrationMapper = registrationMapper;
        this.patientMapper = patientMapper;
        this.employeeMapper = employeeMapper;
        this.auditLogService = auditLogService;
    }

    @Transactional
    public MedicalRecordVO ensureDraft(Long regId, LoginUser user) {
        Registration reg = requireReg(regId);
        ensureDoctor(reg, user);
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
        Registration reg = requireReg(dto.regId());
        ensureDoctor(reg, user);
        if (reg.getVisitStatus() != 2) throw new BizException(ErrorCode.BIZ_ERROR, "仅接诊中的挂号可保存病历");
        MedicalRecord record = byReg(dto.regId());
        if (record == null) record = new MedicalRecord();
        apply(record, dto);
        if (record.getId() == null) mapper.insert(record); else mapper.updateById(record);
        return toVO(record);
    }

    @Transactional
    public void complete(Long regId, LoginUser user) {
        Registration reg = requireReg(regId);
        ensureDoctor(reg, user);
        if (reg.getVisitStatus() == 8) throw new BizException(ErrorCode.BIZ_ERROR, "检查报告尚未完成，不能结束就诊");
        if (reg.getVisitStatus() != 2) throw new BizException(ErrorCode.BIZ_ERROR, "当前挂号不能完成就诊");
        MedicalRecord record = byReg(regId);
        if (record == null || record.getDiagnosis() == null || record.getDiagnosis().isBlank()) {
            throw new BizException(ErrorCode.BIZ_ERROR, "请先填写诊断并保存病历");
        }
        int regUpdated = registrationMapper.update(null, Wrappers.<Registration>lambdaUpdate()
                .eq(Registration::getId, regId).eq(Registration::getVisitStatus, 2)
                .set(Registration::getVisitStatus, 4));
        if (regUpdated == 0) throw new BizException(ErrorCode.BIZ_ERROR, "挂号状态已变化，请刷新后重试");
        record.setStatus(2); record.setSignedTime(LocalDateTime.now()); mapper.updateById(record);
        auditLogService.record("RECORD", "COMPLETE", "MEDICAL_RECORD", record.getId(),
                "REG-" + regId, user.getId(), "医生仅完成就诊未开药", "草稿", "已完成");
    }

    public MedicalRecordVO current(Long regId, LoginUser user) {
        Registration reg = requireReg(regId); ensureDoctor(reg, user); return toVO(byReg(regId));
    }

    public List<MedicalRecordVO> recentForPatient(Long patientId, LoginUser user) {
        if (!"patient".equals(user.getRoleCode())) throw new BizException(ErrorCode.FORBIDDEN, "仅患者本人可查看");
        Patient patient = patientMapper.selectOne(Wrappers.<Patient>lambdaQuery()
                .eq(Patient::getUserId, user.getId()).last("LIMIT 1"));
        if (patient == null || !patient.getId().equals(patientId)) throw new BizException(ErrorCode.FORBIDDEN, "无权查看他人病历");
        return mapper.selectList(Wrappers.<MedicalRecord>lambdaQuery().eq(MedicalRecord::getPatientId, patientId)
                .eq(MedicalRecord::getStatus, 2).orderByDesc(MedicalRecord::getSignedTime).last("LIMIT 5")).stream().map(this::toVO).toList();
    }

    public List<MedicalRecordVO> recentForDoctor(Long patientId, LoginUser user) {
        if (!"doctor".equals(user.getRoleCode()) && !"admin".equals(user.getRoleCode())) {
            throw new BizException(ErrorCode.FORBIDDEN, "无权查看病历");
        }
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
        r.setDiagnosis(d.diagnosis()); r.setDiagnosisCode(d.diagnosisCode()); r.setAdvice(d.advice()); r.setStatus(1);
        if (r.getPatientId() == null) { Registration reg = requireReg(d.regId()); r.setPatientId(reg.getPatientId()); r.setDoctorId(reg.getDoctorId()); }
    }
    private Registration requireReg(Long id) { Registration r = registrationMapper.selectById(id); if (r == null) throw new BizException(ErrorCode.NOT_FOUND, "挂号不存在"); return r; }
    private void ensureDoctor(Registration reg, LoginUser user) {
        if ("admin".equals(user.getRoleCode())) return;
        Employee employee = employeeMapper.selectOne(Wrappers.<Employee>lambdaQuery().eq(Employee::getUserId, user.getId()).last("LIMIT 1"));
        if (employee == null || !employee.getId().equals(reg.getDoctorId())) throw new BizException(ErrorCode.FORBIDDEN, "无权操作该患者的接诊记录");
    }
    private MedicalRecord byReg(Long regId) { return mapper.selectOne(Wrappers.<MedicalRecord>lambdaQuery().eq(MedicalRecord::getRegId, regId).last("LIMIT 1")); }
    private MedicalRecordVO toVO(MedicalRecord r) { return r == null ? null : new MedicalRecordVO(r.getId(), r.getRegId(), r.getPatientId(), r.getDoctorId(), r.getChiefComplaint(), r.getPresentIllness(), r.getPastHistory(), r.getAllergySnapshot(), r.getPhysicalExam(), r.getTemperature(), r.getSystolicBp(), r.getDiastolicBp(), r.getPulse(), r.getRespiratoryRate(), r.getHeight(), r.getWeight(), r.getDiagnosis(), r.getDiagnosisCode(), r.getAdvice(), r.getStatus(), r.getSignedTime(), r.getCreateTime()); }
}
