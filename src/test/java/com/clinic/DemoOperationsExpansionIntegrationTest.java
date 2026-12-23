package com.clinic;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.support.EncodedResource;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
@Transactional
class DemoOperationsExpansionIntegrationTest {

    @Autowired JdbcTemplate jdbc;

    @Test
    void demoOperationsProvideSixtyPatientsAndThirtyDaysOfReportDataIdempotently() {
        applyM32();
        applyM34();
        String scheduleSnapshot = jdbc.queryForObject("""
                SELECT GROUP_CONCAT(CONCAT(id, ':', work_date, '#', time_slot) ORDER BY id SEPARATOR '|')
                FROM schedule WHERE create_by='m34-demo'
                """, String.class);
        int patients = count("SELECT COUNT(*) FROM patient WHERE deleted=0");
        int registrations = count("""
                SELECT COUNT(*) FROM registration
                WHERE reg_no LIKE 'M34-DEMO-%' AND deleted=0
                """);
        int paidCharges = count("""
                SELECT COUNT(*) FROM charge
                WHERE charge_no LIKE 'M34C%' AND pay_status=2 AND deleted=0
                """);
        int stockLogs = count("""
                SELECT COUNT(*) FROM stock_log
                WHERE biz_no LIKE 'M34-ST-%' AND deleted=0
                """);

        applyM34();

        assertEquals(scheduleSnapshot, jdbc.queryForObject("""
                SELECT GROUP_CONCAT(CONCAT(id, ':', work_date, '#', time_slot) ORDER BY id SEPARATOR '|')
                FROM schedule WHERE create_by='m34-demo'
                """, String.class));
        assertTrue(patients >= 60);
        assertEquals(60, registrations);
        assertEquals(60, paidCharges);
        assertEquals(60, stockLogs);
        assertEquals(registrations, count("""
                SELECT COUNT(*) FROM registration
                WHERE reg_no LIKE 'M34-DEMO-%' AND deleted=0
                """));
        assertTrue(count("""
                SELECT COUNT(DISTINCT DATE(reg_time)) FROM registration
                WHERE reg_no LIKE 'M34-DEMO-%' AND deleted=0
                """) >= 30);
        assertEquals(0, count("""
                SELECT COUNT(*) FROM registration
                WHERE reg_no LIKE 'M34-DEMO-%' AND deleted=0
                  AND DATE(reg_time)>DATE_SUB(CURDATE(),INTERVAL 1 DAY)
                """));
        assertTrue(count("""
                SELECT COUNT(DISTINCT DATE(pay_time)) FROM charge
                WHERE charge_no LIKE 'M34C%' AND pay_status=2 AND deleted=0
                """) >= 30);
        assertEquals(0, count("""
                SELECT COUNT(*) FROM registration r
                JOIN charge c ON c.reg_id=r.id AND c.pres_id IS NULL
                             AND c.exam_order_id IS NULL AND c.deleted=0
                WHERE r.reg_no LIKE 'M34-DEMO-%' AND r.deleted=0
                  AND (c.reg_fee<>r.reg_fee OR c.amount<>r.reg_fee)
                """));
        assertEquals(0, count("""
                SELECT COUNT(*) FROM schedule sc
                LEFT JOIN registration r ON r.schedule_id=sc.id AND r.deleted=0
                WHERE sc.create_by='m34-demo' AND r.id IS NULL
                """));
        assertEquals(0, count("""
                SELECT COUNT(*) FROM schedule
                WHERE create_by='m34-demo'
                  AND (status<>0 OR remain_num<>0)
                """));
        assertEquals(0, count("""
                SELECT COUNT(*) FROM registration
                WHERE create_by='m34-demo' AND deleted=0 AND completed_time>NOW()
                """));
    }

    private int count(String sql) {
        Integer value = jdbc.queryForObject(sql, Integer.class);
        return value == null ? 0 : value;
    }

    private void applyM32() {
        apply("m32_medicine_seed_expansion.sql");
    }

    private void applyM34() {
        apply("m34_fee_integrity_and_demo_expansion.sql");
    }

    private void apply(String file) {
        jdbc.execute((ConnectionCallback<Void>) connection -> {
            ScriptUtils.executeSqlScript(connection, new EncodedResource(
                    new FileSystemResource(Path.of("sql", file)), StandardCharsets.UTF_8));
            return null;
        });
    }
}
