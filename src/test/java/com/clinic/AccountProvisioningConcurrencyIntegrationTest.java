package com.clinic;

import com.clinic.common.BizException;
import com.clinic.module.system.dto.CreateUserDTO;
import com.clinic.module.system.dto.CreateUserVO;
import com.clinic.module.system.service.SystemManageService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;

import java.sql.PreparedStatement;
import java.sql.Statement;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
class AccountProvisioningConcurrencyIntegrationTest {

    @Autowired JdbcTemplate jdbc;
    @Autowired SystemManageService systemManageService;

    @Test
    void concurrentCreateWithSamePhoneLeavesSingleAccountAndFriendlyRejection() throws Exception {
        String suffix = uniqueDigits();
        String phone = "139" + suffix;
        String usernameA = "conc_phone_a_" + suffix;
        String usernameB = "conc_phone_b_" + suffix;
        long employeeA = insertEmployee("TCA" + suffix, "并发医生甲", "1398" + suffix.substring(0, 7));
        long employeeB = insertEmployee("TCB" + suffix, "并发医生乙", "1399" + suffix.substring(0, 7));
        try {
            List<Object> results = runConcurrently(
                    () -> systemManageService.createUser(new CreateUserDTO(
                            usernameA, null, phone, roleId("doctor"), null, employeeA), adminId()),
                    () -> systemManageService.createUser(new CreateUserDTO(
                            usernameB, null, phone, roleId("doctor"), null, employeeB), adminId()));
            long success = results.stream().filter(CreateUserVO.class::isInstance).count();
            assertEquals(1, success, "并发使用同一手机号只能成功一个");
            BizException rejected = results.stream()
                    .filter(BizException.class::isInstance)
                    .map(BizException.class::cast)
                    .findFirst()
                    .orElseThrow(() -> new AssertionError("并发冲突应返回友好业务异常: " + results));
            assertTrue(rejected.getMessage().contains("手机号") || rejected.getMessage().contains("已被占用"),
                    "并发手机号冲突提示不明确: " + rejected.getMessage());
            assertEquals(1, count("SELECT COUNT(*) FROM sys_user WHERE phone=? AND deleted=0", phone));
            assertEquals(1, count("""
                    SELECT COUNT(*) FROM employee WHERE id IN (?,?) AND user_id IS NOT NULL
                    """, employeeA, employeeB));
            assertEquals(1, count("""
                    SELECT COUNT(*) FROM operation_audit_log
                    WHERE action_code='USER_CREATE_BLOCKED' AND biz_no IN (?,?)
                    """, usernameA, usernameB));
        } finally {
            cleanupUsersAndLogs(List.of(usernameA, usernameB), List.of(employeeA, employeeB));
        }
    }

    @Test
    void concurrentBindOfSameEmployeeLeavesSingleBindingAndCleansOrphanAccount() throws Exception {
        String suffix = uniqueDigits();
        String usernameA = "conc_emp_a_" + suffix;
        String usernameB = "conc_emp_b_" + suffix;
        String phoneA = "1396" + suffix.substring(0, 7);
        String phoneB = "1397" + suffix.substring(0, 7);
        long employeeId = insertEmployee("TCE" + suffix, "并发绑定医生", "1395" + suffix.substring(0, 7));
        try {
            List<Object> results = runConcurrently(
                    () -> systemManageService.createUser(new CreateUserDTO(
                            usernameA, null, phoneA, roleId("doctor"), null, employeeId), adminId()),
                    () -> systemManageService.createUser(new CreateUserDTO(
                            usernameB, null, phoneB, roleId("doctor"), null, employeeId), adminId()));
            List<CreateUserVO> successes = results.stream()
                    .filter(CreateUserVO.class::isInstance)
                    .map(CreateUserVO.class::cast)
                    .toList();
            assertEquals(1, successes.size(), "并发绑定同一职工只能成功一个");
            assertEquals(2, results.size());
            assertTrue(results.stream().anyMatch(BizException.class::isInstance));
            Long boundUserId = jdbc.queryForObject(
                    "SELECT user_id FROM employee WHERE id=?", Long.class, employeeId);
            assertEquals(successes.get(0).id(), boundUserId);
            assertEquals(1, count("SELECT COUNT(*) FROM sys_user WHERE username IN (?,?)", usernameA, usernameB));
            assertEquals(0, count("SELECT COUNT(*) FROM sys_user WHERE username IN (?,?) AND id<>?",
                    usernameA, usernameB, boundUserId));
        } finally {
            cleanupUsersAndLogs(List.of(usernameA, usernameB), List.of(employeeId));
        }
    }

    private List<Object> runConcurrently(Callable<?> first, Callable<?> second) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            Future<Object> futureA = pool.submit(() -> capture(start, first));
            Future<Object> futureB = pool.submit(() -> capture(start, second));
            start.countDown();
            return List.of(futureA.get(30, TimeUnit.SECONDS), futureB.get(30, TimeUnit.SECONDS));
        } finally {
            pool.shutdownNow();
        }
    }

    private Object capture(CountDownLatch start, Callable<?> action) throws Exception {
        start.await(15, TimeUnit.SECONDS);
        try {
            return action.call();
        } catch (Throwable throwable) {
            return throwable;
        }
    }

    private long insertEmployee(String empNo, String name, String phone) {
        Long deptId = jdbc.queryForObject("SELECT id FROM department WHERE deleted=0 ORDER BY id LIMIT 1", Long.class);
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            PreparedStatement ps = connection.prepareStatement("""
                    INSERT INTO employee (emp_no,name,gender,title,emp_type,dept_id,specialty,phone,status,
                                          create_time,update_time,create_by,deleted)
                    VALUES (?,?,1,'主治医师',1,?,?,?,1,NOW(),NOW(),'test',0)
                    """, Statement.RETURN_GENERATED_KEYS);
            ps.setString(1, empNo);
            ps.setString(2, name);
            ps.setLong(3, deptId);
            ps.setString(4, "并发测试");
            ps.setString(5, phone);
            return ps;
        }, keyHolder);
        return keyHolder.getKey().longValue();
    }

    private void cleanupUsersAndLogs(List<String> usernames, List<Long> employeeIds) {
        for (Long employeeId : employeeIds) {
            jdbc.update("UPDATE employee SET user_id=NULL WHERE id=?", employeeId);
        }
        for (String username : usernames) {
            jdbc.update("DELETE FROM operation_audit_log WHERE biz_no=?", username);
        }
        for (String username : usernames) {
            jdbc.update("DELETE FROM sys_user WHERE username=?", username);
        }
        for (Long employeeId : employeeIds) {
            jdbc.update("DELETE FROM operation_audit_log WHERE biz_type='EMPLOYEE' AND biz_id=?", employeeId);
            jdbc.update("DELETE FROM employee WHERE id=?", employeeId);
        }
    }

    private long roleId(String roleCode) {
        return jdbc.queryForObject("SELECT id FROM sys_role WHERE role_code=?", Long.class, roleCode);
    }

    private long adminId() {
        return jdbc.queryForObject("SELECT id FROM sys_user WHERE username='admin' AND deleted=0", Long.class);
    }

    private String uniqueDigits() {
        return String.format("%08d", Math.abs(System.nanoTime() % 100_000_000L));
    }

    private long count(String sql, Object... args) {
        Long value = jdbc.queryForObject(sql, Long.class, args);
        return value == null ? 0L : value;
    }
}
