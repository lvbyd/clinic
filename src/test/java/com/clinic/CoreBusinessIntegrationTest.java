package com.clinic;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.clinic.common.BizException;
import com.clinic.module.basic.entity.Patient;
import com.clinic.module.basic.mapper.PatientMapper;
import com.clinic.module.basic.entity.Employee;
import com.clinic.module.basic.mapper.EmployeeMapper;
import com.clinic.module.charge.entity.Charge;
import com.clinic.module.charge.mapper.ChargeMapper;
import com.clinic.module.clinic.dto.PrescriptionDTO;
import com.clinic.module.clinic.service.ClinicService;
import com.clinic.module.exam.dto.CreateExamOrderDTO;
import com.clinic.module.exam.dto.RecordExamItemDTO;
import com.clinic.module.exam.entity.ExamItem;
import com.clinic.module.exam.entity.ExamOrder;
import com.clinic.module.exam.mapper.ExamItemMapper;
import com.clinic.module.exam.mapper.ExamOrderMapper;
import com.clinic.module.exam.service.ExamService;
import com.clinic.module.payment.service.PaymentService;
import com.clinic.module.record.service.MedicalRecordService;
import com.clinic.module.registration.entity.Registration;
import com.clinic.module.registration.mapper.RegistrationMapper;
import com.clinic.module.schedule.entity.Schedule;
import com.clinic.module.schedule.mapper.ScheduleMapper;
import com.clinic.security.LoginUser;
import com.clinic.security.PermissionService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Transactional
class CoreBusinessIntegrationTest {
    @Autowired PermissionService permissionService;
    @Autowired RegistrationMapper registrationMapper;
    @Autowired ScheduleMapper scheduleMapper;
    @Autowired ExamItemMapper examItemMapper;
    @Autowired ExamOrderMapper examOrderMapper;
    @Autowired ExamService examService;
    @Autowired PatientMapper patientMapper;
    @Autowired MedicalRecordService recordService;
    @Autowired ChargeMapper chargeMapper;
    @Autowired PaymentService paymentService;
    @Autowired ClinicService clinicService;
    @Autowired EmployeeMapper employeeMapper;

    @Test
    void permissionCodesComeFromDatabaseAndRespectRole() {
        assertTrue(permissionService.permissionCodesOf("doctor").contains("exam:order"));
        assertFalse(permissionService.permissionCodesOf("doctor").contains("pharmacy:dispense"));
        assertTrue(permissionService.menusOf("examiner").stream()
                .anyMatch(menu -> "/exam/workbench".equals(menu.path())));
    }

    @Test
    void everyMenuHasItsRequiredApiPermission() {
        Map<String, String> required = Map.ofEntries(
                Map.entry("/dashboard", ""),
                Map.entry("/registration", "reg:view"),
                Map.entry("/schedule", "schedule:view"),
                Map.entry("/clinic/queue", "clinic:view"),
                Map.entry("/exam/workbench", "exam:execute"),
                Map.entry("/pharmacy/dispense", "pharmacy:view"),
                Map.entry("/pharmacy/stock", "stock:view"),
                Map.entry("/charge", "charge:view"),
                Map.entry("/report", "report:view"),
                Map.entry("/audit", "audit:view"),
                Map.entry("/hospital", "hospital:view"),
                Map.entry("/basic/department", "basic:view"),
                Map.entry("/basic/employee", "basic:view"),
                Map.entry("/basic/medicine", "basic:view"),
                Map.entry("/basic/patient", "basic:view"),
                Map.entry("/system", "system:view"),
                Map.entry("/patient/home", "patient:self"),
                Map.entry("/patient/booking", "patient:self"),
                Map.entry("/patient/appointments", "patient:self"),
                Map.entry("/patient/prescriptions", "patient:self"),
                Map.entry("/patient/slips", "patient:self"),
                Map.entry("/patient/exams", "patient:self"),
                Map.entry("/patient/records", "patient:self"),
                Map.entry("/patient/hospital", "patient:self"),
                Map.entry("/patient/profile", "patient:self"));
        for (String role : List.of("admin", "doctor", "pharmacist", "cashier", "examiner", "patient")) {
            List<String> codes = permissionService.permissionCodesOf(role);
            for (var menu : permissionService.menusOf(role)) {
                String permission = required.get(menu.path());
                assertNotNull(permission, "菜单未登记权限映射：" + menu.path());
                if (!permission.isBlank()) {
                    assertTrue(codes.contains(permission), role + " 菜单 " + menu.path() + " 缺少 " + permission);
                }
            }
        }
        assertFalse(permissionService.menusOf("doctor").stream().anyMatch(menu -> "/exam/workbench".equals(menu.path())));
    }

    @Test
    void examOrderPayBatchReportFlowCompletesInOneTransaction() {
        Schedule schedule = new Schedule();
        schedule.setDoctorId(1L); schedule.setDeptId(1L);
        schedule.setWorkDate(java.time.LocalDate.now().plusDays(60));
        schedule.setTimeSlot("CORE" + String.format("%08d", Math.abs(System.nanoTime() % 100000000L)));
        schedule.setTotalNum(5); schedule.setRemainNum(5); schedule.setRegFee(BigDecimal.TEN);
        schedule.setVersion(0); schedule.setStatus(1); schedule.setDeleted(0); scheduleMapper.insert(schedule);
        Registration reg = new Registration();
        reg.setRegNo("TEST-EXAM-" + System.nanoTime()); reg.setPatientId(1L); reg.setDoctorId(1L);
        reg.setDeptId(schedule.getDeptId()); reg.setScheduleId(schedule.getId());
        reg.setRegFee(BigDecimal.TEN); reg.setSource(1); reg.setVisitStatus(2); reg.setActiveFlag(1);
        reg.setRegTime(LocalDateTime.now()); reg.setDeleted(0); registrationMapper.insert(reg);
        insertPaidRegistrationCharge(reg);
        List<ExamItem> items = examItemMapper.selectList(Wrappers.<ExamItem>lambdaQuery().last("LIMIT 2"));
        Employee employee = employeeMapper.selectById(1L);
        LoginUser doctor = user(employee.getUserId(), "doctor", "doctor");
        var created = examService.create(new CreateExamOrderDTO(reg.getId(), null,
                items.stream().map(ExamItem::getId).toList()), doctor);
        LoginUser cashier = user(2L, "cashier", "cashier");
        examService.pay(created.order().getId(), 2, "test-exam-pay-" + reg.getId(), cashier);
        LoginUser examiner = user(3L, "examiner", "examiner");
        examService.recordBatch(created.order().getId(), created.items().stream()
                .map(item -> new RecordExamItemDTO(item.getItemId(), "6.0", item.getUnit(), null, "正常"))
                .toList(), examiner);
        ExamOrder stored = examOrderMapper.selectById(created.order().getId());
        assertEquals(4, stored.getStatus());
        assertEquals(2, registrationMapper.selectById(reg.getId()).getVisitStatus());
    }

    @Test
    void paymentIdempotencyReturnsSameTransaction() {
        Charge charge = new Charge();
        charge.setChargeNo("TEST-PAY-" + System.nanoTime()); charge.setPatientId(1L); charge.setRegId(1L);
        charge.setAmount(BigDecimal.TEN); charge.setRegFee(BigDecimal.TEN); charge.setPresAmount(BigDecimal.ZERO);
        charge.setExamAmount(BigDecimal.ZERO); charge.setPayType(2); charge.setChannel(1); charge.setPayStatus(2);
        charge.setPayTime(LocalDateTime.now()); chargeMapper.insert(charge);
        String key = "test-idem-" + charge.getId();
        var first = paymentService.record(charge.getId(), 1L, BigDecimal.TEN, 2, 1L, key);
        var second = paymentService.record(charge.getId(), 1L, BigDecimal.TEN, 2, 1L, key);
        assertEquals(first.getId(), second.getId());
    }

    @Test
    void patientCanPayOwnExamTwiceWithoutDuplicateCharge() {
        Patient patient = patientMapper.selectOne(Wrappers.<Patient>lambdaQuery()
                .isNotNull(Patient::getUserId).last("LIMIT 1"));
        Schedule schedule = new Schedule();
        schedule.setDoctorId(1L); schedule.setDeptId(1L);
        schedule.setWorkDate(java.time.LocalDate.now().plusDays(40));
        schedule.setTimeSlot(String.format("T%08d", Math.abs(System.nanoTime() % 100000000L))); schedule.setTotalNum(10);
        schedule.setRemainNum(10); schedule.setRegFee(BigDecimal.TEN); schedule.setVersion(0);
        schedule.setStatus(1); schedule.setDeleted(0); scheduleMapper.insert(schedule);
        Registration reg = new Registration();
        reg.setRegNo("TEST-SELF-EXAM-" + System.nanoTime()); reg.setPatientId(patient.getId());
        reg.setDoctorId(1L); reg.setDeptId(schedule.getDeptId()); reg.setScheduleId(schedule.getId());
        reg.setRegFee(BigDecimal.TEN); reg.setSource(2); reg.setVisitStatus(2); reg.setActiveFlag(1);
        reg.setRegTime(LocalDateTime.now()); reg.setDeleted(0); registrationMapper.insert(reg);
        insertPaidRegistrationCharge(reg);
        ExamItem item = examItemMapper.selectOne(Wrappers.<ExamItem>lambdaQuery().last("LIMIT 1"));
        Employee assignedDoctor = employeeMapper.selectById(schedule.getDoctorId());
        var created = examService.create(new CreateExamOrderDTO(reg.getId(), null, List.of(item.getId())),
                user(assignedDoctor.getUserId(), "doctor", "doctor"));
        LoginUser owner = user(patient.getUserId(), patient.getPhone(), "patient");
        examService.paySelf(created.order().getId(), 2, owner);
        examService.paySelf(created.order().getId(), 2, owner);
        assertEquals(2, examOrderMapper.selectById(created.order().getId()).getStatus());
        assertEquals(1, chargeMapper.selectCount(Wrappers.<Charge>lambdaQuery()
                .eq(Charge::getExamOrderId, created.order().getId()).eq(Charge::getChannel, 2)));
    }

    @Test
    void samePatientCanReturnWithNewRegistrationAndReceiveAnotherPrescription() {
        Employee employee = employeeMapper.selectById(1L);
        LoginUser doctor = user(employee.getUserId(), "doctor", "doctor");
        Long regId1 = createVisitScheduleAndRegistration("01");
        Long regId2 = createVisitScheduleAndRegistration("02");
        PrescriptionDTO dto1 = prescription(regId1, "首次诊断");
        PrescriptionDTO dto2 = prescription(regId2, "复诊诊断");
        Long first = clinicService.prescribe(dto1, doctor);
        Long second = clinicService.prescribe(dto2, doctor);
        assertNotNull(first);
        assertNotNull(second);
        assertNotEquals(first, second);
        assertEquals(2, registrationMapper.selectById(regId1).getVisitStatus());
        assertEquals(2, registrationMapper.selectById(regId2).getVisitStatus());
    }

    @Test
    void patientCannotReadAnotherPatientsRecord() {
        Patient patient = patientMapper.selectOne(Wrappers.<Patient>lambdaQuery()
                .isNotNull(Patient::getUserId).last("LIMIT 1"));
        assertNotNull(patient);
        Patient other = patientMapper.selectOne(Wrappers.<Patient>lambdaQuery()
                .ne(Patient::getId, patient.getId()).last("LIMIT 1"));
        assertNotNull(other);
        LoginUser patientUser = user(patient.getUserId(), patient.getPhone(), "patient");
        assertThrows(BizException.class,
                () -> recordService.recentForPatient(other.getId(), patientUser));
        assertDoesNotThrow(() -> recordService.recentForPatient(patient.getId(), patientUser));
    }

    private LoginUser user(Long id, String username, String role) {
        return new LoginUser(id, username, username, role,
                List.of(new SimpleGrantedAuthority("ROLE_" + role)));
    }

    private Long createVisitScheduleAndRegistration(String suffix) {
        Schedule schedule = new Schedule();
        schedule.setDoctorId(1L); schedule.setDeptId(1L);
        schedule.setWorkDate(java.time.LocalDate.now().plusDays(45));
        schedule.setTimeSlot("R" + suffix + String.format("%06d", Math.abs(System.nanoTime() % 1000000L)));
        schedule.setTotalNum(10); schedule.setRemainNum(10); schedule.setRegFee(BigDecimal.TEN);
        schedule.setVersion(0); schedule.setStatus(1); schedule.setDeleted(0); scheduleMapper.insert(schedule);
        Registration reg = new Registration();
        reg.setRegNo("TEST-VISIT-" + suffix + "-" + System.nanoTime()); reg.setPatientId(1L);
        reg.setDoctorId(1L); reg.setDeptId(1L); reg.setScheduleId(schedule.getId());
        reg.setRegFee(BigDecimal.TEN); reg.setSource(1); reg.setVisitStatus(2); reg.setActiveFlag(1);
        reg.setRegTime(LocalDateTime.now()); reg.setDeleted(0); registrationMapper.insert(reg);
        insertPaidRegistrationCharge(reg);
        return reg.getId();
    }

    private void insertPaidRegistrationCharge(Registration reg) {
        Charge charge = new Charge();
        charge.setChargeNo("RGT" + System.nanoTime());
        charge.setPatientId(reg.getPatientId());
        charge.setRegId(reg.getId());
        charge.setAmount(reg.getRegFee());
        charge.setRegFee(reg.getRegFee());
        charge.setPresAmount(BigDecimal.ZERO);
        charge.setExamAmount(BigDecimal.ZERO);
        charge.setPayType(2);
        charge.setChannel(1);
        charge.setPayStatus(2);
        charge.setCashierId(2L);
        charge.setPayTime(LocalDateTime.now());
        chargeMapper.insert(charge);
    }

    private PrescriptionDTO prescription(Long regId, String diagnosis) {
        return new PrescriptionDTO(regId, diagnosis, "复诊处方", List.of(
                new PrescriptionDTO.PrescriptionItemDTO(1L, 1, "口服", "bid", 3)));
    }
}
