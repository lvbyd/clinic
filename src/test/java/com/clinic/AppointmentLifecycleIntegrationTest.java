package com.clinic;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.clinic.common.BizException;
import com.clinic.module.audit.entity.OperationAuditLog;
import com.clinic.module.audit.mapper.OperationAuditLogMapper;
import com.clinic.module.basic.entity.Employee;
import com.clinic.module.basic.entity.Patient;
import com.clinic.module.basic.mapper.EmployeeMapper;
import com.clinic.module.basic.mapper.PatientMapper;
import com.clinic.module.charge.dto.RegistrationChargeVO;
import com.clinic.module.charge.entity.Charge;
import com.clinic.module.charge.mapper.ChargeMapper;
import com.clinic.module.charge.service.ChargeService;
import com.clinic.module.clinic.dto.QueueVO;
import com.clinic.module.clinic.service.ClinicQueueService;
import com.clinic.module.clinic.service.ClinicService;
import com.clinic.module.clinic.service.FollowUpService;
import com.clinic.module.clinic.dto.ArrangeFollowUpDTO;
import com.clinic.module.clinic.dto.PrescriptionDTO;
import com.clinic.module.exam.dto.RecordExamItemDTO;
import com.clinic.module.exam.service.ExamService;
import com.clinic.module.patient.service.PatientExperienceService;
import com.clinic.module.patient.service.PatientPortalService;
import com.clinic.module.record.dto.MedicalRecordDTO;
import com.clinic.module.record.service.MedicalRecordService;
import com.clinic.module.pharmacy.service.PharmacyService;
import com.clinic.module.registration.entity.Registration;
import com.clinic.module.registration.mapper.RegistrationMapper;
import com.clinic.module.registration.service.RegistrationLifecycleService;
import com.clinic.module.registration.service.RegistrationService;
import com.clinic.module.schedule.entity.Schedule;
import com.clinic.module.schedule.mapper.ScheduleMapper;
import com.clinic.module.schedule.dto.ScheduleDTO;
import com.clinic.module.schedule.service.ScheduleService;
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
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Transactional
class AppointmentLifecycleIntegrationTest {
    private static final AtomicLong SEQ = new AtomicLong(System.nanoTime() & 0x0fff_ffffL);

    @Autowired RegistrationMapper registrationMapper;
    @Autowired ScheduleMapper scheduleMapper;
    @Autowired PatientMapper patientMapper;
    @Autowired EmployeeMapper employeeMapper;
    @Autowired ChargeMapper chargeMapper;
    @Autowired ChargeService chargeService;
    @Autowired RegistrationLifecycleService lifecycle;
    @Autowired PatientExperienceService experienceService;
    @Autowired PatientPortalService portalService;
    @Autowired ClinicService clinicService;
    @Autowired ClinicQueueService queueService;
    @Autowired OperationAuditLogMapper auditMapper;
    @Autowired JdbcTemplate jdbc;
    @Autowired MedicalRecordService recordService;
    @Autowired ExamService examService;
    @Autowired FollowUpService followUpService;
    @Autowired RegistrationService registrationService;
    @Autowired PharmacyService pharmacyService;
    @Autowired ScheduleService scheduleService;

    @Test
    void checkinRejectsSourceDayBeforeAndExpiryUsesIndependentAuditedState() {
        Fixture fixture = fixture();
        Schedule futureSchedule = schedule(fixture.doctor(), LocalDate.now().plusDays(1), 3, 2);
        Registration future = registration(fixture.patient(), fixture.doctor(),
                futureSchedule, 1, true);
        payRegistrationCharge(future);

        BizException tooEarly = assertThrows(BizException.class,
                () -> experienceService.checkin(future.getId(), patientUser(fixture.patient())));
        assertTrue(tooEarly.getMessage().contains("尚未到号源日期，暂不能签到"));
        assertNull(registrationMapper.selectById(future.getId()).getCheckinTime());

        Schedule expiredSchedule = schedule(fixture.doctor(), LocalDate.now().minusDays(7), 5, 4);
        Registration expired = registration(fixture.patient(), fixture.doctor(),
                expiredSchedule, 1, true);
        payRegistrationCharge(expired);

        BizException denied = assertThrows(BizException.class,
                () -> experienceService.checkin(expired.getId(), patientUser(fixture.patient())));
        assertTrue(denied.getMessage().contains("挂号已过期，请重新挂号"));
        Registration stored = registrationMapper.selectById(expired.getId());
        assertEquals(7, stored.getVisitStatus());
        assertEquals("挂号已过期", stored.getCancelReason());
        assertNull(stored.getActiveFlag());
        assertEquals(5, scheduleMapper.selectById(expiredSchedule.getId()).getRemainNum());
        assertEquals(3, chargeMapper.selectById(registrationChargeId(expired)).getPayStatus());
        assertTrue(auditMapper.selectCount(Wrappers.<OperationAuditLog>lambdaQuery()
                .eq(OperationAuditLog::getActionCode, "EXPIRE")
                .eq(OperationAuditLog::getBizId, expired.getId())) == 1);
    }

    @Test
    void noShowReminderIsPermanentIdempotentAndOnlyAssignedDoctorCanSupplement() {
        Fixture fixture = fixture();
        Employee otherDoctor = doctor(fixture.doctor().getDeptId());
        Schedule missedSchedule = schedule(fixture.doctor(), LocalDate.now().minusDays(1), 4, 3);
        Registration missed = registration(fixture.patient(), fixture.doctor(),
                missedSchedule, 1, true);

        lifecycle.touch();
        lifecycle.touch();
        LoginUser ownDoctor = user(fixture.doctor().getUserId(), "m21-own-doctor", "doctor");
        assertEquals(0, jdbc.queryForObject("""
                SELECT COUNT(*) FROM notification
                WHERE patient_id=? AND dedupe_key=CONCAT('NO_SHOW_REMIND:',?)
                """, Integer.class, fixture.patient().getId(), missed.getId()));
        assertFalse(queueService.page(1, 20, "no_show", null, null, ownDoctor)
                .getRecords().stream().anyMatch(row -> row.regId().equals(missed.getId())));
        BizException unpaid = assertThrows(BizException.class,
                () -> clinicService.supplementStart(missed.getId(), ownDoctor));
        assertTrue(unpaid.getMessage().contains("请先缴纳挂号费"), unpaid.getMessage());

        payRegistrationCharge(missed);
        lifecycle.touch();
        lifecycle.touch();
        Integer notices = jdbc.queryForObject("""
                SELECT COUNT(*) FROM notification
                WHERE patient_id=? AND type='VISIT_REMIND'
                  AND dedupe_key=CONCAT('NO_SHOW_REMIND:',?)
                """, Integer.class, fixture.patient().getId(), missed.getId());
        assertEquals(1, notices);
        String content = jdbc.queryForObject("""
                SELECT content FROM notification WHERE dedupe_key=CONCAT('NO_SHOW_REMIND:',?)
                """, String.class, missed.getId());
        LocalDate missedDate = LocalDate.now().minusDays(1);
        LocalDate validDate = registrationMapper.selectById(missed.getId()).getValidUntil().toLocalDate();
        assertEquals("您 " + missedDate.getMonthValue() + " 月 " + missedDate.getDayOfMonth()
                + " 日的挂号未就诊，可在有效期内重新选择时间或直接到院就诊，有效期至 "
                + validDate.getMonthValue() + " 月 " + validDate.getDayOfMonth() + " 日", content);

        assertTrue(queueService.page(1, 20, "no_show", null, null, ownDoctor)
                .getRecords().stream().anyMatch(row -> row.regId().equals(missed.getId())));
        assertThrows(BizException.class, () -> clinicService.supplementStart(
                missed.getId(), user(otherDoctor.getUserId(), "m21-other-doctor", "doctor")));
        assertThrows(BizException.class, () -> clinicService.supplementStart(
                missed.getId(), user(0L, "m21-admin", "admin")));

        clinicService.supplementStart(missed.getId(), ownDoctor);
        clinicService.supplementStart(missed.getId(), ownDoctor);
        Registration treating = registrationMapper.selectById(missed.getId());
        assertEquals(2, treating.getVisitStatus());
        assertNotNull(treating.getCheckinTime());
        assertEquals(1, auditMapper.selectCount(Wrappers.<OperationAuditLog>lambdaQuery()
                .eq(OperationAuditLog::getActionCode, "SUPPLEMENT_START")
                .eq(OperationAuditLog::getBizId, missed.getId())));
        assertFalse(queueService.page(1, 20, "no_show", null, null, ownDoctor)
                .getRecords().stream().anyMatch(row -> row.regId().equals(missed.getId())));
        assertTrue(queueService.page(1, 20, "in_progress", null, null, ownDoctor)
                .getRecords().stream().anyMatch(row -> row.regId().equals(missed.getId())));
    }

    @Test
    void rescheduleReleasesOldSlotOccupiesNewSlotLimitsTwoAndNotifiesPatient() {
        Fixture fixture = fixture();
        Employee oldDoctor = doctor(fixture.doctor().getDeptId());
        Employee newDoctor = doctor(oldDoctor.getDeptId());
        Patient otherPatient = patient();
        Schedule originalSchedule = schedule(oldDoctor, LocalDate.now().minusDays(1), 3, 2);
        Registration original = registration(fixture.patient(), oldDoctor,
                originalSchedule, 1, true);
        payRegistrationCharge(original);
        Schedule firstTarget = schedule(newDoctor, LocalDate.now().plusDays(1), 3, 3);
        LoginUser owner = patientUser(fixture.patient());

        var moved = portalService.reschedule(original.getId(), firstTarget.getId(), owner);
        Registration first = registrationMapper.selectById(original.getId());
        assertEquals(newDoctor.getId(), first.getDoctorId());
        assertEquals(firstTarget.getId(), first.getScheduleId());
        assertEquals(1, first.getRescheduleCount());
        assertEquals(RegistrationLifecycleService.validUntil(firstTarget.getWorkDate()), first.getValidUntil());
        assertEquals(firstScheduleValid(first), moved.validUntil());
        assertEquals(3, scheduleMapper.selectById(originalSchedule.getId()).getRemainNum());
        assertEquals(2, scheduleMapper.selectById(firstTarget.getId()).getRemainNum());
        assertEquals(1, auditMapper.selectCount(Wrappers.<OperationAuditLog>lambdaQuery()
                .eq(OperationAuditLog::getActionCode, "RESCHEDULE")
                .eq(OperationAuditLog::getBizId, original.getId())));
        assertEquals(1, jdbc.queryForObject("""
                SELECT COUNT(*) FROM notification WHERE type='REG_RESCHEDULE'
                  AND business_id=? AND dedupe_key LIKE 'REG_RESCHEDULE:%:1'
                """, Integer.class, original.getId()));

        LoginUser stranger = patientUser(otherPatient);
        assertThrows(BizException.class, () -> portalService.reschedule(
                original.getId(), firstTarget.getId(), stranger));

        // 将第一次改期后的号源推进到过去，模拟再次爽约，验证第二次改期和上限。
        jdbc.update("UPDATE schedule SET work_date=? WHERE id=?",
                LocalDate.now().minusDays(2), firstTarget.getId());
        jdbc.update("UPDATE registration SET valid_until=? WHERE id=?",
                RegistrationLifecycleService.validUntil(LocalDate.now().minusDays(2)), original.getId());
        Schedule secondTarget = schedule(newDoctor, LocalDate.now().plusDays(2), 3, 3);
        portalService.reschedule(original.getId(), secondTarget.getId(), owner);
        assertEquals(2, registrationMapper.selectById(original.getId()).getRescheduleCount());

        jdbc.update("UPDATE schedule SET work_date=? WHERE id=?",
                LocalDate.now().minusDays(3), firstTarget.getId());
        jdbc.update("UPDATE schedule SET work_date=? WHERE id=?",
                LocalDate.now().minusDays(2), secondTarget.getId());
        jdbc.update("UPDATE registration SET valid_until=? WHERE id=?",
                RegistrationLifecycleService.validUntil(LocalDate.now().minusDays(2)), original.getId());
        Schedule thirdTarget = schedule(newDoctor, LocalDate.now().plusDays(3), 3, 3);
        BizException limit = assertThrows(BizException.class, () -> portalService.reschedule(
                original.getId(), thirdTarget.getId(), owner));
        assertTrue(limit.getMessage().contains("最多改期 2 次"));
    }

    @Test
    void completedQueueCarriesDiagnosisDocumentsAndReadyReportInOneScope() {
        Fixture fixture = fixture();
        Schedule work = schedule(fixture.doctor(), LocalDate.now().minusDays(1), 3, 2);
        Registration completed = registration(fixture.patient(), fixture.doctor(), work, 4, true);
        completed.setCompletedTime(LocalDateTime.now());
        registrationMapper.updateById(completed);
        jdbc.update("""
                INSERT INTO medical_record(reg_id,patient_id,doctor_id,diagnosis,status,signed_time,create_time,deleted)
                VALUES (?,?,?,'高血压复诊',2,NOW(),NOW(),0)
                """, completed.getId(), fixture.patient().getId(), fixture.doctor().getId());
        jdbc.update("""
                INSERT INTO exam_order(order_no,reg_id,patient_id,doctor_id,total_amount,status,
                    ordered_time,reported_time,create_time,deleted)
                VALUES (?,?,?,?,0,4,NOW(),NOW(),NOW(),0)
                """, unique("EO"), completed.getId(), fixture.patient().getId(), fixture.doctor().getId());
        jdbc.update("""
                INSERT INTO prescription(pres_no,reg_id,patient_id,doctor_id,diagnosis,total_amount,
                    status,create_time,deleted)
                VALUES (?,?,?,?,'高血压复诊',0,1,NOW(),0)
                """, unique("PR"), completed.getId(), fixture.patient().getId(), fixture.doctor().getId());

        LoginUser doctor = user(fixture.doctor().getUserId(), "m21-queue-doctor", "doctor");
        QueueVO row = queueService.page(1, 50, "completed", null, null, doctor)
                .getRecords().stream().filter(item -> item.regId().equals(completed.getId()))
                .findFirst().orElseThrow();
        assertEquals("高血压复诊", row.diagnosisSummary());
        assertEquals(1, row.examinationCount());
        assertEquals(1, row.prescriptionCount());
        assertEquals("READY", row.reportStatus());
        assertEquals(1, row.readyReportCount());
        assertFalse(row.canStart());
        assertTrue(queueService.summary(null, null, doctor).get("completed") >= 1L);
    }

    @Test
    void unpaidTimeoutCancelsReleasesSlotAndRejectsLatePayment() {
        Fixture fixture = fixture();
        Schedule schedule = schedule(fixture.doctor(), LocalDate.now(), 3, 2);
        Registration registration = registration(fixture.patient(), fixture.doctor(),
                schedule, 1, true);
        assertNull(registration.getValidUntil());
        assertNotNull(registration.getPaymentDeadline());
        jdbc.update("UPDATE registration SET payment_deadline=DATE_SUB(NOW(),INTERVAL 1 MINUTE) WHERE id=?",
                registration.getId());

        lifecycle.expirePaymentDue();
        Registration cancelled = registrationMapper.selectById(registration.getId());
        assertEquals(9, cancelled.getVisitStatus());
        assertNull(cancelled.getActiveFlag());
        assertNull(cancelled.getValidUntil());
        assertEquals("超时未缴费自动取消", cancelled.getCancelReason());
        assertEquals(3, scheduleMapper.selectById(schedule.getId()).getRemainNum());
        assertEquals(4, chargeMapper.selectById(registrationChargeId(registration)).getPayStatus());
        LoginUser doctor = user(fixture.doctor().getUserId(), "m25-timeout-doctor", "doctor");
        BizException timedOutStart = assertThrows(BizException.class,
                () -> clinicService.start(registration.getId(), doctor));
        assertTrue(timedOutStart.getMessage().contains("超时") && timedOutStart.getMessage().contains("重新挂号"));
        assertEquals(1, auditMapper.selectCount(Wrappers.<OperationAuditLog>lambdaQuery()
                .eq(OperationAuditLog::getActionCode, "PAYMENT_TIMEOUT_CANCEL")
                .eq(OperationAuditLog::getBizId, registration.getId())));
        BizException late = assertThrows(BizException.class, () -> payRegistrationCharge(registration));
        assertTrue(late.getMessage().contains("超时") && late.getMessage().contains("重新挂号"));

        var patientRow = portalService.registrations(1, 100, null, patientUser(fixture.patient()))
                .getRecords().stream().filter(row -> row.regId().equals(registration.getId()))
                .findFirst().orElseThrow();
        assertEquals(9, patientRow.visitStatus());
        assertFalse(patientRow.paymentPending());
        assertNull(patientRow.validUntil());
        assertTrue(chargeService.pendingRegistrationCharges(null, fixture.patient().getId()).stream()
                .noneMatch(row -> row.regId().equals(registration.getId())));
    }

    @Test
    void paymentActivatesSevenDayValidityBeforeQueueAndCheckin() {
        Fixture fixture = fixture();
        Schedule schedule = schedule(fixture.doctor(), LocalDate.now(), 3, 2);
        Registration registration = registration(fixture.patient(), fixture.doctor(),
                schedule, 1, true);
        LoginUser doctor = user(fixture.doctor().getUserId(), "m25-payment-doctor", "doctor");
        assertNull(registration.getValidUntil());
        var unpaidRow = portalService.registrations(1, 100, null, patientUser(fixture.patient()))
                .getRecords().stream().filter(row -> row.regId().equals(registration.getId()))
                .findFirst().orElseThrow();
        assertEquals(1, unpaidRow.visitStatus());
        assertTrue(unpaidRow.paymentPending());
        assertNull(unpaidRow.validUntil());
        RegistrationChargeVO pendingRegistration = chargeService
                .pendingRegistrationCharges(null, fixture.patient().getId()).stream()
                .filter(row -> row.regId().equals(registration.getId()))
                .findFirst().orElseThrow();
        assertEquals(registrationMapper.selectById(registration.getId()).getPaymentDeadline(),
                pendingRegistration.paymentDeadline());
        assertFalse(queueService.page(1, 100, "pending", null, null, doctor)
                .getRecords().stream().anyMatch(row -> row.regId().equals(registration.getId())));

        payRegistrationCharge(registration);
        Registration paid = registrationMapper.selectById(registration.getId());
        assertEquals(RegistrationLifecycleService.validUntil(schedule.getWorkDate()), paid.getValidUntil());
        assertEquals(2, chargeMapper.selectById(registrationChargeId(registration)).getPayStatus());
        assertTrue(queueService.page(1, 100, "pending", null, null, doctor)
                .getRecords().stream().anyMatch(row -> row.regId().equals(registration.getId())));
        var patientRow = portalService.registrations(1, 100, null, patientUser(fixture.patient()))
                .getRecords().stream().filter(row -> row.regId().equals(registration.getId()))
                .findFirst().orElseThrow();
        assertFalse(patientRow.paymentPending());
        assertEquals(paid.getValidUntil(), patientRow.validUntil());
        assertEquals(Boolean.TRUE,
                experienceService.checkin(registration.getId(), patientUser(fixture.patient())).get("checkedIn"));
    }

    @Test
    void unpaidRegistrationCannotBeRescheduled() {
        Fixture fixture = fixture();
        Schedule oldSchedule = schedule(fixture.doctor(), LocalDate.now().minusDays(1), 3, 2);
        Registration unpaid = registration(fixture.patient(), fixture.doctor(), oldSchedule, 1, true);
        Schedule target = schedule(fixture.doctor(), LocalDate.now().plusDays(1), 3, 3);
        BizException denied = assertThrows(BizException.class, () -> portalService.reschedule(
                unpaid.getId(), target.getId(), patientUser(fixture.patient())));
        assertTrue(denied.getMessage().contains("请先缴纳挂号费"));
        Registration stored = registrationMapper.selectById(unpaid.getId());
        assertEquals(oldSchedule.getId(), stored.getScheduleId());
        assertNull(stored.getValidUntil());
        assertEquals(0, stored.getRescheduleCount());
        assertEquals(3, scheduleMapper.selectById(target.getId()).getRemainNum());
    }

    @Test
    void futureUnsignedRegistrationCannotBeStartedButSignedOneCan() {
        Fixture fixture = fixture();
        Schedule future = schedule(fixture.doctor(), LocalDate.now().plusDays(1), 3, 2);
        Registration registration = registration(fixture.patient(), fixture.doctor(), future, 1, true);
        payRegistrationCharge(registration);
        LoginUser doctor = user(fixture.doctor().getUserId(), "m21-start-doctor", "doctor");
        assertFalse(queueService.page(1, 100, "pending", null, null, doctor)
                .getRecords().stream().anyMatch(row -> row.regId().equals(registration.getId())));
        BizException denied = assertThrows(BizException.class,
                () -> clinicService.start(registration.getId(), doctor));
        assertTrue(denied.getMessage().contains("未签到"));

        registration.setCheckinTime(LocalDateTime.now());
        registrationMapper.updateById(registration);
        assertTrue(queueService.page(1, 100, "pending", null, null, doctor)
                .getRecords().stream().anyMatch(row -> row.regId().equals(registration.getId())));
        clinicService.start(registration.getId(), doctor);
        assertEquals(2, registrationMapper.selectById(registration.getId()).getVisitStatus());
    }

    @Test
    void unpaidStartIsRejectedAndPaidCheckinStartSucceeds() {
        Fixture fixture = fixture();
        Schedule today = schedule(fixture.doctor(), LocalDate.now(), 3, 2);
        Registration registration = registration(fixture.patient(), fixture.doctor(), today, 1, true);
        LoginUser doctor = user(fixture.doctor().getUserId(), "m22-start-doctor", "doctor");
        BizException unpaid = assertThrows(BizException.class,
                () -> clinicService.start(registration.getId(), doctor));
        assertTrue(unpaid.getMessage().contains("请先缴纳挂号费"));
        assertEquals(1, registrationMapper.selectById(registration.getId()).getVisitStatus());

        payRegistrationCharge(registration);
        assertFalse(registrationMapper.selectById(registration.getId()).getVisitStatus() == 2);
        BizException notCheckedIn = assertThrows(BizException.class,
                () -> clinicService.start(registration.getId(), doctor));
        assertTrue(notCheckedIn.getMessage().contains("请先") && notCheckedIn.getMessage().contains("签到"));
        assertTrue((Boolean) experienceService.registrarCheckin(
                registration.getId(), user(920_000_001L, "m51-cashier", "cashier")).get("checkedIn"));
        clinicService.start(registration.getId(), doctor);
        assertEquals(2, registrationMapper.selectById(registration.getId()).getVisitStatus());
    }

    @Test
    void scheduleTitleFeeIsSharedBySlotRegistrationAndRegistrationCharge() {
        Fixture fixture = fixture();
        LocalDate workDate = LocalDate.now().plusDays(3);
        String slot = String.format("M51-%012d", Math.abs(System.nanoTime() % 1_000_000_000_000L));
        Long scheduleId = scheduleService.create(new ScheduleDTO(
                fixture.doctor().getId(), workDate, slot, 2, new BigDecimal("99.00")));
        Schedule stored = scheduleMapper.selectById(scheduleId);
        assertEquals(0, new BigDecimal("10.00").compareTo(stored.getRegFee()));

        scheduleService.update(scheduleId, new ScheduleDTO(
                fixture.doctor().getId(), workDate, slot, 3, new BigDecimal("88.00")));
        assertEquals(0, new BigDecimal("10.00").compareTo(
                scheduleMapper.selectById(scheduleId).getRegFee()));

        var created = portalService.createRegistration(scheduleId, patientUser(fixture.patient()));
        assertEquals(0, new BigDecimal("10.00").compareTo(created.regFee()));
        assertEquals(0, new BigDecimal("10.00").compareTo(
                registrationMapper.selectById(created.id()).getRegFee()));
        Charge charge = chargeMapper.selectById(registrationChargeId(
                registrationMapper.selectById(created.id())));
        assertEquals(0, new BigDecimal("10.00").compareTo(charge.getRegFee()));
        assertEquals(0, new BigDecimal("10.00").compareTo(charge.getAmount()));

        assertEquals(0, new BigDecimal("20.00").compareTo(ScheduleService.feeForTitle("主任医师")));
        assertEquals(0, new BigDecimal("15.00").compareTo(ScheduleService.feeForTitle("副主任医师")));
        assertEquals(0, new BigDecimal("10.00").compareTo(ScheduleService.feeForTitle("主治医师")));
        assertEquals(0, new BigDecimal("8.00").compareTo(ScheduleService.feeForTitle("住院医师")));
    }

    @Test
    void visitAndRegistrationDisplayThePatientArchivePhone() {
        Fixture fixture = fixture();
        Patient patient = fixture.patient();
        patient.setPhone("1370000" + String.format("%04d",
                Math.abs(SEQ.incrementAndGet() % 10_000)));
        patientMapper.updateById(patient);
        Schedule today = schedule(fixture.doctor(), LocalDate.now(), 3, 2);
        Registration registration = registration(patient, fixture.doctor(), today, 1, true);
        payRegistrationCharge(registration);
        experienceService.registrarCheckin(registration.getId(),
                user(920_000_002L, "m51-phone-cashier", "cashier"));
        LoginUser doctor = user(fixture.doctor().getUserId(), "m51-phone-doctor", "doctor");
        clinicService.start(registration.getId(), doctor);

        assertEquals(patient.getPhone(),
                clinicService.visit(registration.getId(), doctor).registration().patientPhone());
        assertEquals(patient.getPhone(), registrationService.get(registration.getId()).patientPhone());
    }

    @Test
    void zeroFeeYesterdayRegistrationChecksInTodayAndEntersCallQueue() {
        Fixture fixture = fixture();
        Schedule yesterday = schedule(fixture.doctor(), LocalDate.now().minusDays(1), 3, 2);
        yesterday.setRegFee(BigDecimal.ZERO);
        scheduleMapper.updateById(yesterday);
        Registration registration = registration(fixture.patient(), fixture.doctor(),
                yesterday, 1, true);
        assertEquals(0, jdbc.queryForObject(
                "SELECT COUNT(*) FROM charge WHERE reg_id=?", Integer.class, registration.getId()));

        var checked = experienceService.checkin(registration.getId(), patientUser(fixture.patient()));
        assertEquals(Boolean.TRUE, checked.get("checkedIn"));
        LoginUser doctor = user(fixture.doctor().getUserId(), "m22-call-doctor", "doctor");
        assertTrue(experienceService.doctorQueue(null, doctor).stream()
                .anyMatch(row -> registration.getId().equals(((Number) row.get("registrationId")).longValue())));
        assertEquals(registration.getId(), experienceService.callNext(null, doctor));
    }

    @Test
    void nonDoctorRolesCannotReadDoctorQueueOrSummary() {
        LoginUser admin = user(0L, "m22-admin-queue", "admin");
        LoginUser cashier = user(0L, "m22-cashier-queue", "cashier");
        assertThrows(BizException.class, () -> queueService.page(1, 10, "pending", null, null, admin));
        assertThrows(BizException.class, () -> queueService.page(1, 10, "pending", null, null, cashier));
        assertThrows(BizException.class, () -> queueService.summary(null, null, admin));
        assertThrows(BizException.class, () -> queueService.summary(null, null, cashier));
    }

    @Test
    void autoSaveWithBlankAdviceKeepsPreviouslySavedAdvice() {
        Fixture fixture = fixture();
        Schedule schedule = schedule(fixture.doctor(), LocalDate.now(), 3, 2);
        Registration registration = registration(fixture.patient(), fixture.doctor(), schedule, 2, true);
        LoginUser doctor = user(fixture.doctor().getUserId(), "m22-advice-doctor", "doctor");
        MedicalRecordDTO saved = new MedicalRecordDTO(registration.getId(), "头痛", null, null, null,
                null, null, null, null, null, null, null, null, "偏头痛", null, "按需服药，避免熬夜");
        recordService.saveDraft(saved, doctor);

        MedicalRecordDTO autoSave = new MedicalRecordDTO(registration.getId(), "头痛", null, null, null,
                null, null, null, null, null, null, null, null, "偏头痛", null, "   ");
        var result = recordService.saveDraft(autoSave, doctor);
        assertEquals("按需服药，避免熬夜", result.advice());
    }

    @Test
    void legacyCheckingExamOrderCanEnterResultsAndCompleteReport() {
        Fixture fixture = fixture();
        Schedule schedule = schedule(fixture.doctor(), LocalDate.now(), 3, 2);
        Registration registration = registration(fixture.patient(), fixture.doctor(), schedule, 2, true);
        Long itemId = jdbc.queryForObject(
                "SELECT id FROM exam_item WHERE status=1 AND deleted=0 ORDER BY id LIMIT 1", Long.class);
        String orderNo = unique("EX");
        jdbc.update("""
                INSERT INTO exam_order(order_no,reg_id,patient_id,doctor_id,total_amount,status,
                    ordered_time,create_time,deleted)
                VALUES (?,?,?,?,0,3,DATE_SUB(NOW(),INTERVAL 30 DAY),NOW(),0)
                """, orderNo, registration.getId(), fixture.patient().getId(), fixture.doctor().getId());
        Long orderId = jdbc.queryForObject("SELECT id FROM exam_order WHERE order_no=?",
                Long.class, orderNo);
        assertTrue(examService.queue(null, true).stream()
                .anyMatch(row -> row.order().getId().equals(orderId)));
        jdbc.update("""
                INSERT INTO exam_order_item(order_id,item_id,item_name,price,unit,status,abnormal_flag,deleted)
                VALUES (?,?,'检查中状态项目',0,'次',1,0,0)
                """, orderId, itemId);
        LoginUser examiner = user(700_000_001L, "m22-exam-examiner", "examiner");
        examService.recordBatch(orderId, List.of(
                new RecordExamItemDTO(itemId, "正常", "次", 0, "结果正常")), examiner);
        assertEquals(4, jdbc.queryForObject(
                "SELECT status FROM exam_order WHERE id=?", Integer.class, orderId));
        assertEquals("结果正常", jdbc.queryForObject(
                "SELECT conclusion FROM exam_order_item WHERE order_id=?", String.class, orderId));
    }

    @Test
    void followUpNoticeUsesManagedFamilyAccountWhenPatientHasNoOwnLogin() {
        Fixture fixture = fixture();
        Patient managed = new Patient();
        managed.setName("无账号家属" + SEQ.incrementAndGet());
        managed.setGender(2);
        managed.setBirthday(LocalDate.now().minusYears(45));
        managed.setUserId(null);
        patientMapper.insert(managed);
        jdbc.update("""
                INSERT INTO patient_family(account_user_id,patient_id,relation,is_default,deleted)
                VALUES (?,?,'母亲',0,0)
                """, fixture.patient().getUserId(), managed.getId());
        Schedule originalSchedule = schedule(fixture.doctor(), LocalDate.now(), 3, 2);
        Registration original = registration(managed, fixture.doctor(), originalSchedule, 4, true);
        Schedule followUpSchedule = schedule(fixture.doctor(), LocalDate.now().plusDays(2), 3, 3);
        LoginUser doctor = user(fixture.doctor().getUserId(), "m22-followup-doctor", "doctor");

        var arranged = followUpService.arrange(original.getId(),
                new ArrangeFollowUpDTO(followUpSchedule.getId(), "复查"), doctor);
        Registration followUp = registrationMapper.selectById(arranged.regId());
        assertEquals(7, followUp.getSource());
        assertNull(followUp.getValidUntil());
        assertNotNull(followUp.getPaymentDeadline());
        Integer notices = jdbc.queryForObject("""
                SELECT COUNT(*) FROM notification
                WHERE user_id=? AND patient_id=? AND type='FOLLOW_UP'
                """, Integer.class, fixture.patient().getUserId(), managed.getId());
        assertEquals(1, notices);
    }

    @Test
    void registrationDeskReadTriggersExpiryAndShowsStatusSeven() {
        Fixture fixture = fixture();
        Schedule expiredSchedule = schedule(fixture.doctor(), LocalDate.now().minusDays(8), 3, 2);
        Registration expired = registration(fixture.patient(), fixture.doctor(),
                expiredSchedule, 1, true);
        payRegistrationCharge(expired);
        var page = registrationService.page(1, 100, expired.getRegNo(), null, null, false, false);
        assertEquals(7, page.getRecords().get(0).visitStatus());
        assertEquals("挂号已过期", page.getRecords().get(0).cancelReason());
    }

    @Test
    void registrationDeskCheckinAndCancellationModesUseOperationalScopes() {
        Fixture fixture = fixture();
        Schedule yesterday = schedule(fixture.doctor(), LocalDate.now().minusDays(1), 3, 1);
        Registration checkin = registration(fixture.patient(), fixture.doctor(), yesterday, 1, true);
        payRegistrationCharge(checkin);
        Schedule future = schedule(fixture.doctor(), LocalDate.now().plusDays(1), 3, 2);
        Registration notYetDue = registration(fixture.patient(), fixture.doctor(), future, 1, true);
        payRegistrationCharge(notYetDue);
        var pending = registrationService.page(1, 100, null, 1, null, true, false);
        assertTrue(pending.getRecords().stream().anyMatch(row -> row.id().equals(checkin.getId())));
        assertFalse(pending.getRecords().stream().anyMatch(row -> row.id().equals(notYetDue.getId())));

        Schedule cancelledSchedule = schedule(fixture.doctor(), LocalDate.now(), 3, 2);
        Registration cancelled = registration(fixture.patient(), fixture.doctor(),
                cancelledSchedule, 1, true);
        payRegistrationCharge(cancelled);
        jdbc.update("""
                UPDATE registration SET visit_status=5,active_flag=NULL,cancel_time=NOW(),
                    cancel_reason='重排行程' WHERE id=?
                """, cancelled.getId());
        var cancellations = registrationService.page(1, 100, null, 5, null, false, true);
        assertTrue(cancellations.getRecords().stream().anyMatch(row -> row.id().equals(cancelled.getId())));
    }

    @Test
    void chargeHeaderPendingCountAndAmountIncludeRegistrationPrescriptionAndExam() {
        Fixture fixture = fixture();
        var before = chargeService.today();
        Schedule schedule = schedule(fixture.doctor(), LocalDate.now(), 3, 2);
        registration(fixture.patient(), fixture.doctor(), schedule, 1, true);
        var after = chargeService.today();
        assertEquals(((Number) before.get("pendingRegistrationCount")).longValue() + 1,
                ((Number) after.get("pendingRegistrationCount")).longValue());
        assertEquals(((Number) before.get("pendingCount")).longValue() + 1,
                ((Number) after.get("pendingCount")).longValue());
        assertEquals(0, new BigDecimal(after.get("pendingAmount").toString()).compareTo(
                new BigDecimal(before.get("pendingAmount").toString()).add(BigDecimal.TEN)));
        assertTrue(after.containsKey("pendingExamCount"));
        assertTrue(after.containsKey("pendingPrescriptionCount"));
    }

    @Test
    void lowStockFilterMatchesLowStockSummaryInsteadOfIncludingOtherRisks() {
        long lowStock = ((Number) pharmacyService.stockSummary().get("lowStock")).longValue();
        long lowFilterTotal = pharmacyService.stockPage(1, 100, null, null, "low").getTotal();
        long allWarnings = pharmacyService.stockPage(1, 100, null, true, null).getTotal();
        assertEquals(lowStock, lowFilterTotal);
        assertTrue(allWarnings >= lowFilterTotal);
    }

    @Test
    void refundMustBeReviewedByDifferentCashierThanOriginalCollector() {
        Fixture fixture = fixture();
        Schedule schedule = schedule(fixture.doctor(), LocalDate.now(), 3, 2);
        Registration registration = registration(fixture.patient(), fixture.doctor(),
                schedule, 1, true);
        long chargeId = registrationChargeId(registration);
        LoginUser collector = user(910_000_001L, "m25-cashier-a", "cashier");
        LoginUser reviewer = user(910_000_002L, "m25-cashier-b", "cashier");
        chargeService.collectRegistration(chargeId, 1, collector, 1);

        BizException selfReview = assertThrows(BizException.class,
                () -> chargeService.refund(chargeId, "自审验证", collector));
        assertTrue(selfReview.getMessage().contains("不能是同一账号"));
        assertEquals(2, chargeMapper.selectById(chargeId).getPayStatus());

        chargeService.refund(chargeId, "另一收费员审核", reviewer);
        assertEquals(3, chargeMapper.selectById(chargeId).getPayStatus());
    }

    @Test
    void refundedRegistrationFeeBlocksFurtherPrescribingDuringVisit() {
        Fixture fixture = fixture();
        Schedule schedule = schedule(fixture.doctor(), LocalDate.now(), 3, 2);
        Registration registration = registration(fixture.patient(), fixture.doctor(),
                schedule, 1, true);
        LoginUser doctor = user(fixture.doctor().getUserId(), "m25-refund-doctor", "doctor");
        payRegistrationCharge(registration);
        experienceService.checkin(registration.getId(), patientUser(fixture.patient()));
        clinicService.start(registration.getId(), doctor);
        chargeService.refund(registrationChargeId(registration), "退挂号费",
                user(910_000_003L, "m25-independent-refund", "cashier"));

        PrescriptionDTO dto = new PrescriptionDTO(registration.getId(), "上呼吸道感染", "按医嘱",
                List.of(new PrescriptionDTO.PrescriptionItemDTO(1L, 1, "口服", "bid", 3)));
        BizException denied = assertThrows(BizException.class,
                () -> clinicService.prescribe(dto, doctor));
        assertTrue(denied.getMessage().contains("挂号费当前未缴或已退费"));
    }

    private Fixture fixture() {
        long deptId = jdbc.queryForObject(
                "SELECT id FROM department WHERE can_reg=1 AND deleted=0 ORDER BY id LIMIT 1", Long.class);
        return new Fixture(doctor(deptId), patient());
    }

    private Employee doctor(Long deptId) {
        long sequence = SEQ.incrementAndGet();
        Employee doctor = new Employee();
        doctor.setEmpNo(unique("MD"));
        doctor.setName("有效期测试医生" + sequence);
        doctor.setGender(1);
        doctor.setTitle("主治医师");
        doctor.setEmpType(1);
        doctor.setDeptId(deptId);
        doctor.setUserId(900_000_000L + sequence);
        doctor.setStatus(1);
        employeeMapper.insert(doctor);
        return doctor;
    }

    private Patient patient() {
        long sequence = SEQ.incrementAndGet();
        Patient patient = new Patient();
        patient.setName("有效期测试患者" + sequence);
        patient.setGender(2);
        patient.setBirthday(LocalDate.now().minusYears(30));
        patient.setPhone("139" + String.format("%08d", Math.abs(sequence % 100_000_000L)));
        patient.setUserId(800_000_000L + sequence);
        patientMapper.insert(patient);
        return patient;
    }

    private Schedule schedule(Employee doctor, LocalDate date, int total, int remain) {
        Schedule schedule = new Schedule();
        schedule.setDoctorId(doctor.getId());
        schedule.setDeptId(doctor.getDeptId());
        schedule.setWorkDate(date);
        schedule.setTimeSlot("08:00-09:00");
        schedule.setTotalNum(total);
        schedule.setRemainNum(remain);
        schedule.setRegFee(BigDecimal.TEN);
        schedule.setVersion(0);
        schedule.setStatus(remain > 0 ? 1 : 2);
        scheduleMapper.insert(schedule);
        return schedule;
    }

    private Registration registration(Patient patient, Employee doctor, Schedule schedule,
                                      int status, boolean active) {
        Registration registration = new Registration();
        registration.setRegNo(unique("R"));
        registration.setPatientId(patient.getId());
        registration.setDoctorId(doctor.getId());
        registration.setDeptId(doctor.getDeptId());
        registration.setScheduleId(schedule.getId());
        registration.setRegFee(schedule.getRegFee());
        registration.setSource(2);
        registration.setVisitStatus(status);
        registration.setActiveFlag(active ? 1 : null);
        LocalDateTime regTime = LocalDateTime.now();
        registration.setRegTime(regTime);
        if (status == 1 && schedule.getRegFee() != null && schedule.getRegFee().signum() > 0) {
            registration.setValidUntil(null);
            registration.setPaymentDeadline(regTime.plusMinutes(30));
        } else {
            registration.setValidUntil(RegistrationLifecycleService.validUntil(schedule.getWorkDate()));
            registration.setPaymentDeadline(null);
        }
        registration.setRescheduleCount(0);
        registrationMapper.insert(registration);
        chargeService.createRegistrationCharge(registration);
        if (status != 1 && schedule.getRegFee() != null && schedule.getRegFee().signum() > 0) {
            jdbc.update("""
                    UPDATE charge SET pay_status=2,pay_time=NOW()
                    WHERE reg_id=? AND pres_id IS NULL AND exam_order_id IS NULL
                    """, registration.getId());
        }
        return registration;
    }

    private void payRegistrationCharge(Registration registration) {
        chargeService.collectRegistration(registrationChargeId(registration), 1,
                user(0L, "m22-test-cashier", "cashier"), 1);
    }

    private Long registrationChargeId(Registration registration) {
        return jdbc.queryForObject("""
                SELECT id FROM charge WHERE reg_id=? AND pres_id IS NULL
                  AND exam_order_id IS NULL AND reg_fee>0 LIMIT 1
                """, Long.class, registration.getId());
    }

    private LocalDateTime firstScheduleValid(Registration registration) {
        return RegistrationLifecycleService.validUntil(
                scheduleMapper.selectById(registration.getScheduleId()).getWorkDate());
    }

    private LoginUser patientUser(Patient patient) {
        return user(patient.getUserId(), "m21-patient", "patient");
    }

    private LoginUser user(Long id, String username, String role) {
        return new LoginUser(id, username, username, role,
                List.of(new SimpleGrantedAuthority("ROLE_" + role)));
    }

    private String unique(String prefix) {
        long value = SEQ.incrementAndGet();
        return prefix + Long.toString(value, 36).toUpperCase() + Long.toString(
                Math.abs(System.nanoTime()), 36).toUpperCase();
    }

    private record Fixture(Employee doctor, Patient patient) {
    }
}
