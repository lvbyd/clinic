package com.clinic;

import com.clinic.common.BizException;
import com.clinic.common.ErrorCode;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.clinic.module.patient.dto.NotificationUnreadSummaryVO;
import com.clinic.module.patient.service.PatientExperienceService;
import com.clinic.module.basic.entity.Patient;
import com.clinic.module.basic.mapper.PatientMapper;
import com.clinic.security.LoginUser;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Transactional
class PatientNotificationIntegrationTest {
    @Autowired PatientExperienceService service;
    @Autowired JdbcTemplate jdbc;
    @Autowired PatientMapper patientMapper;

    @Test
    void summaryCategoriesAndReadStateAllComeFromPersistedNotifications() {
        long userId = 920_000_001L;
        Patient patient = new Patient();
        patient.setName("通知隔离测试");
        patient.setGender(1);
        patient.setPhone("13992000001");
        patient.setUserId(userId);
        patientMapper.insert(patient);
        LoginUser user = new LoginUser(userId, "notification-test", "消息测试", "patient",
                List.of(new SimpleGrantedAuthority("ROLE_patient")));
        insert(userId, patient.getId(), "VISIT_REMIND", "就诊提醒", 6, 0);
        insert(userId, patient.getId(), "EXAM_PAY", "检查待缴费", 5, 0);
        insert(userId, patient.getId(), "EXAM_REPORT", "报告已出", 4, 0);
        insert(userId, patient.getId(), "FOLLOW_UP", "医生已安排复诊", 3, 0);
        insert(userId, patient.getId(), "SYSTEM", "系统通知", 2, 1);
        insert(userId, patient.getId(), "REG_SUCCESS", "挂号成功", 1, 1);

        NotificationUnreadSummaryVO summary = service.notificationSummary(user);
        assertEquals(4, summary.total());
        assertEquals(1, summary.visitReminders());
        assertEquals(1, summary.payment());
        assertEquals(1, summary.report());
        assertEquals(1, summary.followUp());
        assertEquals(0, summary.system());

        Map<String, Object> all = service.notifications(user, 1, 20, null, null);
        assertEquals(6, ((Number) all.get("total")).intValue());
        assertEquals(summary, all.get("summary"));
        assertTrue(((List<?>) all.get("records")).size() == 6);

        Map<String, Object> payment = service.notifications(user, 1, 20, null, "payment");
        assertEquals(1, ((Number) payment.get("total")).intValue());
        assertEquals("检查待缴费", ((List<Map<String, Object>>) payment.get("records")).get(0).get("title"));

        Map<String, Object> followUp = service.notifications(user, 1, 20, null, "followUp");
        assertEquals(1, ((Number) followUp.get("total")).intValue());
        BizException invalid = assertThrows(BizException.class,
                () -> service.notifications(user, 1, 20, null, "unknown"));
        assertEquals(ErrorCode.PARAM_ERROR, invalid.getErrorCode());

        Long visitId = jdbc.queryForObject(
                "SELECT id FROM notification WHERE user_id=? AND title='就诊提醒'", Long.class, userId);
        NotificationUnreadSummaryVO afterRead = service.read(visitId, user);
        assertEquals(3, afterRead.total());
        assertEquals(0, afterRead.visitReminders());
        assertEquals(1, jdbc.queryForObject(
                "SELECT is_read FROM notification WHERE id=?", Integer.class, visitId));
        assertEquals(3, service.unread(user));

        NotificationUnreadSummaryVO afterAll = service.readAll(user);
        assertEquals(0, afterAll.total());
        assertEquals(0, jdbc.queryForObject(
                "SELECT COUNT(*) FROM notification WHERE user_id=? AND is_read=0", Integer.class, userId));

        Patient managed = new Patient();
        managed.setName("无账号家属");
        managed.setGender(2);
        managed.setPhone("13992000002");
        patientMapper.insert(managed);
        jdbc.update("""
                INSERT INTO patient_family(account_user_id,patient_id,relation,is_default,deleted)
                VALUES (?,?,'母亲',0,0)
                """, userId, managed.getId());
        service.publish(null, managed.getId(), "EXAM_PAY", "检查单待缴费", "家属检查待缴费",
                "/patient/prescriptions", 991001L);
        service.publish(null, managed.getId(), "EXAM_PAY", "检查单待缴费", "家属检查待缴费",
                "/patient/prescriptions", 991001L);
        assertEquals(1, jdbc.queryForObject("""
                SELECT COUNT(*) FROM notification
                WHERE user_id=? AND patient_id=? AND type='EXAM_PAY' AND business_id=991001
                """, Integer.class, userId, managed.getId()));
        com.clinic.module.patient.support.PatientContext.set(managed.getId());
        try {
            Map<String, Object> selected = service.notifications(user, 1, 20, null, null);
            assertEquals(1, ((Number) selected.get("total")).intValue());
            assertEquals(1, service.notificationSummary(user).payment());
        } finally {
            com.clinic.module.patient.support.PatientContext.clear();
        }
    }

    private void insert(long userId, long patientId, String type, String title, int minutesAgo, int read) {
        jdbc.update("""
                INSERT INTO notification
                (user_id,patient_id,type,title,content,link_path,business_id,is_read,create_time,deleted)
                VALUES (?,?,?,?,?,'/patient/home',?,?,DATE_SUB(NOW(),INTERVAL ? MINUTE),0)
                """, userId, patientId, type, title, title + "完整正文", Math.abs(title.hashCode()), read, minutesAgo);
    }
}
