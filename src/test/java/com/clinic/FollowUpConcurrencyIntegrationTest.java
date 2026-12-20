package com.clinic;

import com.clinic.module.clinic.dto.ArrangeFollowUpDTO;
import com.clinic.module.clinic.dto.FollowUpResultVO;
import com.clinic.module.clinic.service.FollowUpService;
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

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 并发安排同一原复诊必须由数据库行锁串行化，第二个请求返回已有安排而不是 500。
 * 本测试不使用测试事务，因为两个线程必须真正各自提交并发生锁等待。
 */
@SpringBootTest
class FollowUpConcurrencyIntegrationTest {
    @Autowired FollowUpService followUpService;
    @Autowired RegistrationMapper registrationMapper;
    @Autowired ScheduleMapper scheduleMapper;
    @Autowired JdbcTemplate jdbc;

    @Test
    void concurrentDuplicateArrangementReturnsExistingInsteadOfServerError() throws Exception {
        long doctorId = jdbc.queryForObject("""
                SELECT id FROM employee WHERE emp_type=1 AND status=1 AND deleted=0
                  AND user_id IS NOT NULL ORDER BY id LIMIT 1
                """, Long.class);
        long patientId = jdbc.queryForObject(
                "SELECT id FROM patient WHERE deleted=0 ORDER BY id LIMIT 1", Long.class);
        long doctorUserId = jdbc.queryForObject(
                "SELECT user_id FROM employee WHERE id=?", Long.class, doctorId);
        long deptId = jdbc.queryForObject(
                "SELECT dept_id FROM employee WHERE id=?", Long.class, doctorId);
        List<Long> scheduleIds = new ArrayList<>();
        Long originalId = null;
        try {
            Schedule originalSchedule = schedule(doctorId, deptId, 20, 3);
            Schedule firstTarget = schedule(doctorId, deptId, 22, 3);
            Schedule secondTarget = schedule(doctorId, deptId, 23, 3);
            scheduleIds.add(originalSchedule.getId());
            scheduleIds.add(firstTarget.getId());
            scheduleIds.add(secondTarget.getId());

            Registration original = new Registration();
            original.setRegNo("FC" + base(System.nanoTime()));
            original.setPatientId(patientId);
            original.setDoctorId(doctorId);
            original.setDeptId(deptId);
            original.setScheduleId(originalSchedule.getId());
            original.setRegFee(BigDecimal.TEN);
            original.setSource(1);
            original.setVisitStatus(4);
            original.setActiveFlag(1);
            original.setRegTime(LocalDateTime.now());
            original.setValidUntil(RegistrationLifecycleService.validUntil(
                    originalSchedule.getWorkDate()));
            original.setRescheduleCount(0);
            original.setCompletedTime(LocalDateTime.now());
            registrationMapper.insert(original);
            originalId = original.getId();
            long originalRegId = originalId;

            LoginUser doctor = new LoginUser(doctorUserId, "m22-concurrency-doctor",
                    "并发测试医生", "doctor",
                    List.of(new SimpleGrantedAuthority("ROLE_doctor")));
            CountDownLatch ready = new CountDownLatch(2);
            CountDownLatch start = new CountDownLatch(1);
            ExecutorService pool = Executors.newFixedThreadPool(2);
            try {
                Future<FollowUpResultVO> left = pool.submit(() -> arrange(
                        originalRegId, firstTarget.getId(), doctor, ready, start));
                Future<FollowUpResultVO> right = pool.submit(() -> arrange(
                        originalRegId, secondTarget.getId(), doctor, ready, start));
                assertTrue(ready.await(5, TimeUnit.SECONDS));
                start.countDown();
                FollowUpResultVO first = left.get(10, TimeUnit.SECONDS);
                FollowUpResultVO second = right.get(10, TimeUnit.SECONDS);
                assertEquals(first.regId(), second.regId());
                assertNotEquals(first.alreadyExisted(), second.alreadyExisted());
                assertEquals(1, jdbc.queryForObject("""
                        SELECT COUNT(*) FROM registration WHERE follow_up_of_reg_id=? AND deleted=0
                        """, Integer.class, originalRegId));
                int consumed = (int) jdbc.queryForObject("""
                        SELECT COUNT(*) FROM schedule WHERE id IN (?,?)
                          AND remain_num=total_num-1
                        """, Integer.class, firstTarget.getId(), secondTarget.getId());
                assertEquals(1, consumed);
            } finally {
                pool.shutdownNow();
            }
        } finally {
            if (originalId != null) {
                List<Long> created = jdbc.queryForList(
                        "SELECT id FROM registration WHERE follow_up_of_reg_id=?",
                        Long.class, originalId);
                List<Long> allRegs = new ArrayList<>(created);
                allRegs.add(originalId);
                String placeholders = String.join(",", java.util.Collections.nCopies(allRegs.size(), "?"));
                jdbc.update("DELETE FROM notification WHERE business_id IN (" + placeholders + ")",
                        allRegs.toArray());
                jdbc.update("DELETE FROM operation_audit_log WHERE biz_id IN (" + placeholders + ")",
                        allRegs.toArray());
                jdbc.update("DELETE FROM charge WHERE reg_id IN (" + placeholders + ")",
                        allRegs.toArray());
                jdbc.update("DELETE FROM registration WHERE id IN (" + placeholders + ")",
                        allRegs.toArray());
            }
            for (Long scheduleId : scheduleIds) {
                jdbc.update("DELETE FROM schedule WHERE id=?", scheduleId);
            }
        }
    }

    private FollowUpResultVO arrange(Long originalId, Long targetScheduleId, LoginUser doctor,
                                     CountDownLatch ready, CountDownLatch start) throws Exception {
        ready.countDown();
        start.await(5, TimeUnit.SECONDS);
        return followUpService.arrange(originalId,
                new ArrangeFollowUpDTO(targetScheduleId, "并发唯一性验证"), doctor);
    }

    private Schedule schedule(long doctorId, long deptId, int dayOffset, int total) {
        Schedule schedule = new Schedule();
        schedule.setDoctorId(doctorId);
        schedule.setDeptId(deptId);
        schedule.setWorkDate(LocalDate.now().plusDays(dayOffset));
        schedule.setTimeSlot("22:" + String.format("%02d", (int) (System.nanoTime() % 59)) + "-22:59");
        schedule.setTotalNum(total);
        schedule.setRemainNum(total);
        schedule.setRegFee(BigDecimal.TEN);
        schedule.setVersion(0);
        schedule.setStatus(1);
        scheduleMapper.insert(schedule);
        return schedule;
    }

    private String base(long value) {
        return Long.toString(Math.abs(value), 36).toUpperCase();
    }
}
