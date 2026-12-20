package com.clinic.module.clinic.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.clinic.module.basic.entity.Patient;
import com.clinic.module.basic.mapper.PatientMapper;
import com.clinic.module.clinic.dto.ReportReminderVO;
import com.clinic.module.clinic.support.VisitDoctorGuard;
import com.clinic.module.clinic.support.VisitStatuses;
import com.clinic.module.exam.entity.ExamOrder;
import com.clinic.module.exam.mapper.ExamOrderMapper;
import com.clinic.module.registration.entity.Registration;
import com.clinic.module.registration.mapper.RegistrationMapper;
import com.clinic.module.record.entity.MedicalRecord;
import com.clinic.module.record.mapper.MedicalRecordMapper;
import com.clinic.security.LoginUser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class ReportReminderService {
    private final RegistrationMapper registrationMapper;
    private final ExamOrderMapper examOrderMapper;
    private final PatientMapper patientMapper;
    private final VisitDoctorGuard doctorGuard;
    private final MedicalRecordMapper recordMapper;

    public ReportReminderService(RegistrationMapper registrationMapper, ExamOrderMapper examOrderMapper,
                                 PatientMapper patientMapper, VisitDoctorGuard doctorGuard,
                                 MedicalRecordMapper recordMapper) {
        this.registrationMapper = registrationMapper;
        this.examOrderMapper = examOrderMapper;
        this.patientMapper = patientMapper;
        this.doctorGuard = doctorGuard;
        this.recordMapper = recordMapper;
    }

    public List<ReportReminderVO> list(LoginUser user) {
        Long doctorId = doctorGuard.employeeIdOf(user);
        if (doctorId == null) {
            return List.of();
        }
        List<Registration> completed = registrationMapper.selectList(Wrappers.<Registration>lambdaQuery()
                .eq(Registration::getDoctorId, doctorId)
                .eq(Registration::getVisitStatus, VisitStatuses.COMPLETED)
                .isNotNull(Registration::getCompletedTime)
                .orderByDesc(Registration::getCompletedTime));
        if (completed.isEmpty()) {
            return List.of();
        }
        Map<Long, Registration> regs = completed.stream()
                .collect(Collectors.toMap(Registration::getId, Function.identity()));
        List<ExamOrder> orders = examOrderMapper.selectList(Wrappers.<ExamOrder>lambdaQuery()
                .in(ExamOrder::getRegId, regs.keySet())
                .eq(ExamOrder::getStatus, 4)
                .isNull(ExamOrder::getDoctorReviewedTime)
                .orderByDesc(ExamOrder::getReportedTime));
        if (orders.isEmpty()) {
            return List.of();
        }
        orders = orders.stream().filter(order -> {
            Registration reg = regs.get(order.getRegId());
            return reg != null && reg.getCompletedTime() != null && order.getReportedTime() != null
                    && order.getReportedTime().isAfter(reg.getCompletedTime());
        }).toList();
        if (orders.isEmpty()) {
            return List.of();
        }
        Map<Long, MedicalRecord> records = recordMapper.selectList(Wrappers.<MedicalRecord>lambdaQuery()
                        .in(MedicalRecord::getRegId, orders.stream().map(ExamOrder::getRegId).distinct().toList())
                        .eq(MedicalRecord::getStatus, 2))
                .stream().collect(Collectors.toMap(MedicalRecord::getRegId, Function.identity(), (a, b) -> a));
        Map<Long, Patient> patients = patientMapper.selectBatchIds(completed.stream()
                        .map(Registration::getPatientId).distinct().toList()).stream()
                .collect(Collectors.toMap(Patient::getId, Function.identity()));
        return orders.stream().map(order -> {
            Registration reg = regs.get(order.getRegId());
            Patient patient = patients.get(reg.getPatientId());
            MedicalRecord record = records.get(reg.getId());
            return new ReportReminderVO(reg.getId(), reg.getRegNo(), record == null ? null : record.getId(), reg.getPatientId(),
                    patient == null ? null : patient.getName(), order.getId(), order.getOrderNo(),
                    order.getReportedTime());
        }).toList();
    }

    @Transactional
    public void markReviewedForOwner(Registration registration, LoginUser user) {
        if (!Integer.valueOf(VisitStatuses.COMPLETED).equals(registration.getVisitStatus())
                || !doctorGuard.isAssignedDoctor(registration, user)) {
            return;
        }
        examOrderMapper.update(null, Wrappers.<ExamOrder>lambdaUpdate()
                .eq(ExamOrder::getRegId, registration.getId())
                .eq(ExamOrder::getStatus, 4)
                .isNull(ExamOrder::getDoctorReviewedTime)
                .set(ExamOrder::getDoctorReviewedTime, LocalDateTime.now())
                .set(ExamOrder::getDoctorReviewedBy, registration.getDoctorId()));
    }
}
