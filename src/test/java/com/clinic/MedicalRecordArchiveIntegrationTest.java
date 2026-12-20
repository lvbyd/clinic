package com.clinic;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.clinic.common.BizException;
import com.clinic.common.ErrorCode;
import com.clinic.module.basic.entity.Employee;
import com.clinic.module.basic.entity.Patient;
import com.clinic.module.basic.mapper.EmployeeMapper;
import com.clinic.module.basic.mapper.PatientMapper;
import com.clinic.module.basic.service.PatientService;
import com.clinic.module.clinic.entity.Prescription;
import com.clinic.module.clinic.entity.PrescriptionItem;
import com.clinic.module.clinic.mapper.PrescriptionItemMapper;
import com.clinic.module.clinic.mapper.PrescriptionMapper;
import com.clinic.module.exam.entity.ExamOrder;
import com.clinic.module.exam.entity.ExamOrderItem;
import com.clinic.module.exam.mapper.ExamOrderItemMapper;
import com.clinic.module.exam.mapper.ExamOrderMapper;
import com.clinic.module.record.entity.MedicalRecord;
import com.clinic.module.record.mapper.MedicalRecordMapper;
import com.clinic.module.record.service.MedicalRecordArchiveService;
import com.clinic.module.registration.entity.Registration;
import com.clinic.module.registration.mapper.RegistrationMapper;
import com.clinic.module.schedule.entity.Schedule;
import com.clinic.module.schedule.mapper.ScheduleMapper;
import com.clinic.security.LoginUser;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Transactional
class MedicalRecordArchiveIntegrationTest {
    private static final AtomicInteger SEQUENCE = new AtomicInteger();

    @Autowired MedicalRecordArchiveService archiveService;
    @Autowired PatientMapper patientMapper;
    @Autowired PatientService patientService;
    @Autowired EmployeeMapper employeeMapper;
    @Autowired ScheduleMapper scheduleMapper;
    @Autowired RegistrationMapper registrationMapper;
    @Autowired MedicalRecordMapper recordMapper;
    @Autowired ExamOrderMapper examOrderMapper;
    @Autowired ExamOrderItemMapper examOrderItemMapper;
    @Autowired PrescriptionMapper prescriptionMapper;
    @Autowired PrescriptionItemMapper prescriptionItemMapper;

    @Test
    void patientArchiveIsPaginatedFilteredAndCannotEscapeOwnership() {
        long accountId = 910_000_001L;
        Patient patient = patient(accountId, "病历分页患者");
        Patient other = patient(910_000_002L, "其他患者");
        LoginUser owner = user(accountId, "patient-owner", "patient");
        LoginUser stranger = user(910_000_002L, "patient-other", "patient");

        RecordFixture old = completedRecord(patient.getId(), "高血压随访旧病案",
                LocalDate.now().minusYears(1).withMonth(5).withDayOfMonth(10));
        RecordFixture current = completedRecord(patient.getId(), "糖尿病复诊目标病案",
                LocalDate.now().withMonth(6).withDayOfMonth(12));
        completedRecord(patient.getId(), "普通感冒", LocalDate.now().withMonth(7).withDayOfMonth(3));

        var firstPage = archiveService.page(owner, null, null, null, 1, 2);
        var secondPage = archiveService.page(owner, null, null, null, 2, 2);
        assertEquals(3, firstPage.getTotal());
        assertEquals(2, firstPage.getRecords().size());
        assertEquals(1, secondPage.getRecords().size());
        var clamped = archiveService.page(owner, null, null, null, 99, 2);
        assertEquals(2, clamped.getCurrent());
        assertEquals(1, clamped.getRecords().size());

        var filtered = archiveService.page(owner, null,
                current.schedule.getWorkDate().getYear(), "糖尿病", 1, 9);
        assertEquals(1, filtered.getTotal());
        assertEquals(current.record.getId(), filtered.getRecords().get(0).getId());
        assertTrue(filtered.getRecords().get(0).getHasExamReport());
        assertTrue(filtered.getRecords().get(0).getHasPrescription());

        assertThrows(BizException.class, () -> archiveService.page(owner, other.getId(), null, null, 1, 9));
        assertThrows(BizException.class, () -> archiveService.detail(old.record.getId(), stranger));
        assertDoesNotThrow(() -> archiveService.detail(current.record.getId(), owner));
    }

    @Test
    void doctorCanOnlyReadOwnOrDepartmentPatientsAndGetsExplicitDenial() {
        Patient patient = patient(null, "医生归属患者");
        completedRecord(patient.getId(), "归属校验病案", LocalDate.now().withMonth(8).withDayOfMonth(15));
        Employee assigned = employeeMapper.selectById(1L);
        LoginUser assignedDoctor = user(assigned.getUserId(), "assigned-doctor", "doctor");
        assertDoesNotThrow(() -> archiveService.page(assignedDoctor, patient.getId(), null, null, 1, 9));
        assertTrue(patientService.page(1, 50, null, assignedDoctor).getRecords().stream()
                .anyMatch(row -> row.id().equals(patient.getId())));

        Employee outsider = employeeMapper.selectList(Wrappers.<Employee>lambdaQuery()
                        .eq(Employee::getEmpType, 1).isNotNull(Employee::getUserId))
                .stream().filter(candidate -> {
                    boolean directlyRelated = registrationMapper.selectCount(
                            Wrappers.<Registration>lambdaQuery()
                                    .eq(Registration::getPatientId, patient.getId())
                                    .eq(Registration::getDoctorId, candidate.getId())) > 0;
                    boolean departmentRelated = candidate.getDeptId() != null
                            && registrationMapper.selectCount(Wrappers.<Registration>lambdaQuery()
                            .eq(Registration::getPatientId, patient.getId())
                            .eq(Registration::getDeptId, candidate.getDeptId())) > 0;
                    return !directlyRelated && !departmentRelated;
                }).findFirst().orElse(null);
        assertNotNull(outsider);
        LoginUser unrelatedDoctor = user(outsider.getUserId(), "unrelated-doctor", "doctor");
        BizException denied = assertThrows(BizException.class,
                () -> archiveService.page(unrelatedDoctor, patient.getId(), null, null, 1, 9));
        assertEquals(ErrorCode.FORBIDDEN, denied.getErrorCode());
        assertTrue(denied.getMessage().contains("无权查看该患者病历"));
        assertTrue(patientService.page(1, 50, null, unrelatedDoctor).getRecords().stream()
                .noneMatch(row -> row.id().equals(patient.getId())));
        assertThrows(BizException.class, () -> patientService.get(patient.getId(), unrelatedDoctor));
    }

    @Test
    void detailContainsReportPrescriptionStatusAndSharedFollowUpCapability() {
        Patient patient = patient(null, "病历详情患者");
        RecordFixture fixture = completedRecord(patient.getId(), "社区获得性肺炎", LocalDate.now().withMonth(9).withDayOfMonth(8));
        Employee assigned = employeeMapper.selectById(1L);
        LoginUser doctor = user(assigned.getUserId(), "detail-doctor", "doctor");

        var detail = archiveService.detail(fixture.record.getId(), doctor);
        assertEquals("主诉：咳嗽伴发热", detail.chiefComplaint());
        assertEquals("既往体健", detail.pastHistory());
        assertEquals("右肺呼吸音粗", detail.physicalExam());
        assertEquals(new BigDecimal("37.8"), detail.temperature());
        assertEquals(1, detail.exams().size());
        assertEquals(4, detail.exams().get(0).order().getStatus());
        assertEquals("6.8", detail.exams().get(0).items().get(0).getResultValue());
        assertEquals(1, detail.prescriptions().size());
        assertEquals("口服", detail.prescriptions().get(0).items().get(0).dosage());
        assertEquals(3, detail.prescriptions().get(0).items().get(0).days());
        assertTrue(detail.canArrangeFollowUp());

        Schedule followUpSchedule = schedule(LocalDate.now().plusDays(20));
        Registration followUp = new Registration();
        followUp.setRegNo("ARCH-FU-" + SEQUENCE.incrementAndGet());
        followUp.setPatientId(patient.getId());
        followUp.setDoctorId(1L);
        followUp.setDeptId(1L);
        followUp.setScheduleId(followUpSchedule.getId());
        followUp.setRegFee(BigDecimal.TEN);
        followUp.setSource(7);
        followUp.setVisitStatus(1);
        followUp.setActiveFlag(null);
        followUp.setFollowUpOfRegId(fixture.registration.getId());
        followUp.setFollowUpReason("查看复查报告");
        followUp.setRegTime(LocalDateTime.now());
        registrationMapper.insert(followUp);
        var summary = archiveService.page(doctor, patient.getId(), null, "社区获得性肺炎", 1, 9)
                .getRecords().get(0);
        assertTrue(summary.getFollowUpScheduled());
        assertThrows(BizException.class, () -> archiveService.detail(
                fixture.record.getId(), user(null, "no-login", "patient")));
    }

    private Patient patient(Long userId, String name) {
        Patient patient = new Patient();
        patient.setName(name);
        patient.setGender(1);
        patient.setBirthday(LocalDate.of(1980, 1, 1));
        patient.setPhone("138" + String.format("%08d", SEQUENCE.incrementAndGet()));
        patient.setAllergyHistory("青霉素过敏");
        patient.setUserId(userId);
        patientMapper.insert(patient);
        return patient;
    }

    private RecordFixture completedRecord(Long patientId, String diagnosis, LocalDate date) {
        int no = SEQUENCE.incrementAndGet();
        Schedule schedule = schedule(date);
        Registration registration = new Registration();
        registration.setRegNo("ARCH-REG-" + no);
        registration.setPatientId(patientId);
        registration.setDoctorId(1L);
        registration.setDeptId(1L);
        registration.setScheduleId(schedule.getId());
        registration.setRegFee(BigDecimal.TEN);
        registration.setSource(1);
        registration.setVisitStatus(4);
        registration.setActiveFlag(null);
        registration.setRegTime(LocalDateTime.now());
        registration.setCompletedTime(LocalDateTime.now());
        registrationMapper.insert(registration);

        MedicalRecord record = new MedicalRecord();
        record.setRegId(registration.getId());
        record.setPatientId(patientId);
        record.setDoctorId(1L);
        record.setChiefComplaint("主诉：咳嗽伴发热");
        record.setPresentIllness("咳嗽三天，夜间加重");
        record.setPastHistory("既往体健");
        record.setAllergySnapshot("青霉素过敏");
        record.setPhysicalExam("右肺呼吸音粗");
        record.setTemperature(new BigDecimal("37.8"));
        record.setSystolicBp(122);
        record.setDiastolicBp(78);
        record.setDiagnosis(diagnosis);
        record.setAdvice("按医嘱用药，三天后复查");
        record.setStatus(2);
        record.setSignedTime(LocalDateTime.now());
        recordMapper.insert(record);

        ExamOrder exam = new ExamOrder();
        exam.setOrderNo("ARCH-EXAM-" + no);
        exam.setRegId(registration.getId());
        exam.setPatientId(patientId);
        exam.setDoctorId(1L);
        exam.setTotalAmount(new BigDecimal("35.00"));
        exam.setStatus(4);
        exam.setOrderedTime(LocalDateTime.now().minusHours(2));
        exam.setReportedTime(LocalDateTime.now().minusHours(1));
        examOrderMapper.insert(exam);
        ExamOrderItem examItem = new ExamOrderItem();
        examItem.setOrderId(exam.getId());
        examItem.setItemId(3L);
        examItem.setItemName("C反应蛋白");
        examItem.setPrice(new BigDecimal("35.00"));
        examItem.setUnit("项");
        examItem.setResultValue("6.8");
        examItem.setResultUnit("mg/L");
        examItem.setAbnormalFlag(0);
        examItem.setConclusion("轻度升高，建议结合临床");
        examItem.setStatus(3);
        examOrderItemMapper.insert(examItem);

        Prescription prescription = new Prescription();
        prescription.setPresNo("ARCH-RX-" + no);
        prescription.setRegId(registration.getId());
        prescription.setPatientId(patientId);
        prescription.setDoctorId(1L);
        prescription.setDiagnosis(diagnosis);
        prescription.setAdvice("按医嘱用药");
        prescription.setTotalAmount(new BigDecimal("12.50"));
        prescription.setStatus(3);
        prescriptionMapper.insert(prescription);
        PrescriptionItem prescriptionItem = new PrescriptionItem();
        prescriptionItem.setPresId(prescription.getId());
        prescriptionItem.setMedicineId(1L);
        prescriptionItem.setMedicineName("阿莫西林胶囊");
        prescriptionItem.setSpec("0.25g*24粒");
        prescriptionItem.setQuantity(1);
        prescriptionItem.setUnitPrice(new BigDecimal("12.50"));
        prescriptionItem.setDosage("口服");
        prescriptionItem.setFrequency("tid");
        prescriptionItem.setDays(3);
        prescriptionItem.setSubtotal(new BigDecimal("12.50"));
        prescriptionItemMapper.insert(prescriptionItem);
        return new RecordFixture(schedule, registration, record);
    }

    private Schedule schedule(LocalDate date) {
        int no = SEQUENCE.incrementAndGet();
        Schedule schedule = new Schedule();
        schedule.setDoctorId(1L);
        schedule.setDeptId(1L);
        schedule.setWorkDate(date);
        schedule.setTimeSlot("AR" + String.format("%06d", no % 1_000_000));
        schedule.setTotalNum(5);
        schedule.setRemainNum(5);
        schedule.setRegFee(BigDecimal.TEN);
        schedule.setVersion(0);
        schedule.setStatus(1);
        scheduleMapper.insert(schedule);
        return schedule;
    }

    private LoginUser user(Long id, String username, String role) {
        return new LoginUser(id, username, username, role,
                List.of(new SimpleGrantedAuthority("ROLE_" + role)));
    }

    private record RecordFixture(Schedule schedule, Registration registration, MedicalRecord record) {
    }
}
