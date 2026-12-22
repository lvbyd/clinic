package com.clinic;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.clinic.common.BizException;
import com.clinic.module.audit.entity.OperationAuditLog;
import com.clinic.module.audit.mapper.OperationAuditLogMapper;
import com.clinic.module.basic.entity.Employee;
import com.clinic.module.basic.entity.Patient;
import com.clinic.module.basic.mapper.EmployeeMapper;
import com.clinic.module.basic.mapper.PatientMapper;
import com.clinic.module.charge.service.ChargeService;
import com.clinic.module.charge.entity.Charge;
import com.clinic.module.charge.mapper.ChargeMapper;
import com.clinic.module.clinic.dto.ArrangeFollowUpDTO;
import com.clinic.module.clinic.dto.CompleteVisitDTO;
import com.clinic.module.clinic.dto.PrescriptionDTO;
import com.clinic.module.charge.dto.CollectDTO;
import com.clinic.module.clinic.entity.Prescription;
import com.clinic.module.clinic.entity.VisitCompletionLog;
import com.clinic.module.clinic.mapper.PrescriptionMapper;
import com.clinic.module.clinic.mapper.VisitCompletionLogMapper;
import com.clinic.module.clinic.service.ClinicService;
import com.clinic.module.clinic.service.FollowUpService;
import com.clinic.module.clinic.service.ReportReminderService;
import com.clinic.module.exam.dto.CreateExamOrderDTO;
import com.clinic.module.exam.dto.RecordExamItemDTO;
import com.clinic.module.exam.entity.ExamItem;
import com.clinic.module.exam.entity.ExamOrder;
import com.clinic.module.exam.mapper.ExamItemMapper;
import com.clinic.module.exam.mapper.ExamOrderMapper;
import com.clinic.module.exam.service.ExamService;
import com.clinic.module.patient.service.PatientPortalService;
import com.clinic.module.record.dto.MedicalRecordDTO;
import com.clinic.module.record.mapper.MedicalRecordMapper;
import com.clinic.module.record.service.MedicalRecordService;
import com.clinic.module.record.service.MedicalRecordArchiveService;
import com.clinic.module.registration.entity.Registration;
import com.clinic.module.registration.mapper.RegistrationMapper;
import com.clinic.module.registration.service.RegistrationLifecycleService;
import com.clinic.module.schedule.entity.Schedule;
import com.clinic.module.schedule.mapper.ScheduleMapper;
import com.clinic.security.LoginUser;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Transactional
class VisitDecouplingIntegrationTest {
    @Autowired RegistrationMapper registrationMapper;
    @Autowired ScheduleMapper scheduleMapper;
    @Autowired EmployeeMapper employeeMapper;
    @Autowired PatientMapper patientMapper;
    @Autowired ExamItemMapper examItemMapper;
    @Autowired ExamOrderMapper examOrderMapper;
    @Autowired PrescriptionMapper prescriptionMapper;
    @Autowired MedicalRecordMapper recordMapper;
    @Autowired MedicalRecordArchiveService archiveService;
    @Autowired VisitCompletionLogMapper completionLogMapper;
    @Autowired OperationAuditLogMapper auditMapper;
    @Autowired ExamService examService;
    @Autowired ClinicService clinicService;
    @Autowired MedicalRecordService recordService;
    @Autowired FollowUpService followUpService;
    @Autowired ReportReminderService reminderService;
    @Autowired PatientPortalService portalService;
    @Autowired ChargeService chargeService;
    @Autowired ChargeMapper chargeMapper;
    @Autowired JdbcTemplate jdbc;

    @Test
    void sameVisitAcceptsArbitraryOrderAndMultipleExamsAndPrescriptions() {
        Visit visit = visit(1L, 2);
        LoginUser doctor = doctorOf(visit.registration());
        MedicalRecordDTO draft = draft(visit.regId(), "支气管炎");
        recordService.saveDraft(draft, doctor);

        var firstExam = examService.create(examDto(visit.regId()), doctor);
        Long firstPrescription = clinicService.prescribe(prescription(visit.regId(), 1), doctor);
        var secondExam = examService.create(examDto(visit.regId()), doctor);
        Long secondPrescription = clinicService.prescribe(prescription(visit.regId(), 1), doctor);

        assertNotEquals(firstExam.order().getId(), secondExam.order().getId());
        assertNotEquals(firstPrescription, secondPrescription);
        assertEquals(2, registrationMapper.selectById(visit.regId()).getVisitStatus());
        assertEquals(1, recordMapper.selectById(recordService.current(visit.regId(), doctor).id()).getStatus());
        assertEquals(2, prescriptionMapper.selectCount(Wrappers.<Prescription>lambdaQuery()
                .eq(Prescription::getRegId, visit.regId())));
        assertEquals(2, examOrderMapper.selectCount(Wrappers.<ExamOrder>lambdaQuery()
                .eq(ExamOrder::getRegId, visit.regId())));
        assertTrue(auditMapper.selectCount(Wrappers.<OperationAuditLog>lambdaQuery()
                .eq(OperationAuditLog::getActionCode, "PRESCRIBE")
                .like(OperationAuditLog::getSummary, "挂号ID：" + visit.regId())) >= 2);
    }

    @Test
    void completionRequiresExplicitConfirmationsAndLeavesIndependentUnpaidStates() {
        Visit visit = visit(1L, 2);
        LoginUser doctor = doctorOf(visit.registration());
        recordService.saveDraft(draft(visit.regId(), "发热待查"), doctor);
        var exam = examService.create(examDto(visit.regId()), doctor);
        Long prescriptionId = clinicService.prescribe(prescription(visit.regId(), 1), doctor);

        var check = recordService.completionCheck(visit.regId(), doctor);
        assertFalse(check.diagnosisMissing());
        assertEquals(1, check.unreportedExams().size());
        assertEquals(2, check.unpaidCharges().size());
        assertThrows(BizException.class, () -> recordService.complete(
                visit.regId(), new CompleteVisitDTO(false, false), doctor));

        recordService.complete(visit.regId(), new CompleteVisitDTO(true, true), doctor);
        assertEquals(4, registrationMapper.selectById(visit.regId()).getVisitStatus());
        assertEquals(1, prescriptionMapper.selectById(prescriptionId).getStatus());
        assertEquals(1, examOrderMapper.selectById(exam.order().getId()).getStatus());
        VisitCompletionLog log = completionLogMapper.selectOne(Wrappers.<VisitCompletionLog>lambdaQuery()
                .eq(VisitCompletionLog::getRegId, visit.regId()));
        assertNotNull(log);
        assertEquals(1, log.getAcknowledgedUnreported());
        assertEquals(1, log.getAcknowledgedUnpaid());
        assertTrue(log.getUnpaidSnapshot().contains(prescriptionMapper.selectById(prescriptionId).getPresNo()));
        assertEquals(1, auditMapper.selectCount(Wrappers.<OperationAuditLog>lambdaQuery()
                .eq(OperationAuditLog::getActionCode, "COMPLETE_VISIT")
                .eq(OperationAuditLog::getBizId, visit.regId())));
    }

    @Test
    void reportAfterCompletionCreatesReminderWithoutReopeningVisit() {
        Visit visit = visit(1L, 2);
        LoginUser doctor = doctorOf(visit.registration());
        recordService.saveDraft(draft(visit.regId(), "肺炎复查"), doctor);
        var exam = examService.create(examDto(visit.regId()), doctor);
        recordService.complete(visit.regId(), new CompleteVisitDTO(true, true), doctor);
        assertEquals(4, registrationMapper.selectById(visit.regId()).getVisitStatus());

        LoginUser cashier = user(2L, "cashier", "cashier");
        examService.pay(exam.order().getId(), 2, "m16-pay-" + exam.order().getId(), cashier);
        LoginUser examiner = user(3L, "examiner", "examiner");
        try {
            Thread.sleep(1100);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
        examService.recordBatch(exam.order().getId(), exam.items().stream()
                .map(item -> new RecordExamItemDTO(item.getItemId(), "正常", item.getUnit(), null, "未见异常"))
                .toList(), examiner);

        assertEquals(4, registrationMapper.selectById(visit.regId()).getVisitStatus());
        assertTrue(reminderService.list(doctor).stream()
                .anyMatch(row -> row.examOrderId().equals(exam.order().getId())));
        clinicService.visit(visit.regId(), doctor);
        assertTrue(reminderService.list(doctor).stream()
                .anyMatch(row -> row.examOrderId().equals(exam.order().getId())));
        Long recordId = recordService.current(visit.regId(), doctor).id();
        archiveService.detail(recordId, doctor);
        assertFalse(reminderService.list(doctor).stream()
                .anyMatch(row -> row.examOrderId().equals(exam.order().getId())));
        assertEquals(4, registrationMapper.selectById(visit.regId()).getVisitStatus());
    }

    @Test
    void doctorCanArrangeOnlyOneFollowUpAndScheduleIsOccupiedOnce() {
        Visit visit = visit(1L, 4);
        LoginUser doctor = doctorOf(visit.registration());
        Schedule target = schedule(visit.registration().getDoctorId(), 6, 4);
        int remainBefore = scheduleMapper.selectById(target.getId()).getRemainNum();

        var options = followUpService.options(visit.regId(), doctor);
        assertTrue(options.slots().stream().anyMatch(slot -> slot.scheduleId().equals(target.getId())
                && slot.available()));
        var first = followUpService.arrange(visit.regId(), new ArrangeFollowUpDTO(target.getId(), "查看报告"), doctor);
        var duplicate = followUpService.arrange(visit.regId(), new ArrangeFollowUpDTO(target.getId(), "重复点击"), doctor);

        assertEquals(first.regId(), duplicate.regId());
        assertTrue(duplicate.alreadyExisted());
        assertEquals(remainBefore - 1, scheduleMapper.selectById(target.getId()).getRemainNum());
        assertEquals(1, registrationMapper.selectCount(Wrappers.<Registration>lambdaQuery()
                .eq(Registration::getFollowUpOfRegId, visit.regId())));
        Registration created = registrationMapper.selectById(first.regId());
        assertEquals(7, created.getSource());
        assertEquals(1, created.getVisitStatus());
        assertEquals("查看报告", created.getFollowUpReason());
        assertEquals(1, auditMapper.selectCount(Wrappers.<OperationAuditLog>lambdaQuery()
                .eq(OperationAuditLog::getActionCode, "ARRANGE_FOLLOW_UP")
                .eq(OperationAuditLog::getBizId, created.getId())));
        assertEquals(1, jdbc.queryForObject(
                "SELECT COUNT(*) FROM notification WHERE type='FOLLOW_UP' AND business_id=?",
                Integer.class, created.getId()));
    }

    @Test
    void cancelledFollowUpReleasesUniqueSlotAndInvalidOriginalIsRejected() {
        Visit visit = visit(1L, 4);
        LoginUser doctor = doctorOf(visit.registration());
        Schedule firstSchedule = schedule(visit.registration().getDoctorId(), 6, 4);
        Schedule secondSchedule = schedule(visit.registration().getDoctorId(), 8, 4);
        var first = followUpService.arrange(visit.regId(),
                new ArrangeFollowUpDTO(firstSchedule.getId(), "首次复诊"), doctor);
        registrationMapper.update(null, Wrappers.<Registration>lambdaUpdate()
                .eq(Registration::getId, first.regId())
                .set(Registration::getVisitStatus, 5)
                .set(Registration::getActiveFlag, null));

        var replacement = followUpService.arrange(visit.regId(),
                new ArrangeFollowUpDTO(secondSchedule.getId(), "退号后重新安排"), doctor);
        assertNotEquals(first.regId(), replacement.regId());
        assertFalse(replacement.alreadyExisted());
        assertEquals("退号后重新安排", registrationMapper.selectById(replacement.regId()).getFollowUpReason());

        Visit waiting = visit(1L, 1);
        assertThrows(BizException.class, () -> followUpService.arrange(waiting.regId(),
                new ArrangeFollowUpDTO(secondSchedule.getId(), "待接诊不可安排"),
                doctorOf(waiting.registration())));
    }

    @Test
    void prescriptionAndExamLookupsEnforcePatientDoctorExaminerAndAdminBoundaries() {
        Visit ownVisit = visit(1L, 2);
        LoginUser doctor = doctorOf(ownVisit.registration());
        Long prescriptionId = clinicService.prescribe(prescription(ownVisit.regId(), 1), doctor);
        var createdExam = examService.create(examDto(ownVisit.regId()), doctor);
        Patient ownerPatient = patientMapper.selectById(1L);
        LoginUser owner = user(ownerPatient.getUserId(), "owner", "patient");
        LoginUser otherPatient = user(998_877L, "other-patient", "patient");
        Employee unrelatedEmployee = new Employee();
        unrelatedEmployee.setEmpNo("TEST-DOC-" + System.nanoTime());
        unrelatedEmployee.setName("无关科室医生");
        unrelatedEmployee.setEmpType(1);
        unrelatedEmployee.setDeptId(999_999L);
        unrelatedEmployee.setUserId(998_855L);
        unrelatedEmployee.setStatus(1);
        employeeMapper.insert(unrelatedEmployee);
        LoginUser unrelatedDoctor = user(998_855L, "other-doctor", "doctor");
        LoginUser admin = user(1L, "admin", "admin");
        Employee sameDeptExaminer = new Employee();
        sameDeptExaminer.setEmpNo("TEST-EX-OK-" + System.nanoTime());
        sameDeptExaminer.setName("本科室检验师");
        sameDeptExaminer.setEmpType(4);
        sameDeptExaminer.setDeptId(examItemMapper.selectById(createdExam.items().get(0).getItemId()).getDeptId());
        sameDeptExaminer.setUserId(998_844L);
        sameDeptExaminer.setStatus(1);
        employeeMapper.insert(sameDeptExaminer);
        LoginUser examiner = user(998_844L, "examiner", "examiner");
        assertNotNull(clinicService.prescription(prescriptionId, owner));
        assertNotNull(clinicService.prescription(prescriptionId, doctor));
        assertNotNull(clinicService.prescription(prescriptionId, admin));
        assertThrows(BizException.class, () -> clinicService.prescription(prescriptionId, otherPatient));
        assertThrows(BizException.class, () -> clinicService.prescription(prescriptionId, unrelatedDoctor));
        assertThrows(BizException.class, () -> clinicService.prescription(prescriptionId, examiner));

        assertTrue(examService.byRegistration(ownVisit.regId(), owner).stream()
                .anyMatch(row -> row.order().getId().equals(createdExam.order().getId())));
        assertTrue(examService.byRegistration(ownVisit.regId(), doctor).stream()
                .anyMatch(row -> row.order().getId().equals(createdExam.order().getId())));
        assertTrue(examService.byRegistration(ownVisit.regId(), admin).stream()
                .anyMatch(row -> row.order().getId().equals(createdExam.order().getId())));
        assertTrue(examService.byRegistration(ownVisit.regId(), examiner).stream()
                .anyMatch(row -> row.order().getId().equals(createdExam.order().getId())));
        assertThrows(BizException.class, () -> examService.byRegistration(ownVisit.regId(), otherPatient));
        assertThrows(BizException.class, () -> examService.byRegistration(ownVisit.regId(), unrelatedDoctor));

        Employee otherDeptExaminer = new Employee();
        otherDeptExaminer.setEmpNo("TEST-EX-" + System.nanoTime());
        otherDeptExaminer.setName("其他科室检验师");
        otherDeptExaminer.setEmpType(1);
        otherDeptExaminer.setDeptId(1L);
        otherDeptExaminer.setUserId(998_866L);
        otherDeptExaminer.setStatus(1);
        employeeMapper.insert(otherDeptExaminer);
        assertThrows(BizException.class, () -> examService.byRegistration(ownVisit.regId(),
                user(998_866L, "other-examiner", "examiner")));

        Visit otherVisit = visit(2L, 2);
        LoginUser otherDoctor = doctorOf(otherVisit.registration());
        Long otherPrescription = clinicService.prescribe(prescription(otherVisit.regId(), 1), otherDoctor);
        assertThrows(BizException.class, () -> clinicService.prescription(otherPrescription, owner));
    }

    @Test
    void unifiedPendingAmountsAddBothExamsAndMultiplePrescriptionsOnce() {
        Patient patient = patientMapper.selectOne(Wrappers.<Patient>lambdaQuery()
                .isNotNull(Patient::getUserId).last("LIMIT 1"));
        assertNotNull(patient);
        LoginUser owner = user(patient.getUserId(), patient.getPhone(), "patient");
        Visit visit = visit(patient.getId(), 2);
        LoginUser doctor = doctorOf(visit.registration());
        var before = portalService.summary(owner).pendingChargeAmount();

        ExamItem examItem = examItemMapper.selectOne(Wrappers.<ExamItem>lambdaQuery()
                .eq(ExamItem::getStatus, 1).last("LIMIT 1"));
        var exam1 = examService.create(new CreateExamOrderDTO(visit.regId(), null, List.of(examItem.getId())), doctor);
        var exam2 = examService.create(new CreateExamOrderDTO(visit.regId(), null, List.of(examItem.getId())), doctor);
        Long pres1 = clinicService.prescribe(prescription(visit.regId(), 1), doctor);
        Long pres2 = clinicService.prescribe(prescription(visit.regId(), 1), doctor);
        BigDecimal added = exam1.order().getTotalAmount().add(exam2.order().getTotalAmount())
                .add(prescriptionMapper.selectById(pres1).getTotalAmount())
                .add(prescriptionMapper.selectById(pres2).getTotalAmount());

        assertEquals(0, added.compareTo(portalService.summary(owner).pendingChargeAmount().subtract(before)));
    }

    @Test
    void prescriptionAmountUsesOnePricingRuleInPreviewPendingAndCharge() {
        Patient patient = patientMapper.selectOne(Wrappers.<Patient>lambdaQuery()
                .isNotNull(Patient::getUserId).last("LIMIT 1"));
        LoginUser owner = user(patient.getUserId(), patient.getPhone(), "patient");
        Visit visit = visit(patient.getId(), 2);
        LoginUser doctor = doctorOf(visit.registration());
        Long medicineId = 1L;
        BigDecimal unitPrice = jdbc.queryForObject(
                "SELECT price FROM medicine WHERE id=?", BigDecimal.class, medicineId);
        PrescriptionDTO dto = new PrescriptionDTO(visit.regId(), "诊断", "按医嘱", List.of(
                new PrescriptionDTO.PrescriptionItemDTO(medicineId, 2, "口服", "tid", 7)));

        Long presId = clinicService.prescribe(dto, doctor);
        BigDecimal expected = unitPrice.multiply(BigDecimal.valueOf(2));

        var doctorPrescription = clinicService.visit(visit.regId(), doctor).prescriptions().stream()
                .filter(item -> item.id().equals(presId)).findFirst().orElseThrow();
        assertEquals(0, expected.compareTo(doctorPrescription.totalAmount()));
        assertEquals(0, expected.compareTo(prescriptionMapper.selectById(presId).getTotalAmount()));
        var pending = portalService.pendingUnified(owner, 1, 500, "desc").getRecords().stream()
                .filter(item -> presId.equals(item.presId())).findFirst().orElseThrow();
        assertEquals(0, expected.compareTo(pending.presAmount()));
        assertEquals(0, expected.compareTo(pending.totalAmount()));

        Long chargeId = chargeService.collect(new CollectDTO(presId, 2), owner);
        Charge charge = chargeMapper.selectById(chargeId);
        assertEquals(0, expected.compareTo(charge.getPresAmount()));
        assertEquals(0, expected.compareTo(charge.getAmount()));
        assertEquals(0, BigDecimal.ZERO.compareTo(charge.getRegFee()));
    }

    @Test
    void dictionaryResultUnitWinsAndCompletedVisitRejectsNewDocuments() {
        Visit visit = visit(1L, 2);
        LoginUser doctor = doctorOf(visit.registration());
        recordService.saveDraft(draft(visit.regId(), "血常规复查"), doctor);
        ExamItem cbc = examItemMapper.selectOne(Wrappers.<ExamItem>lambdaQuery()
                .eq(ExamItem::getItemCode, "LAB-CBC").last("LIMIT 1"));
        assertNotNull(cbc);
        var created = examService.create(new CreateExamOrderDTO(
                visit.regId(), null, List.of(cbc.getId())), doctor);
        assertEquals("次", created.items().get(0).getUnit());
        assertEquals("×10^9/L", created.items().get(0).getResultUnit());
        examService.pay(created.order().getId(), 2, "test-exam-pay:" + created.order().getId(), doctor);
        examService.recordBatch(created.order().getId(), List.of(new RecordExamItemDTO(
                cbc.getId(), "5.8", "次", 0, "未见异常")), doctor);
        assertEquals("×10^9/L", jdbc.queryForObject(
                "SELECT result_unit FROM exam_order_item WHERE order_id=? AND item_id=?",
                String.class, created.order().getId(), cbc.getId()));

        recordService.complete(visit.regId(), new CompleteVisitDTO(true, true), doctor);
        assertEquals(4, registrationMapper.selectById(visit.regId()).getVisitStatus());
        assertThrows(BizException.class, () ->
                clinicService.prescribe(prescription(visit.regId(), 1), doctor));
        assertThrows(BizException.class, () ->
                examService.create(examDto(visit.regId()), doctor));
        assertThrows(BizException.class, () ->
                recordService.saveDraft(draft(visit.regId(), "完成后修改"), doctor));
    }

    @Test
    void legacyStatus3And8AreReadableAndRemainOperableWithoutLosingDocuments() {
        for (int legacyStatus : List.of(3, 8)) {
            Visit visit = visit(1L, 2);
            LoginUser doctor = doctorOf(visit.registration());
            recordService.saveDraft(draft(visit.regId(), "历史状态"), doctor);
            var exam = examService.create(examDto(visit.regId()), doctor);
            Long prescriptionId = clinicService.prescribe(prescription(visit.regId(), 1), doctor);
            registrationMapper.update(null, Wrappers.<Registration>lambdaUpdate()
                    .eq(Registration::getId, visit.regId()).set(Registration::getVisitStatus, legacyStatus));

            var detail = clinicService.visit(visit.regId(), doctor);
            assertEquals(2, detail.registration().visitStatus());
            assertTrue(detail.prescriptions().stream().anyMatch(row -> row.id().equals(prescriptionId)));
            assertTrue(examService.byRegistration(visit.regId(), doctor).stream()
                    .anyMatch(row -> row.order().getId().equals(exam.order().getId())));
            assertEquals(1, detail.medicalRecord().status());
        }
    }

    @Test
    void unmatchedDoctorOrAdminCannotTreatButCanRead() {
        Visit visit = visit(1L, 2);
        LoginUser outsider = user(999999L, "outsider", "admin");
        assertDoesNotThrow(() -> clinicService.visit(visit.regId(), outsider));
        assertThrows(BizException.class, () -> clinicService.prescribe(prescription(visit.regId(), 1), outsider));
        assertThrows(BizException.class, () -> recordService.complete(
                visit.regId(), new CompleteVisitDTO(true, true), outsider));
        assertThrows(BizException.class, () -> followUpService.arrange(
                visit.regId(), new ArrangeFollowUpDTO(schedule(visit.registration().getDoctorId(), 5, 1).getId(), null),
                outsider));
    }

    private Visit visit(Long patientId, int status) {
        Schedule schedule = schedule(1L, Math.abs((int) (System.nanoTime() % 30)) + 8, 5);
        Registration reg = new Registration();
        reg.setRegNo("T-M16-" + System.nanoTime());
        reg.setPatientId(patientId);
        reg.setDoctorId(schedule.getDoctorId());
        reg.setDeptId(schedule.getDeptId());
        reg.setScheduleId(schedule.getId());
        reg.setRegFee(schedule.getRegFee());
        reg.setSource(1);
        reg.setVisitStatus(status);
        reg.setActiveFlag(1);
        reg.setRegTime(LocalDateTime.now());
        if (status != 1) {
            reg.setValidUntil(RegistrationLifecycleService.validUntil(schedule.getWorkDate()));
        }
        registrationMapper.insert(reg);
        chargeService.createRegistrationCharge(reg);
        if (status != 1) {
            jdbc.update("""
                    UPDATE charge SET pay_status=2,pay_time=NOW()
                    WHERE reg_id=? AND pres_id IS NULL AND exam_order_id IS NULL
                    """, reg.getId());
        }
        return new Visit(reg);
    }

    private Schedule schedule(Long doctorId, int dayOffset, int total) {
        Employee doctor = employeeMapper.selectById(doctorId);
        Schedule schedule = new Schedule();
        schedule.setDoctorId(doctorId);
        schedule.setDeptId(doctor.getDeptId());
        schedule.setWorkDate(LocalDate.now().plusDays(dayOffset));
        schedule.setTimeSlot("M" + String.format("%05d", Math.abs(System.nanoTime() % 100000L)));
        schedule.setTotalNum(total);
        schedule.setRemainNum(total);
        schedule.setRegFee(BigDecimal.TEN);
        schedule.setVersion(0);
        schedule.setStatus(1);
        scheduleMapper.insert(schedule);
        return schedule;
    }

    private LoginUser doctorOf(Registration registration) {
        Employee doctor = employeeMapper.selectById(registration.getDoctorId());
        return user(doctor.getUserId(), "doctor", "doctor");
    }

    private CreateExamOrderDTO examDto(Long regId) {
        ExamItem item = examItemMapper.selectOne(Wrappers.<ExamItem>lambdaQuery()
                .eq(ExamItem::getStatus, 1).last("LIMIT 1"));
        return new CreateExamOrderDTO(regId, null, List.of(item.getId()));
    }

    private MedicalRecordDTO draft(Long regId, String diagnosis) {
        return new MedicalRecordDTO(regId, "复诊", null, null, null, null,
                null, null, null, null, null, null, null, diagnosis, null, "按医嘱");
    }

    private PrescriptionDTO prescription(Long regId, int quantity) {
        return new PrescriptionDTO(regId, "诊断", "按医嘱", List.of(
                new PrescriptionDTO.PrescriptionItemDTO(1L, quantity, "口服", "bid", 3)));
    }

    private LoginUser user(Long id, String username, String role) {
        return new LoginUser(id, username, username, role,
                List.of(new SimpleGrantedAuthority("ROLE_" + role)));
    }

    private record Visit(Registration registration) {
        Long regId() { return registration.getId(); }
    }
}
