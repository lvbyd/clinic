package com.clinic;

import com.clinic.common.BizException;
import com.clinic.module.auth.dto.LoginDTO;
import com.clinic.module.auth.service.AuthService;
import com.clinic.module.schedule.service.ScheduleService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Transactional
class DemoSeedExpansionIntegrationTest {
    private static final String DEMO_HASH =
            "$2a$10$4l6AP/icorq1hAJepnecleA7EKafKDA9tGzGdhiQ427xjAogAmyYC";

    @Autowired JdbcTemplate jdbc;
    @Autowired AuthService authService;
    @Autowired ScheduleService scheduleService;

    @Test
    void departmentsAndDoctorsMeetExpandedCountsAndEveryClinicalDeptIsCovered() {
        assertEquals(23, count("SELECT COUNT(*) FROM department WHERE deleted=0"));
        assertEquals(20, count("SELECT COUNT(*) FROM department WHERE deleted=0 AND can_reg=1"));
        assertEquals(3, count("SELECT COUNT(*) FROM department WHERE deleted=0 AND can_reg=0"));
        assertEquals(41, count("SELECT COUNT(*) FROM employee WHERE emp_type=1 AND deleted=0"));
        assertEquals(29, count("""
                SELECT COUNT(*) FROM employee
                WHERE emp_type=1 AND deleted=0 AND create_by='m23'
                """));
        assertEquals(0, count("""
                SELECT COUNT(*) FROM (
                  SELECT d.id FROM department d
                  LEFT JOIN employee e ON e.dept_id=d.id AND e.emp_type=1 AND e.status=1 AND e.deleted=0
                  WHERE d.can_reg=1 AND d.deleted=0
                  GROUP BY d.id HAVING COUNT(e.id)<2
                ) x
                """));
        assertEquals(List.of("内科", "心血管内科", "呼吸内科", "消化内科", "内分泌科",
                        "神经内科", "骨科", "皮肤科", "眼科", "耳鼻喉科", "泌尿外科", "心理科", "预防保健科"),
                jdbc.queryForList("""
                        SELECT dept_name FROM department
                        WHERE dept_code IN ('NK','XXG','HXK','XHK','NFMK','SJNK','GKK','PFK','YKK','EBHK','MNWK','XLK','YFBJK')
                        ORDER BY sort_no
                        """, String.class));
    }

    @Test
    void numberedDoctorAccountsAreContinuousBoundAndOldNamesAreGone() {
        Set<String> usernames = jdbc.queryForList("""
                SELECT username FROM sys_user WHERE deleted=0 AND username REGEXP '^doctor[0-9]+$'
                """, String.class).stream().collect(Collectors.toSet());
        Set<String> expected = java.util.stream.IntStream.rangeClosed(1, 41)
                .mapToObj(number -> "doctor" + number).collect(Collectors.toSet());
        assertEquals(expected, usernames);
        assertEquals(0, count("SELECT COUNT(*) FROM sys_user WHERE username='doctor'"));
        assertEquals(0, count("SELECT COUNT(*) FROM sys_user WHERE username REGEXP '^doc[0-9][0-9]$'"));
        assertEquals(41, count("""
                SELECT COUNT(*) FROM sys_user u JOIN sys_role r ON r.id=u.role_id
                WHERE u.deleted=0 AND u.username REGEXP '^doctor[0-9]+$' AND r.role_code='doctor'
                """));
        assertEquals(20, count("""
                SELECT COUNT(DISTINCT d.id) FROM department d
                JOIN employee e ON e.dept_id=d.id AND e.emp_type=1 AND e.deleted=0
                JOIN sys_user u ON u.id=e.user_id AND u.deleted=0
                WHERE d.deleted=0 AND d.can_reg=1
                  AND u.username REGEXP '^doctor[0-9]+$'
                """));
        assertEquals("D004", jdbc.queryForObject("""
                SELECT e.emp_no FROM employee e JOIN sys_user u ON u.id=e.user_id WHERE u.username='doctor4'
                """, String.class));
        assertEquals("D001", jdbc.queryForObject("""
                SELECT e.emp_no FROM employee e JOIN sys_user u ON u.id=e.user_id WHERE u.username='doctor1'
                """, String.class));
        assertEquals("D041", jdbc.queryForObject("""
                SELECT e.emp_no FROM employee e JOIN sys_user u ON u.id=e.user_id WHERE u.username='doctor41'
                """, String.class));
        assertEquals(41, count("""
                SELECT COUNT(*) FROM employee e JOIN sys_user u ON u.id=e.user_id
                WHERE e.emp_type=1 AND e.status=1 AND e.deleted=0 AND u.deleted=0
                  AND u.username REGEXP '^doctor[0-9]+$'
                  AND e.emp_no=CONCAT('D',LPAD(CAST(SUBSTRING(u.username,7) AS UNSIGNED),3,'0'))
                """));
        assertEquals(40, count("""
                SELECT COUNT(*) FROM sys_user WHERE username REGEXP '^doctor[0-9]+$'
                  AND password='$2a$10$4l6AP/icorq1hAJepnecleA7EKafKDA9tGzGdhiQ427xjAogAmyYC'
                """));
        assertEquals("$2a$10$Nj2X9q/CU.K0t74ImC0sS..9recSxK.blTIyiPnTEhzkqtcHNOjty",
                jdbc.queryForObject("""
                        SELECT password FROM sys_user WHERE username='doctor4'
                        """, String.class));
        assertEquals(41, count("""
                SELECT COUNT(*) FROM sys_user u JOIN employee e ON e.user_id=u.id AND e.emp_type=1
                WHERE u.username REGEXP '^doctor[0-9]+$'
                """));
    }

    @Test
    void patientAccountsUsePhoneNumbersTwoThroughTenAndAnExistingPhoneOneAccount() {
        assertEquals(10, count("""
                SELECT COUNT(*) FROM sys_user u JOIN sys_role r ON r.id=u.role_id
                WHERE u.deleted=0 AND u.username REGEXP '^139000000(0[1-9]|10)$' AND r.role_code='patient'
                """));
        assertEquals(10, count("""
                SELECT COUNT(DISTINCT u.id) FROM sys_user u JOIN patient p ON p.user_id=u.id AND p.deleted=0
                WHERE u.username REGEXP '^139000000(0[1-9]|10)$'
                """));
        assertEquals(0, count("SELECT COUNT(*) FROM sys_user WHERE username REGEXP '^patient[0-9]+$'"));
        assertEquals(9, count("""
                SELECT COUNT(*) FROM sys_user WHERE username REGEXP '^139000000(0[2-9]|10)$'
                  AND password='$2a$10$4l6AP/icorq1hAJepnecleA7EKafKDA9tGzGdhiQ427xjAogAmyYC'
                """));
        assertEquals(3, count("""
                SELECT COUNT(*) FROM patient WHERE phone BETWEEN '13900000101' AND '13900000110'
                  AND allergy_history IS NOT NULL AND allergy_history<>''
                """));
        assertEquals(34, count("""
                SELECT TIMESTAMPDIFF(YEAR,birthday,CURDATE()) FROM patient WHERE phone='13900000106'
                """));
        assertEquals(2, count("""
                SELECT gender FROM patient WHERE phone='13900000106'
                """));
        assertEquals("赵婉清", jdbc.queryForObject(
                "SELECT name FROM patient WHERE phone='13900000106'", String.class));
        assertTrue(count("""
                SELECT COUNT(*) FROM (
                  SELECT TIMESTAMPDIFF(YEAR,birthday,CURDATE()) age
                  FROM patient WHERE phone BETWEEN '13900000101' AND '13900000110'
                ) x WHERE age>=60
                """) >= 3);
    }

    @Test
    void phonePatientUsernamesAndNumberedDoctorsCanLoginWithDefaultPassword() {
        assertEquals("doctor", authService.login(new LoginDTO("doctor1", "123456")).user().roleCode());
        assertEquals("doctor", authService.login(new LoginDTO("doctor4", "123456")).user().roleCode());
        assertEquals("doctor", authService.login(new LoginDTO("doctor41", "123456")).user().roleCode());
        for (int index = 1; index <= 10; index++) {
            String username = "139000000" + String.format("%02d", index);
            assertEquals("patient", authService.login(new LoginDTO(username, "123456")).user().roleCode(),
                    username + " 应可使用演示密码登录");
        }
        assertThrows(BizException.class, () -> authService.login(new LoginDTO("13900000002", "wrong-password")));
    }

    @Test
    void newDoctorsHaveFourteenFutureDaysAndOnlyThreePatientsHaveHistory() {
        scheduleService.renewFutureSchedules();
        scheduleService.renewFutureSchedules();
        assertEquals(14, count("""
                SELECT MIN(days) FROM (
                  SELECT COUNT(DISTINCT s.work_date) days
                  FROM employee e JOIN schedule s ON s.doctor_id=e.id AND s.deleted=0
                    AND s.work_date BETWEEN CURDATE() AND DATE_ADD(CURDATE(),INTERVAL 13 DAY)
                  WHERE e.create_by='m23' AND e.emp_type=1 AND e.deleted=0
                  GROUP BY e.id
                ) x
                """));
        assertEquals(14, count("""
                SELECT MAX(days) FROM (
                  SELECT COUNT(DISTINCT s.work_date) days
                  FROM employee e JOIN schedule s ON s.doctor_id=e.id AND s.deleted=0
                    AND s.work_date BETWEEN CURDATE() AND DATE_ADD(CURDATE(),INTERVAL 13 DAY)
                  WHERE e.create_by='m23' AND e.emp_type=1 AND e.deleted=0
                  GROUP BY e.id
                ) x
                """));
        assertEquals(24, count("""
                SELECT MIN(slot_count) FROM (
                  SELECT COUNT(*) slot_count
                  FROM employee e JOIN schedule s ON s.doctor_id=e.id AND s.deleted=0
                    AND s.work_date BETWEEN DATE_ADD(CURDATE(),INTERVAL 1 DAY)
                                        AND DATE_ADD(CURDATE(),INTERVAL 13 DAY)
                  WHERE e.create_by='m23' AND e.emp_type=1 AND e.deleted=0
                  GROUP BY e.id,s.work_date
                ) x
                """));
        assertEquals(24, count("""
                SELECT MAX(slot_count) FROM (
                  SELECT COUNT(*) slot_count
                  FROM employee e JOIN schedule s ON s.doctor_id=e.id AND s.deleted=0
                    AND s.work_date BETWEEN DATE_ADD(CURDATE(),INTERVAL 1 DAY)
                                        AND DATE_ADD(CURDATE(),INTERVAL 13 DAY)
                  WHERE e.create_by='m23' AND e.emp_type=1 AND e.deleted=0
                  GROUP BY e.id,s.work_date
                ) x
                """));
        assertEquals(0, count("""
                SELECT COUNT(*) FROM (
                  SELECT s.doctor_id,s.work_date,s.time_slot,COUNT(*) c
                  FROM schedule s WHERE s.deleted=0
                    AND s.work_date BETWEEN CURDATE() AND DATE_ADD(CURDATE(),INTERVAL 13 DAY)
                  GROUP BY s.doctor_id,s.work_date,s.time_slot HAVING c>1
                ) x
                """));
        assertEquals(3, count("""
                SELECT COUNT(*) FROM patient p
                WHERE p.phone IN ('13900000101','13900000102','13900000108')
                  AND EXISTS (SELECT 1 FROM medical_record m WHERE m.patient_id=p.id AND m.status=2)
                  AND EXISTS (SELECT 1 FROM exam_order e WHERE e.patient_id=p.id AND e.status=4)
                """));
        assertEquals(2, count("""
                SELECT COUNT(*) FROM medical_record m JOIN patient p ON p.id=m.patient_id
                WHERE p.phone IN ('13900000102','13900000108')
                  AND m.allergy_snapshot=p.allergy_history
                """));
        assertEquals(0, count("""
                SELECT COUNT(*) FROM registration r JOIN patient p ON p.id=r.patient_id
                WHERE p.phone IN ('13900000103','13900000104','13900000105','13900000106',
                                  '13900000107','13900000109')
                """));
        assertNotEquals("123456", jdbc.queryForObject(
                "SELECT password FROM sys_user WHERE username='13900000002'", String.class));
        assertEquals(DEMO_HASH, jdbc.queryForObject(
                "SELECT password FROM sys_user WHERE username='13900000002'", String.class));
    }

    private int count(String sql) {
        Integer value = jdbc.queryForObject(sql, Integer.class);
        return value == null ? 0 : value;
    }
}
