package com.clinic;

import com.clinic.common.BizException;
import com.clinic.module.dashboard.service.DashboardService;
import com.clinic.module.patient.service.PatientExperienceService;
import com.clinic.module.portal.service.PublicPortalService;
import com.clinic.module.registration.service.RegistrationService;
import com.clinic.module.report.service.ReportService;
import com.clinic.module.schedule.service.ScheduleService;
import com.clinic.security.LoginUser;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Transactional
class PortalConsistencyRegressionIntegrationTest {
    @Autowired JdbcTemplate jdbc;
    @Autowired RegistrationService registrations;
    @Autowired DashboardService dashboard;
    @Autowired ScheduleService schedules;
    @Autowired PatientExperienceService patients;
    @Autowired PublicPortalService portal;
    @Autowired ReportService reports;

    @Test
    void registrationSummaryListAndAdminUseTheSameScopeIncludingCancelledOrders() {
        jdbc.update("UPDATE registration SET visit_status=5 WHERE id=?", todayRegistrationId());
        assertTodayRegistrationTotals(LocalDate.now());
    }

    @Test
    void registrationCountsExcludeDeletedSchedules() {
        jdbc.update("UPDATE schedule SET deleted=1 WHERE id=(SELECT schedule_id FROM registration WHERE id=?)",
                todayRegistrationId());
        assertTodayRegistrationTotals(LocalDate.now());
    }

    private Long todayRegistrationId() {
        return jdbc.queryForObject("""
                SELECT r.id FROM registration r JOIN schedule s ON s.id=r.schedule_id
                WHERE r.deleted=0 AND s.deleted=0 AND s.work_date=CURDATE() LIMIT 1
                """, Long.class);
    }

    private void assertTodayRegistrationTotals(LocalDate today) {
        long total = registrations.page(1, 500, null, null, today, false, false).getTotal();
        assertEquals(total, ((Number) registrations.summary(today).get("total")).longValue());
        assertEquals(total, Long.parseLong(dashboard.card(login("admin"), "admin-registrations-today").value()));
        assertEquals(total, reports.overview().todayVisits());
    }

    @Test
    void outdatedDepartmentScheduleCannotBeDisplayedOrBookedAfterDoctorTransfer() {
        var slot = jdbc.queryForMap("""
                SELECT s.id,s.doctor_id,s.dept_id,s.work_date FROM schedule s
                JOIN employee e ON e.id=s.doctor_id AND e.dept_id=s.dept_id
                WHERE s.deleted=0 AND s.status=1 AND s.remain_num>0 AND s.work_date>CURDATE()
                ORDER BY s.id LIMIT 1
                """);
        long scheduleId = ((Number) slot.get("id")).longValue();
        long doctorId = ((Number) slot.get("doctor_id")).longValue();
        long departmentId = ((Number) slot.get("dept_id")).longValue();
        LocalDate date = LocalDate.parse(slot.get("work_date").toString());
        jdbc.update("UPDATE employee SET dept_id=(SELECT MIN(id) FROM department WHERE id<>?) WHERE id=?",
                departmentId, doctorId);
        assertFalse(schedules.available(departmentId, date).stream().anyMatch(doctor -> doctor.doctorId() == doctorId));
        assertThrows(BizException.class, () -> schedules.occupy(scheduleId));
    }

    @Test
    void scheduleManagementStartsFromTodayAndSortsChronologically() {
        var rows = schedules.page(1, 200, null, null, null, null).getRecords();
        assertFalse(rows.isEmpty());
        for (int index = 0; index < rows.size(); index++) {
            var current = rows.get(index);
            assertFalse(current.workDate().isBefore(LocalDate.now()));
            if (index > 0) {
                var previous = rows.get(index - 1);
                assertTrue(previous.workDate().isBefore(current.workDate())
                        || previous.workDate().equals(current.workDate())
                        && previous.timeSlot().compareTo(current.timeSlot()) <= 0);
            }
        }
    }

    @Test
    void portalDepartmentsAndDoctorAffiliationsMatchCanonicalBasicData() {
        long expected = jdbc.queryForObject("""
                SELECT COUNT(*) FROM department WHERE deleted=0 AND status=1 AND can_reg=1
                """, Long.class);
        assertEquals(expected, portal.departments().size());
        for (var doctor : portal.doctors()) {
            String expectedDepartment = jdbc.queryForObject("""
                    SELECT d.dept_name FROM employee e JOIN department d ON d.id=e.dept_id WHERE e.id=?
                    """, String.class, doctor.id());
            assertEquals(expectedDepartment, doctor.deptName());
        }
    }

    @Test
    void identitySupplementIsPersistedAndProtectsOtherPatientsAndRegisteredIdentity() {
        LoginUser user = login("13900000001");
        Long patientId = jdbc.queryForObject(
                "SELECT id FROM patient WHERE user_id=? AND deleted=0 LIMIT 1", Long.class, user.getId());
        String idCard = "11010519491231002X";
        jdbc.update("UPDATE patient SET id_card=NULL WHERE id_card=?", idCard);
        jdbc.update("UPDATE patient SET id_card=NULL,birthday='1949-12-31' WHERE id=?", patientId);
        assertThrows(BizException.class, () -> patients.supplementIdentity(patientId, "110105194912310021", user));
        patients.supplementIdentity(patientId, idCard, user);
        assertEquals(idCard, jdbc.queryForObject("SELECT id_card FROM patient WHERE id=?", String.class, patientId));
        assertThrows(BizException.class, () -> patients.supplementIdentity(patientId, idCard, user));
        assertThrows(BizException.class, () -> patients.supplementIdentity(-1L, idCard, user));
        var own = patients.family(user).stream()
                .filter(item -> ((Number) item.get("patientId")).longValue() == patientId).findFirst().orElseThrow();
        assertEquals("13900000001", own.get("loginPhone"));
        assertTrue(own.containsKey("contactPhone"));
    }

    private LoginUser login(String username) {
        var row = jdbc.queryForMap("""
                SELECT u.id,u.real_name,r.role_code FROM sys_user u
                JOIN sys_role r ON r.id=u.role_id WHERE u.username=? AND u.deleted=0 LIMIT 1
                """, username);
        String role = row.get("role_code").toString();
        return new LoginUser(((Number) row.get("id")).longValue(), username,
                row.get("real_name").toString(), role, List.of(new SimpleGrantedAuthority("ROLE_" + role)));
    }
}
