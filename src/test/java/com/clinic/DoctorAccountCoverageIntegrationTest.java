package com.clinic;

import com.clinic.common.BizException;
import com.clinic.common.ErrorCode;
import com.clinic.module.auth.dto.LoginDTO;
import com.clinic.module.auth.dto.LoginVO;
import com.clinic.module.auth.service.AuthService;
import com.clinic.module.charge.dto.RegistrationChargeVO;
import com.clinic.module.clinic.service.ClinicService;
import com.clinic.module.patient.service.PatientExperienceService;
import com.clinic.module.patient.service.PatientPortalService;
import com.clinic.module.patient.support.PatientContext;
import com.clinic.module.registration.dto.RegistrationVO;
import com.clinic.module.schedule.entity.Schedule;
import com.clinic.module.schedule.mapper.ScheduleMapper;
import com.clinic.security.LoginUser;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
@Transactional
class DoctorAccountCoverageIntegrationTest {

    private static final String DEMO_HASH =
            "$2a$10$4l6AP/icorq1hAJepnecleA7EKafKDA9tGzGdhiQ427xjAogAmyYC";

    @Autowired JdbcTemplate jdbc;
    @Autowired AuthService authService;
    @Autowired PasswordEncoder passwordEncoder;
    @Autowired PatientPortalService patientPortalService;
    @Autowired PatientExperienceService patientExperienceService;
    @Autowired ClinicService clinicService;
    @Autowired ScheduleMapper scheduleMapper;

    @Test
    void allActiveClinicalDoctorsHaveContinuousBoundAccountsAndCorrectIdentity() {
        assertEquals(41, count("""
                SELECT COUNT(*) FROM employee e
                JOIN sys_user u ON u.id=e.user_id
                JOIN sys_role r ON r.id=u.role_id
                WHERE e.emp_type=1 AND e.status=1 AND e.deleted=0
                  AND u.deleted=0 AND u.status=1 AND r.role_code='doctor'
                """));
        assertEquals(41, count("""
                SELECT COUNT(DISTINCT u.id) FROM employee e
                JOIN sys_user u ON u.id=e.user_id
                WHERE e.emp_type=1 AND e.status=1 AND e.deleted=0 AND u.deleted=0
                """));
        assertEquals(0, count("SELECT COUNT(*) FROM sys_user WHERE username='doctor'"));
        assertEquals(0, count("""
                SELECT COUNT(*) FROM employee e
                JOIN sys_user u ON u.id=e.user_id
                WHERE e.emp_type=1 AND e.status=1 AND e.deleted=0
                  AND (u.real_name<>e.name OR NOT (u.phone<=>e.phone))
                """));
        assertEquals(0, count("""
                SELECT COUNT(*) FROM employee e
                JOIN sys_user u ON u.id=e.user_id
                WHERE e.emp_type=1 AND e.status=1 AND e.deleted=0
                  AND e.emp_no<>CONCAT('D',LPAD(CAST(SUBSTRING(u.username,7) AS UNSIGNED),3,'0'))
                """));

        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT u.username,e.emp_no,e.name,u.real_name,e.phone,u.id user_id,
                       e.user_id employee_user_id
                FROM employee e
                JOIN department d ON d.id=e.dept_id
                JOIN sys_user u ON u.id=e.user_id
                JOIN sys_role r ON r.id=u.role_id
                WHERE e.emp_type=1 AND e.status=1 AND e.deleted=0
                  AND u.deleted=0 AND u.status=1 AND r.role_code='doctor'
                ORDER BY d.sort_no,
                         CASE e.title
                           WHEN '主任医师' THEN 1
                           WHEN '副主任医师' THEN 2
                           WHEN '主治医师' THEN 3
                           WHEN '住院医师' THEN 4
                           ELSE 9
                         END,
                         e.id
                """);
        assertEquals(41, rows.size());
        for (int index = 0; index < rows.size(); index++) {
            Map<String, Object> row = rows.get(index);
            String username = "doctor" + (index + 1);
            String empNo = String.format("D%03d", index + 1);
            assertEquals(username, row.get("username"));
            assertEquals(empNo, row.get("emp_no"));
            assertEquals(row.get("name"), row.get("real_name"));
            assertEquals(((Number) row.get("user_id")).longValue(),
                    ((Number) row.get("employee_user_id")).longValue());
        }

        assertMapping("doctor1", "D001", "林晓峰");
        assertMapping("doctor4", "D004", "王建国");
        assertMapping("doctor7", "D007", "高远");
        assertMapping("doctor41", "D041", "邓凯文");

        Map<String, Object> originalDoctor = jdbc.queryForMap("""
                SELECT u.id,u.username,u.password,u.create_by,e.emp_no,e.user_id
                FROM sys_user u JOIN employee e ON e.user_id=u.id
                WHERE e.emp_no='D004'
                """);
        assertEquals(2L, ((Number) originalDoctor.get("id")).longValue());
        assertEquals("doctor4", originalDoctor.get("username"));
        assertEquals("$2a$10$Nj2X9q/CU.K0t74ImC0sS..9recSxK.blTIyiPnTEhzkqtcHNOjty",
                originalDoctor.get("password"));
        assertEquals("system", originalDoctor.get("create_by"));
        assertEquals("D004", originalDoctor.get("emp_no"));

        Map<String, Object> createdDoctor = jdbc.queryForMap("""
                SELECT u.password,u.create_by
                FROM sys_user u JOIN employee e ON e.user_id=u.id
                WHERE u.username='doctor41'
                """);
        assertEquals("m29", createdDoctor.get("create_by"));
        assertTrue(passwordEncoder.matches("123456", String.valueOf(createdDoctor.get("password"))));
    }

    @Test
    void numberedAndUniqueNameDoctorLoginsWorkWhileOldOrNonDoctorNamesAreRejected() {
        assertLogin("doctor1", "doctor1", "林晓峰");
        assertLogin("林晓峰", "doctor1", "林晓峰");
        assertLogin("doctor4", "doctor4", "王建国");
        assertLogin("doctor41", "doctor41", "邓凯文");

        BizException oldName = assertThrows(BizException.class,
                () -> authService.login(new LoginDTO("doctor", "123456")));
        assertEquals(ErrorCode.LOGIN_FAILED, oldName.getErrorCode());
        assertTrue(oldName.getMessage().contains("账号 doctor 不存在"));

        BizException nonDoctor = assertThrows(BizException.class,
                () -> authService.login(new LoginDTO("陈国强", "123456")));
        assertEquals(ErrorCode.BIZ_ERROR, nonDoctor.getErrorCode());
        assertTrue(nonDoctor.getMessage().contains("仅医生账号支持姓名登录"));
    }

    @Test
    void duplicateDoctorNamesRequireNumberedLogin() {
        Long doctorRoleId = jdbc.queryForObject(
                "SELECT id FROM sys_role WHERE role_code='doctor' LIMIT 1", Long.class);
        String username = "duplicate_doctor_" + System.nanoTime();
        jdbc.update("""
                INSERT INTO sys_user(username,password,real_name,phone,role_id,status,create_by,deleted)
                VALUES (?,?,?,?,?,1,'test',0)
                """, username, DEMO_HASH, "林晓峰", "19999999991", doctorRoleId);

        BizException duplicate = assertThrows(BizException.class,
                () -> authService.login(new LoginDTO("林晓峰", "123456")));
        assertEquals(ErrorCode.BIZ_ERROR, duplicate.getErrorCode());
        assertTrue(duplicate.getMessage().contains("同名"));
        assertTrue(duplicate.getMessage().contains("doctorN"));
    }

    @Test
    void newlyCreatedDoctorCanCompleteRegistrationPaymentCheckinAndStartVisit() {
        PatientContext.clear();
        try {
            LoginVO patientLogin = authService.login(new LoginDTO("13900000002", "123456"));
            LoginVO doctorLogin = authService.login(new LoginDTO("doctor41", "123456"));
            LoginUser patientUser = loginUser(patientLogin, "patient");
            LoginUser doctorUser = loginUser(doctorLogin, "doctor");

            Map<String, Object> doctor = jdbc.queryForMap("""
                    SELECT e.id,e.dept_id FROM employee e
                    JOIN sys_user u ON u.id=e.user_id
                    WHERE u.username='doctor41'
                    """);
            long doctorId = ((Number) doctor.get("id")).longValue();
            long deptId = ((Number) doctor.get("dept_id")).longValue();

            Schedule schedule = new Schedule();
            schedule.setDoctorId(doctorId);
            schedule.setDeptId(deptId);
            schedule.setWorkDate(LocalDate.now());
            schedule.setTimeSlot(String.format("M29%013d", Math.abs(System.nanoTime() % 10_000_000_000_000L)));
            schedule.setTotalNum(2);
            schedule.setRemainNum(2);
            schedule.setRegFee(BigDecimal.TEN);
            schedule.setVersion(0);
            schedule.setStatus(1);
            schedule.setCreateBy("test");
            schedule.setDeleted(0);
            scheduleMapper.insert(schedule);
            assertNotNull(schedule.getId());

            RegistrationVO registration = patientPortalService.createRegistration(schedule.getId(), patientUser);
            assertEquals(doctorId, registration.doctorId());

            RegistrationChargeVO registrationCharge = patientPortalService
                    .pendingRegistrationCharges(patientUser).stream()
                    .filter(item -> registration.id().equals(item.regId()))
                    .findFirst()
                    .orElseThrow();
            assertNotNull(patientPortalService.payRegistrationCharge(
                    registrationCharge.chargeId(), 2, patientUser));

            Map<String, Object> queue = patientExperienceService.checkin(registration.id(), patientUser);
            assertNotNull(queue);
            assertEquals(1, count("""
                    SELECT COUNT(*) FROM registration
                    WHERE id=? AND checkin_time IS NOT NULL AND valid_until IS NOT NULL
                    """, registration.id()));

            clinicService.start(registration.id(), doctorUser);

            assertEquals(2, count(
                    "SELECT visit_status FROM registration WHERE id=?", registration.id()));
            var visit = clinicService.visit(registration.id(), doctorUser);
            assertTrue(visit.canManage());
            assertEquals("doctor41", doctorLogin.user().username());
            assertEquals("邓凯文", doctorLogin.user().realName());
        } finally {
            PatientContext.clear();
        }
    }

    private void assertLogin(String loginName, String expectedUsername, String expectedRealName) {
        LoginVO login = authService.login(new LoginDTO(loginName, "123456"));
        assertEquals(expectedUsername, login.user().username());
        assertEquals(expectedRealName, login.user().realName());
        assertEquals("doctor", login.user().roleCode());
        assertFalse(login.user().permissions().isEmpty());
        assertNotNull(login.token());
    }

    private void assertMapping(String username, String empNo, String name) {
        Map<String, Object> row = jdbc.queryForMap("""
                SELECT e.emp_no,e.name,u.real_name
                FROM sys_user u JOIN employee e ON e.user_id=u.id
                WHERE u.username=?
                """, username);
        assertEquals(empNo, row.get("emp_no"));
        assertEquals(name, row.get("name"));
        assertEquals(name, row.get("real_name"));
    }

    private LoginUser loginUser(LoginVO login, String roleCode) {
        return new LoginUser(
                login.user().id(),
                login.user().username(),
                login.user().realName(),
                roleCode,
                List.of(new SimpleGrantedAuthority("ROLE_" + roleCode)));
    }

    private int count(String sql, Object... args) {
        Integer value = jdbc.queryForObject(sql, Integer.class, args);
        return value == null ? 0 : value;
    }
}
