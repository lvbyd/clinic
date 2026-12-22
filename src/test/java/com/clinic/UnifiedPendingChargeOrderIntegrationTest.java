package com.clinic;

import com.clinic.module.charge.dto.PendingChargeLineVO;
import com.clinic.module.charge.dto.UnifiedPendingChargeVO;
import com.clinic.module.charge.service.PendingChargeQueryService;
import com.clinic.module.patient.dto.PatientChargeVO;
import com.clinic.module.patient.dto.PatientPrescriptionVO;
import com.clinic.module.patient.service.PatientPortalService;
import com.clinic.security.LoginUser;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
@Transactional
class UnifiedPendingChargeOrderIntegrationTest {

    @Autowired JdbcTemplate jdbc;
    @Autowired PendingChargeQueryService pendingChargeQueryService;
    @Autowired PatientPortalService patientPortalService;
    private int scheduleCursor = 0;

    @Test
    void unifiedPendingChargesMergeThreeKindsAndSortByCreateTimeWithBizNoTieBreak() {
        String suffix = String.valueOf(System.nanoTime());
        long patientId = insertPatient("排序测试患者" + suffix, "139" + suffix.substring(suffix.length() - 8));
        long doctorId = jdbc.queryForObject(
                "SELECT id FROM employee WHERE emp_type=1 AND deleted=0 ORDER BY id LIMIT 1", Long.class);
        long deptId = jdbc.queryForObject(
                "SELECT dept_id FROM employee WHERE id=?", Long.class, doctorId);
        long regA = insertRegistration("T-REG-A-" + suffix, patientId, doctorId, deptId, "10.00");
        long regB = insertRegistration("T-REG-B-" + suffix, patientId, doctorId, deptId, "0.00");
        long regC = insertRegistration("T-REG-C-" + suffix, patientId, doctorId, deptId, "0.00");
        long regD = insertRegistration("TIE-REG-D-" + suffix, patientId, doctorId, deptId, "0.00");
        long regE = insertRegistration("TIE-REG-E-" + suffix, patientId, doctorId, deptId, "0.00");

        insertRegistrationCharge("RG-TREG-A-" + suffix, patientId, regA, "10.00", "2026-12-18 09:00:00");
        insertPrescription("T-PRES-B-" + suffix, patientId, doctorId, regB, "25.00", "2026-12-15 08:30:00",
                "急性咽炎");
        insertExamOrder("T-EXAM-C-" + suffix, patientId, doctorId, regC, "38.00", "2026-12-22 11:00:00");
        insertExamOrder("TIE-B-" + suffix, patientId, doctorId, regD, "18.00", "2026-12-20 12:00:00");
        insertPrescription("TIE-A-" + suffix, patientId, doctorId, regE, "32.00", "2026-12-20 12:00:00",
                "过敏性鼻炎");

        String pB = "T-PRES-B-" + suffix;
        String pA = "T-REG-A-" + suffix;
        String tieB = "TIE-B-" + suffix;
        String tieA = "TIE-A-" + suffix;
        String examC = "T-EXAM-C-" + suffix;

        List<UnifiedPendingChargeVO> desc = rows(pendingChargeQueryService
                .pendingUnified(1, 20, null, null, null, patientId));
        assertEquals(5, desc.size());
        assertEquals(List.of(examC, tieB, tieA, pA, pB), bizNos(desc));
        assertEquals(List.of("exam", "exam", "prescription", "registration", "prescription"), kinds(desc));
        UnifiedPendingChargeVO first = desc.get(0);
        assertEquals(38.00, first.totalAmount().doubleValue(), 0.001);
        assertEquals(1, first.items().size());
        assertEquals("T-EXAM-C-" + suffix, first.bizNo());
        assertTrue(first.displayName().contains("排序检查项目"));
        UnifiedPendingChargeVO prescription = desc.stream()
                .filter(row -> "prescription".equals(row.chargeKind()) && row.bizNo().equals(pB))
                .findFirst().orElseThrow();
        assertEquals("阿莫西林胶囊", prescription.items().get(0).name());
        assertEquals(2, prescription.items().get(0).quantity());

        List<UnifiedPendingChargeVO> asc = rows(pendingChargeQueryService
                .pendingUnified(1, 20, null, null, "asc", patientId));
        assertEquals(List.of(pB, pA, tieB, tieA, examC), bizNos(asc));

        assertEquals(bizNos(desc), bizNos(rows(pendingChargeQueryService
                .pendingUnified(1, 20, null, null, "not-a-sort", patientId))));
        assertEquals(bizNos(desc), bizNos(rows(pendingChargeQueryService
                .pendingUnified(1, 20, null, null, "DESC", patientId))));

        List<UnifiedPendingChargeVO> pagedAsc = new ArrayList<>();
        for (int page = 1; page <= 3; page++) {
            pagedAsc.addAll(rows(pendingChargeQueryService
                    .pendingUnified(page, 2, null, null, "asc", patientId)));
        }
        assertEquals(bizNos(asc), bizNos(pagedAsc));
        List<UnifiedPendingChargeVO> ascPage2 = rows(pendingChargeQueryService
                .pendingUnified(2, 2, null, null, "asc", patientId));
        assertEquals(2, ascPage2.size());
        assertEquals(bizNos(asc).subList(2, 4), bizNos(ascPage2));

        List<UnifiedPendingChargeVO> pagedDesc = new ArrayList<>();
        pagedDesc.addAll(rows(pendingChargeQueryService.pendingUnified(1, 2, null, null, null, patientId)));
        pagedDesc.addAll(rows(pendingChargeQueryService.pendingUnified(2, 2, null, null, null, patientId)));
        pagedDesc.addAll(rows(pendingChargeQueryService.pendingUnified(3, 2, null, null, null, patientId)));
        assertEquals(bizNos(desc), bizNos(pagedDesc));

        assertEquals(List.of(tieB, examC), bizNos(rows(pendingChargeQueryService
                .pendingUnified(1, 20, null, "exam", "asc", patientId))));
    }

    @Test
    void patientPendingAndChargeRecordsFollowSameSortRules() {
        String suffix = String.valueOf(System.nanoTime());
        long patientId = insertPatient("患者端排序" + suffix, "138" + suffix.substring(suffix.length() - 8));
        long userId = Math.abs(System.nanoTime() % 1_000_000_000L) + 700_000_000L;
        jdbc.update("UPDATE patient SET user_id=? WHERE id=?", userId, patientId);
        LoginUser user = new LoginUser(userId, "13900000001", "患者端排序", "patient",
                List.of(new SimpleGrantedAuthority("ROLE_patient")));
        long doctorId = jdbc.queryForObject(
                "SELECT id FROM employee WHERE emp_type=1 AND deleted=0 ORDER BY id LIMIT 1", Long.class);
        long deptId = jdbc.queryForObject(
                "SELECT dept_id FROM employee WHERE id=?", Long.class, doctorId);
        long regA = insertRegistration("PT-REG-A-" + suffix, patientId, doctorId, deptId, "10.00");
        long regB = insertRegistration("PT-REG-B-" + suffix, patientId, doctorId, deptId, "0.00");
        insertRegistrationCharge("RG-PT-A-" + suffix, patientId, regA, "10.00", "2026-12-18 09:00:00");
        insertPrescription("PT-PRES-B-" + suffix, patientId, doctorId, regB, "20.00", "2026-12-15 08:30:00",
                "上呼吸道感染");

        var patientAsc = patientPortalService.pendingUnified(user, 1, 20, "asc");
        assertEquals(2, patientAsc.getTotal());
        assertEquals(List.of("PT-PRES-B-" + suffix, "PT-REG-A-" + suffix),
                patientAsc.getRecords().stream().map(UnifiedPendingChargeVO::bizNo).toList());
        var patientDesc = patientPortalService.pendingUnified(user, 1, 20, "bogus");
        assertEquals(List.of("PT-REG-A-" + suffix, "PT-PRES-B-" + suffix),
                patientDesc.getRecords().stream().map(UnifiedPendingChargeVO::bizNo).toList());
        List<PatientPrescriptionVO> pendingPres = patientPortalService.pendingCharges(user, "asc");
        assertEquals("PT-PRES-B-" + suffix, pendingPres.get(0).presNo());

        insertPaidCharge("C-B-" + suffix, patientId, "2026-12-18 10:00:00");
        insertPaidCharge("C-A-" + suffix, patientId, "2026-12-15 10:00:00");
        insertPaidCharge("C-C-" + suffix, patientId, "2026-12-18 10:00:00");

        String pendingChargeNo = "RG-PT-A-" + suffix;
        var recordsDesc = patientPortalService.charges(1, 20, user, null);
        assertEquals(List.of("C-C-" + suffix, "C-B-" + suffix, pendingChargeNo, "C-A-" + suffix),
                recordsDesc.getRecords().stream().map(PatientChargeVO::chargeNo).toList());
        var recordsAsc = patientPortalService.charges(1, 20, user, "asc");
        assertEquals(List.of("C-A-" + suffix, pendingChargeNo, "C-C-" + suffix, "C-B-" + suffix),
                recordsAsc.getRecords().stream().map(PatientChargeVO::chargeNo).toList());
        var page2 = patientPortalService.charges(2, 1, user, "asc");
        assertEquals(1, page2.getRecords().size());
        assertEquals(pendingChargeNo, page2.getRecords().get(0).chargeNo());
    }

    private List<UnifiedPendingChargeVO> rows(com.baomidou.mybatisplus.core.metadata.IPage<UnifiedPendingChargeVO> page) {
        return page.getRecords();
    }

    private List<String> bizNos(List<UnifiedPendingChargeVO> rows) {
        return rows.stream().map(UnifiedPendingChargeVO::bizNo).toList();
    }

    private List<String> kinds(List<UnifiedPendingChargeVO> rows) {
        return rows.stream().map(UnifiedPendingChargeVO::chargeKind).toList();
    }

    private long nextScheduleId() {
        List<Long> ids = jdbc.queryForList(
                "SELECT id FROM schedule WHERE deleted=0 ORDER BY id LIMIT 200", Long.class);
        long id = ids.get(scheduleCursor % ids.size());
        scheduleCursor++;
        return id;
    }

    private long insertPatient(String name, String phone) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            PreparedStatement ps = connection.prepareStatement("""
                    INSERT INTO patient (name, gender, birthday, phone, create_time, update_time, deleted)
                    VALUES (?, 1, '1990-01-01', ?, NOW(), NOW(), 0)
                    """, Statement.RETURN_GENERATED_KEYS);
            ps.setString(1, name);
            ps.setString(2, phone);
            return ps;
        }, keyHolder);
        return keyHolder.getKey().longValue();
    }

    private long insertRegistration(String regNo, long patientId, long doctorId, long deptId,
                                    String regFee) {
        long scheduleId = nextScheduleId();
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            PreparedStatement ps = connection.prepareStatement("""
                    INSERT INTO registration (reg_no, patient_id, doctor_id, dept_id, schedule_id, reg_fee,
                                              source, visit_status, active_flag, reg_time, create_time,
                                              update_time, create_by, deleted)
                    VALUES (?, ?, ?, ?, ?, ?, 1, 1, 1, NOW(), NOW(), NOW(), 'test', 0)
                    """, Statement.RETURN_GENERATED_KEYS);
            ps.setString(1, regNo);
            ps.setLong(2, patientId);
            ps.setLong(3, doctorId);
            ps.setLong(4, deptId);
            ps.setLong(5, scheduleId);
            ps.setBigDecimal(6, new BigDecimal(regFee));
            return ps;
        }, keyHolder);
        return keyHolder.getKey().longValue();
    }

    private void insertRegistrationCharge(String chargeNo, long patientId, long regId,
                                          String amount, String createTime) {
        jdbc.update("""
                INSERT INTO charge (charge_no, patient_id, reg_id, amount, reg_fee, pres_amount, exam_amount,
                                    pay_type, channel, pay_status, create_time, update_time, create_by, deleted)
                VALUES (?, ?, ?, ?, ?, 0, 0, 1, 1, 1, ?, ?, 'test', 0)
                """, chargeNo, patientId, regId, new BigDecimal(amount), new BigDecimal(amount),
                java.sql.Timestamp.valueOf(createTime), java.sql.Timestamp.valueOf(createTime));
    }

    private void insertPaidCharge(String chargeNo, long patientId, String payTime) {
        jdbc.update("""
                INSERT INTO charge (charge_no, patient_id, reg_id, amount, reg_fee, pres_amount, exam_amount,
                                    pay_type, channel, pay_status, pay_time, create_time, update_time,
                                    create_by, deleted)
                VALUES (?, ?, 0, 12.00, 12.00, 0, 0, 2, 2, 2, ?, ?, ?, 'test', 0)
                """, chargeNo, patientId, java.sql.Timestamp.valueOf(payTime),
                java.sql.Timestamp.valueOf(payTime), java.sql.Timestamp.valueOf(payTime));
    }

    private long insertPrescription(String presNo, long patientId, long doctorId, long regId,
                                    String amount, String createTime, String diagnosis) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            PreparedStatement ps = connection.prepareStatement("""
                    INSERT INTO prescription (pres_no, reg_id, patient_id, doctor_id, diagnosis, total_amount,
                                              status, create_time, update_time, create_by, deleted)
                    VALUES (?, ?, ?, ?, ?, ?, 1, ?, ?, 'test', 0)
                    """, Statement.RETURN_GENERATED_KEYS);
            ps.setString(1, presNo);
            ps.setLong(2, regId);
            ps.setLong(3, patientId);
            ps.setLong(4, doctorId);
            ps.setString(5, diagnosis);
            ps.setBigDecimal(6, new BigDecimal(amount));
            ps.setTimestamp(7, java.sql.Timestamp.valueOf(createTime));
            ps.setTimestamp(8, java.sql.Timestamp.valueOf(createTime));
            return ps;
        }, keyHolder);
        long presId = keyHolder.getKey().longValue();
        Long medicineId = jdbc.query(
                "SELECT id FROM medicine WHERE deleted=0 ORDER BY id LIMIT 1",
                rs -> rs.next() ? rs.getLong(1) : 1L);
        jdbc.update("""
                INSERT INTO prescription_item (pres_id, medicine_id, medicine_name, spec, quantity, unit_price,
                                               dosage, frequency, days, subtotal, create_time, deleted)
                VALUES (?, ?, '阿莫西林胶囊', '0.25g', 2, 10.00, '口服', '每日三次', 3, 20.00, NOW(), 0)
                """, presId, medicineId == null ? 1L : medicineId);
        return presId;
    }

    private long insertExamOrder(String orderNo, long patientId, long doctorId, long regId,
                                 String amount, String orderedTime) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            PreparedStatement ps = connection.prepareStatement("""
                    INSERT INTO exam_order (order_no, reg_id, patient_id, doctor_id, total_amount, status,
                                            ordered_time, create_time, update_time, create_by, deleted)
                    VALUES (?, ?, ?, ?, ?, 1, ?, ?, ?, 'test', 0)
                    """, Statement.RETURN_GENERATED_KEYS);
            ps.setString(1, orderNo);
            ps.setLong(2, regId);
            ps.setLong(3, patientId);
            ps.setLong(4, doctorId);
            ps.setBigDecimal(5, new BigDecimal(amount));
            ps.setTimestamp(6, java.sql.Timestamp.valueOf(orderedTime));
            ps.setTimestamp(7, java.sql.Timestamp.valueOf(orderedTime));
            ps.setTimestamp(8, java.sql.Timestamp.valueOf(orderedTime));
            return ps;
        }, keyHolder);
        long orderId = keyHolder.getKey().longValue();
        Long itemId = jdbc.query(
                "SELECT id FROM exam_item WHERE deleted=0 ORDER BY id LIMIT 1",
                rs -> rs.next() ? rs.getLong(1) : 1L);
        jdbc.update("""
                INSERT INTO exam_order_item (order_id, item_id, item_name, price, unit, status, deleted)
                VALUES (?, ?, '排序检查项目', 38.00, '次', 1, 0)
                """, orderId, itemId == null ? 1L : itemId);
        return orderId;
    }
}
