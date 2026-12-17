package com.clinic.ai;

import com.clinic.common.BizException;
import com.clinic.module.patient.service.PatientAccessService;
import com.clinic.security.LoginUser;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
@Transactional
class AiToolIsolationTest {
    @Autowired JdbcTemplate jdbc;
    @Autowired AiToolService toolService;
    @Autowired PatientAccessService patientAccessService;
    @Autowired ObjectMapper objectMapper;

    @Test
    void patientTokenOnlyQueriesItsOwnReportsAndCannotSelectAnotherPatient() {
        Long ownerId = jdbc.queryForObject("""
                SELECT p.id FROM patient p JOIN sys_user u ON u.id=p.user_id
                WHERE u.username='13900000001' AND p.deleted=0 LIMIT 1
                """, Long.class);
        Long ownerUserId = jdbc.queryForObject("""
                SELECT user_id FROM patient WHERE id=?
                """, Long.class, ownerId);
        LoginUser patientA = new LoginUser(ownerUserId, "13900000001", "患者A", "patient",
                List.of(new SimpleGrantedAuthority("patient:self")));

        jdbc.update("""
                INSERT INTO patient(name,gender,birthday,id_card,phone,deleted)
                VALUES ('越权测试患者B',2,'1991-02-03','110101199102030046','13999999997',0)
                """);
        Long patientB = jdbc.queryForObject("SELECT id FROM patient WHERE phone='13999999997'", Long.class);
        Long itemId = jdbc.queryForObject(
                "SELECT id FROM exam_item WHERE item_code='LAB-CBC' LIMIT 1", Long.class);
        insertReport(ownerId, itemId, "OWNER_A_VISIBLE", "AI-ISOLATION-A-" + System.nanoTime());
        insertReport(patientB, itemId, "SECRET_B_NEVER_VISIBLE", "AI-ISOLATION-B-" + System.nanoTime());

        assertThrows(BizException.class,
                () -> patientAccessService.resolve(patientA, patientB));

        String result = toolService.execute("get_my_exam_reports",
                objectMapper.createObjectNode(), patientA, ownerId);
        assertTrue(result.contains("OWNER_A_VISIBLE"));
        assertFalse(result.contains("SECRET_B_NEVER_VISIBLE"));
    }

    private void insertReport(Long patientId, Long itemId, String result, String orderNo) {
        jdbc.update("""
                INSERT INTO exam_order(order_no,reg_id,patient_id,doctor_id,total_amount,status,
                    ordered_time,paid_time,reported_time,deleted)
                VALUES (?,0,?,1,25,4,NOW(),NOW(),NOW(),0)
                """, orderNo, patientId);
        Long orderId = jdbc.queryForObject("SELECT id FROM exam_order WHERE order_no=?", Long.class, orderNo);
        jdbc.update("""
                INSERT INTO exam_order_item(order_id,item_id,item_name,price,unit,reference_range,
                    result_value,result_unit,abnormal_flag,conclusion,status,deleted)
                VALUES (?,?,'血常规',25,'次','WBC 3.5-9.5×10^9/L',?,'10^9/L',1,'隔离测试',3,0)
                """, orderId, itemId, result);
    }
}
