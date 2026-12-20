package com.clinic;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.clinic.common.BizException;
import com.clinic.module.audit.entity.OperationAuditLog;
import com.clinic.module.audit.mapper.OperationAuditLogMapper;
import com.clinic.module.basic.entity.Employee;
import com.clinic.module.basic.entity.Patient;
import com.clinic.module.basic.mapper.EmployeeMapper;
import com.clinic.module.basic.mapper.PatientMapper;
import com.clinic.module.charge.entity.Charge;
import com.clinic.module.charge.mapper.ChargeMapper;
import com.clinic.module.charge.service.ChargeService;
import com.clinic.module.clinic.dto.QueueVO;
import com.clinic.module.clinic.service.ClinicQueueService;
import com.clinic.module.clinic.service.ClinicService;
import com.clinic.module.patient.service.PatientExperienceService;
import com.clinic.module.patient.service.PatientPortalService;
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

    @Test
    void sevenDayBoundaryAllowsEarlyCheckinAndExpiresIntoIndependentAuditedState() {
        Fixture fixture = fixture();
        Schedule futureSchedule = schedule(fixture.doctor(), LocalDate.now().plusDays(1), 3, 2);
        Registration future = registration(fixture.patient(), fixture.doctor(),
                futureSchedule, 1, true);
        payRegistrationCharge(future);

        var checked = experienceService.checkin(future.getId(), patientUser(fixture.patient()));
        assertEquals(Boolean.TRUE, checked.get("checkedIn"));
        assertNotNull(registrationMapper.selectById(future.getId()).getCheckinTime());

        Schedule expiredSchedule = schedule(fixture.doctor(), LocalDate.now().minusDays(7), 5, 4);
        Registration expired = registration(fixture.patient(), fixture.doctor(),
                expiredSchedule, 1, true);
        expired.setValidUntil(RegistrationLifecycleService.validUntil(expiredSchedule.getWorkDate()));
        registrationMapper.updateById(expired);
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
        LocalDate validDate = missed.getValidUntil().toLocalDate();
        assertEquals("您 " + missedDate.getMonthValue() + " 月 " + missedDate.getDayOfMonth()
                + " 日的挂号未就诊，可在有效期内重新选择时间或直接到院就诊，有效期至 "
                + validDate.getMonthValue() + " 月 " + validDate.getDayOfMonth() + " 日", content);

        LoginUser ownDoctor = user(fixture.doctor().getUserId(), "m21-own-doctor", "doctor");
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
    void futureUnsignedRegistrationCannotBeStartedButSignedOneCan() {
        Fixture fixture = fixture();
        Schedule future = schedule(fixture.doctor(), LocalDate.now().plusDays(1), 3, 2);
        Registration registration = registration(fixture.patient(), fixture.doctor(), future, 1, true);
        LoginUser doctor = user(fixture.doctor().getUserId(), "m21-start-doctor", "doctor");
        BizException denied = assertThrows(BizException.class,
                () -> clinicService.start(registration.getId(), doctor));
        assertTrue(denied.getMessage().contains("未签到"));

        registration.setCheckinTime(LocalDateTime.now());
        registrationMapper.updateById(registration);
        clinicService.start(registration.getId(), doctor);
        assertEquals(2, registrationMapper.selectById(registration.getId()).getVisitStatus());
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
        registration.setRegTime(LocalDateTime.now());
        registration.setValidUntil(RegistrationLifecycleService.validUntil(schedule.getWorkDate()));
        registration.setRescheduleCount(0);
        registrationMapper.insert(registration);
        chargeService.createRegistrationCharge(registration);
        return registration;
    }

    private void payRegistrationCharge(Registration registration) {
        jdbc.update("""
                UPDATE charge SET pay_status=2,pay_time=NOW()
                WHERE reg_id=? AND pres_id IS NULL AND exam_order_id IS NULL
                """, registration.getId());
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
