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

@SpringBootTest
@Transactional
class PrescriptionExamIntegrityMigrationIntegrationTest {

    @Autowired JdbcTemplate jdbc;

    @Test
    void correctsOnlyUnpaidPrescriptionAmountsAndUsesUnitPriceTimesQuantity() {
        Long regId = jdbc.queryForObject(
                "SELECT id FROM registration WHERE deleted=0 ORDER BY id LIMIT 1", Long.class);
        Long patientId = jdbc.queryForObject(
                "SELECT patient_id FROM registration WHERE id=?", Long.class, regId);
        Long doctorId = jdbc.queryForObject(
                "SELECT doctor_id FROM registration WHERE id=?", Long.class, regId);
        String suffix = Long.toString(System.nanoTime(), 36).toUpperCase();
        Long unpaidId = insertPrescription("M35U" + suffix, regId, patientId, doctorId,
                "24.60", 1);
        insertItem(unpaidId, "24.60");
        insertCharge("C35U" + suffix, patientId, regId, unpaidId,
                "31.20", "6.60", "24.60", 1);
        Long paidId = insertPrescription("M35P" + suffix, regId, patientId, doctorId,
                "24.60", 2);
        insertItem(paidId, "24.60");
        insertCharge("C35P" + suffix, patientId, regId, paidId,
                "31.20", "6.60", "24.60", 2);
        Long emptyId = insertPrescription("M35E" + suffix, regId, patientId, doctorId,
                "24.60", 1);
        insertCharge("C35E" + suffix, patientId, regId, emptyId,
                "24.60", "0.00", "24.60", 1);

        applyM35();

        assertMoney("18.00", jdbc.queryForObject(
                "SELECT total_amount FROM prescription WHERE id=?", BigDecimal.class, unpaidId));
        assertMoney("18.00", jdbc.queryForObject(
                "SELECT subtotal FROM prescription_item WHERE pres_id=?", BigDecimal.class, unpaidId));
        assertMoney("18.00", jdbc.queryForObject(
                "SELECT amount FROM charge WHERE pres_id=? AND pay_status=1", BigDecimal.class, unpaidId));
        assertMoney("0.00", jdbc.queryForObject(
                "SELECT reg_fee FROM charge WHERE pres_id=? AND pay_status=1", BigDecimal.class, unpaidId));
        assertMoney("18.00", jdbc.queryForObject(
                "SELECT pres_amount FROM charge WHERE pres_id=? AND pay_status=1", BigDecimal.class, unpaidId));

        assertMoney("24.60", jdbc.queryForObject(
                "SELECT total_amount FROM prescription WHERE id=?", BigDecimal.class, paidId));
        assertMoney("31.20", jdbc.queryForObject(
                "SELECT amount FROM charge WHERE pres_id=? AND pay_status=2", BigDecimal.class, paidId));
        assertMoney("0.00", jdbc.queryForObject(
                "SELECT total_amount FROM prescription WHERE id=?", BigDecimal.class, emptyId));
        assertMoney("0.00", jdbc.queryForObject(
                "SELECT amount FROM charge WHERE pres_id=? AND pay_status=1", BigDecimal.class, emptyId));
    }

    private Long insertPrescription(String presNo, Long regId, Long patientId, Long doctorId,
                                    String total, int status) {
        jdbc.update("""
                INSERT INTO prescription
                (pres_no,reg_id,patient_id,doctor_id,diagnosis,total_amount,status,create_time,deleted)
                VALUES (?,?,?,?,'测试处方',?,?,NOW(),0)
                """, presNo, regId, patientId, doctorId, new BigDecimal(total), status);
        return jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }

    private void insertItem(Long presId, String storedSubtotal) {
        jdbc.update("""
                INSERT INTO prescription_item
                (pres_id,medicine_id,medicine_name,spec,quantity,unit_price,dosage,frequency,days,subtotal,deleted)
                VALUES (?,1,'布洛芬缓释胶囊','0.3g*20粒',1,18.00,'口服 1 粒','bid',3,?,0)
                """, presId, new BigDecimal(storedSubtotal));
    }

    private void insertCharge(String chargeNo, Long patientId, Long regId, Long presId,
                              String amount, String regFee, String presAmount, int payStatus) {
        jdbc.update("""
                INSERT INTO charge
                (charge_no,patient_id,reg_id,pres_id,amount,reg_fee,pres_amount,pay_type,channel,pay_status,
                 create_time,update_time,deleted)
                VALUES (?,?,?,?,?,?,?,2,2,?,NOW(),NOW(),0)
                """, chargeNo, patientId, regId, presId, new BigDecimal(amount),
                new BigDecimal(regFee), new BigDecimal(presAmount), payStatus);
    }

    private void assertMoney(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual));
    }

    private void applyM35() {
        jdbc.execute((ConnectionCallback<Void>) connection -> {
            ScriptUtils.executeSqlScript(connection, new EncodedResource(
                    new FileSystemResource(Path.of("sql", "m35_prescription_exam_integrity.sql")),
                    StandardCharsets.UTF_8));
            return null;
        });
    }
}
