package com.clinic;

import com.clinic.common.BizException;
import com.clinic.module.schedule.entity.Schedule;
import com.clinic.module.schedule.mapper.ScheduleMapper;
import com.clinic.module.schedule.service.ScheduleService;
import com.clinic.module.schedule.support.ScheduleSlots;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

@SpringBootTest
@Transactional
class AllDayScheduleIntegrationTest {
    @Autowired JdbcTemplate jdbc;
    @Autowired ScheduleService scheduleService;
    @Autowired ScheduleMapper scheduleMapper;

    @Test
    void allDaySlotsCoverTwentyFourHoursAndParseBoundaries() {
        List<String> slots = ScheduleSlots.allDaySlots();
        assertEquals(24, slots.size());
        assertEquals("00:00-01:00", slots.get(0));
        assertEquals("23:00-24:00", slots.get(23));
        assertEquals(0, ScheduleSlots.startMinutes("00:00-01:00"));
        assertEquals(1440, ScheduleSlots.endMinutes("23:00-24:00"));
        assertEquals(-1, ScheduleSlots.endMinutes("M16-A"));
    }

    @Test
    void endedAndCurrentSlotsAreDistinguishedForToday() {
        LocalDate today = LocalDate.now();
        LocalDateTime now = today.atTime(21, 30);
        assertTrue(ScheduleSlots.ended("20:00-21:00", today, now));
        assertFalse(ScheduleSlots.ended("21:00-22:00", today, now));
        assertTrue(ScheduleSlots.started("21:00-22:00", today, now));
        assertFalse(ScheduleSlots.ended("22:00-23:00", today, now));
        assertFalse(ScheduleSlots.ended("23:00-24:00", today, now));
        assertTrue(ScheduleSlots.ended("23:00-24:00", today, today.plusDays(1).atTime(0, 0)));
    }

    @Test
    void disabledScheduleCannotBeRestoredByAdministrators() {
        Long deptId = jdbc.queryForObject(
                "SELECT id FROM department WHERE deleted=0 AND can_reg=1 LIMIT 1", Long.class);
        Long doctorId = jdbc.queryForObject(
                "SELECT id FROM employee WHERE emp_type=1 AND deleted=0 LIMIT 1", Long.class);
        Schedule disabled = insert(doctorId, deptId, LocalDate.now().plusDays(1), "07:30-08:30");
        disabled.setStatus(0);
        scheduleMapper.updateById(disabled);

        scheduleService.changeStatus(disabled.getId(), 1);

        assertEquals(0, jdbc.queryForObject(
                "SELECT status FROM schedule WHERE id=?", Integer.class, disabled.getId()));
    }

    @Test
    void renewalFillsTwentyFourSlotsPerFutureDayWithoutDuplicates() {
        scheduleService.renewFutureSchedules();
        scheduleService.renewFutureSchedules();
        assertEquals(24, count("""
                SELECT MIN(slot_count) FROM (
                  SELECT COUNT(*) slot_count
                  FROM employee e JOIN schedule s ON s.doctor_id=e.id AND s.deleted=0
                    AND s.work_date BETWEEN DATE_ADD(CURDATE(),INTERVAL 1 DAY)
                                        AND DATE_ADD(CURDATE(),INTERVAL 13 DAY)
                  WHERE e.emp_type=1 AND e.status=1 AND e.deleted=0
                    AND s.time_slot REGEXP '^[0-2][0-9]:00-[0-2][0-9]:00$'
                  GROUP BY e.id,s.work_date
                ) x
                """));
        assertEquals(0, count("""
                SELECT COUNT(*) FROM (
                  SELECT doctor_id,work_date,time_slot,COUNT(*) c FROM schedule
                  WHERE deleted=0 AND work_date BETWEEN CURDATE() AND DATE_ADD(CURDATE(),INTERVAL 13 DAY)
                  GROUP BY doctor_id,work_date,time_slot HAVING c>1
                ) x
                """));
    }

    @Test
    void renewalDoesNotBackfillEndedSlotsOfToday() {
        LocalDate today = LocalDate.now();
        int endedHour = LocalDateTime.now().getHour() - 1;
        assumeTrue(endedHour >= 0, "凌晨 0 点没有已结束时段，跳过");
        String endedSlot = String.format("%02d:00-%02d:00", endedHour, endedHour + 1);
        jdbc.update("DELETE FROM schedule WHERE work_date=? AND time_slot=?", today, endedSlot);
        scheduleService.renewFutureSchedules();
        assertEquals(0, count("SELECT COUNT(*) FROM schedule WHERE deleted=0 AND work_date=CURDATE()"
                + " AND time_slot='" + endedSlot + "'"));
    }

    @Test
    void nightSlotCanBeBookedWhileEndedSlotIsRejected() {
        Long deptId = jdbc.queryForObject("""
                SELECT id FROM department WHERE deleted=0 AND can_reg=1 AND status=1
                ORDER BY sort_no LIMIT 1
                """, Long.class);
        assertNotNull(deptId);
        String empNo = "AD" + Math.abs(System.nanoTime() % 1_000_000L);
        jdbc.update("""
                INSERT INTO employee (emp_no,name,gender,title,emp_type,dept_id,status,create_time,deleted)
                VALUES (?,?,1,'主治医师',1,?,1,NOW(),0)
                """, empNo, "全天时段测试医生", deptId);
        Long doctorId = jdbc.queryForObject(
                "SELECT id FROM employee WHERE emp_no=? ORDER BY id DESC LIMIT 1",
                Long.class, empNo);
        LocalDate today = LocalDate.now();
        int currentHour = LocalDateTime.now().getHour();
        assumeTrue(currentHour >= 1, "凌晨 0 点没有已结束时段，跳过");
        Schedule current = insert(doctorId, deptId, today,
                String.format("%02d:00-%02d:00", currentHour, currentHour + 1));
        Schedule ended = insert(doctorId, deptId, today,
                String.format("%02d:00-%02d:00", currentHour - 1, currentHour));
        assertThrows(BizException.class, () -> scheduleService.occupy(current.getId()));
        assertThrows(BizException.class, () -> scheduleService.occupy(ended.getId()));
    }

    @Test
    void disabledScheduleCannotBeRestoredAsBookable() {
        Long deptId = jdbc.queryForObject("""
                SELECT id FROM department WHERE deleted=0 AND can_reg=1 AND status=1
                ORDER BY sort_no LIMIT 1
                """, Long.class);
        assertNotNull(deptId);
        String empNo = "AD" + Math.abs(System.nanoTime() % 1_000_000L);
        jdbc.update("""
                INSERT INTO employee (emp_no,name,gender,title,emp_type,dept_id,status,create_time,deleted)
                VALUES (?,?,1,'主治医师',1,?,1,NOW(),0)
                """, empNo, "停用号源测试医生", deptId);
        Long doctorId = jdbc.queryForObject(
                "SELECT id FROM employee WHERE emp_no=? ORDER BY id DESC LIMIT 1",
                Long.class, empNo);
        Schedule disabled = insert(doctorId, deptId, LocalDate.now().plusDays(1), "09:00-10:00");
        jdbc.update("UPDATE schedule SET status=0 WHERE id=?", disabled.getId());

        scheduleService.changeStatus(disabled.getId(), 1);

        assertEquals(0, jdbc.queryForObject(
                "SELECT status FROM schedule WHERE id=?", Integer.class, disabled.getId()));
    }

    @Test
    void hospitalHoursAndNoticeCopyDescribeAllDayService() {
        String hours = jdbc.queryForObject(
                "SELECT service_hours FROM hospital_info WHERE deleted=0 LIMIT 1", String.class);
        assertNotNull(hours);
        assertTrue(hours.contains("00:00-24:00"));
        String summary = jdbc.queryForObject("""
                SELECT summary FROM hospital_announcement
                WHERE deleted=0 AND notice_code='ANN-HOURS' LIMIT 1
                """, String.class);
        assertNotNull(summary);
        assertTrue(summary.contains("00:00"));
    }

    private Schedule insert(Long doctorId, Long deptId, LocalDate date, String timeSlot) {
        Schedule schedule = new Schedule();
        schedule.setDoctorId(doctorId);
        schedule.setDeptId(deptId);
        schedule.setWorkDate(date);
        schedule.setTimeSlot(timeSlot);
        schedule.setTotalNum(5);
        schedule.setRemainNum(5);
        schedule.setRegFee(BigDecimal.TEN);
        schedule.setVersion(0);
        schedule.setStatus(1);
        schedule.setDeleted(0);
        scheduleMapper.insert(schedule);
        return schedule;
    }

    private int count(String sql) {
        Integer value = jdbc.queryForObject(sql, Integer.class);
        return value == null ? 0 : value;
    }
}
