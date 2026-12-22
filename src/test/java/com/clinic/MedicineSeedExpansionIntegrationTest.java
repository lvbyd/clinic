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

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
@Transactional
class MedicineSeedExpansionIntegrationTest {

    @Autowired JdbcTemplate jdbc;

    @Test
    void m32ReachesNinetyPlusWithoutChangingExistingStockOrDuplicatingOnRerun() {
        BigDecimal originalPrice = jdbc.queryForObject(
                "SELECT price FROM medicine WHERE med_code='M002' AND deleted=0", BigDecimal.class);

        applyM32();
        int medicineCount = count("SELECT COUNT(*) FROM medicine WHERE deleted=0");
        int batchCount = count("""
                SELECT COUNT(*) FROM medicine_batch
                WHERE batch_no LIKE 'M32-%' AND deleted=0
                """);

        applyM32();

        assertTrue(medicineCount >= 90);
        assertEquals(medicineCount, count("SELECT COUNT(*) FROM medicine WHERE deleted=0"));
        assertEquals(medicineCount, count("""
                SELECT COUNT(DISTINCT med_code) FROM medicine WHERE deleted=0
                """));
        assertEquals(86, count("SELECT COUNT(*) FROM medicine WHERE create_by='m32' AND deleted=0"));
        assertEquals(86, batchCount);
        assertEquals(batchCount, count("""
                SELECT COUNT(*) FROM medicine_batch
                WHERE batch_no LIKE 'M32-%' AND deleted=0
                """));
        assertTrue(count("SELECT COUNT(DISTINCT type) FROM medicine WHERE deleted=0") >= 16);
        assertEquals(0, count("""
                SELECT COUNT(*) FROM medicine
                WHERE create_by='m32' AND deleted=0
                  AND (manufacturer IS NULL OR manufacturer='' OR prescription_type IS NULL
                       OR med_name IS NULL OR generic_name IS NULL OR spec IS NULL
                       OR unit IS NULL OR type IS NULL OR price IS NULL)
                """));
        assertTrue(count("""
                SELECT COUNT(*) FROM medicine
                WHERE create_by='m32' AND deleted=0 AND stock_total<=warn_stock
                """) > 0);
        assertTrue(count("""
                SELECT COUNT(*) FROM medicine_batch
                WHERE batch_no LIKE 'M32-%' AND deleted=0 AND expire_date<CURDATE()
                """) > 0);
        assertTrue(count("""
                SELECT COUNT(*) FROM medicine_batch
                WHERE batch_no LIKE 'M32-%' AND deleted=0
                  AND expire_date>=CURDATE()
                  AND expire_date<=DATE_ADD(CURDATE(),INTERVAL 90 DAY)
                """) > 0);
        assertEquals(0, originalPrice.compareTo(jdbc.queryForObject(
                "SELECT price FROM medicine WHERE med_code='M002' AND deleted=0", BigDecimal.class)));
    }

    private int count(String sql) {
        Integer value = jdbc.queryForObject(sql, Integer.class);
        return value == null ? 0 : value;
    }

    private void applyM32() {
        jdbc.execute((ConnectionCallback<Void>) connection -> {
            ScriptUtils.executeSqlScript(connection, new EncodedResource(
                    new FileSystemResource(Path.of("sql", "m32_medicine_seed_expansion.sql")),
                    StandardCharsets.UTF_8));
            return null;
        });
    }
}
