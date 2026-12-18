package com.clinic;

import com.clinic.common.BizException;
import com.clinic.common.ErrorCode;
import com.clinic.module.patient.dto.NotificationUnreadSummaryVO;
import com.clinic.module.patient.service.PatientExperienceService;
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

    @Test
    void summaryCategoriesAndReadStateAllComeFromPersistedNotifications() {
        long userId = 920_000_001L;
        LoginUser user = new LoginUser(userId, "notification-test", "消息测试", "patient",
                List.of(new SimpleGrantedAuthority("ROLE_patient")));
        insert(userId, "VISIT_REMIND", "就诊提醒", 6, 0);
        insert(userId, "EXAM_PAY", "检查待缴费", 5, 0);
        insert(userId, "EXAM_REPORT", "报告已出", 4, 0);
        insert(userId, "FOLLOW_UP", "医生已安排复诊", 3, 0);
        insert(userId, "SYSTEM", "系统通知", 2, 1);
        insert(userId, "REG_SUCCESS", "挂号成功", 1, 1);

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
    }

    private void insert(long userId, String type, String title, int minutesAgo, int read) {
        jdbc.update("""
                INSERT INTO notification
                (user_id,patient_id,type,title,content,link_path,business_id,is_read,create_time,deleted)
                VALUES (?,1,?,?,?,'/patient/home',?,?,DATE_SUB(NOW(),INTERVAL ? MINUTE),0)
                """, userId, type, title, title + "完整正文", Math.abs(title.hashCode()), read, minutesAgo);
    }
}
