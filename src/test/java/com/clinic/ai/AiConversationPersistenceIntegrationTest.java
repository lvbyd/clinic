package com.clinic.ai;

import com.clinic.security.LoginUser;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

@SpringBootTest
@Transactional
class AiConversationPersistenceIntegrationTest {
    @Autowired JdbcTemplate jdbc;
    @Autowired AiService aiService;

    @Test
    void historyExcludesEmptyConversationsAndSortsMessagesByRecentUpdate() {
        Long patientId = jdbc.queryForObject("""
                SELECT p.id FROM patient p JOIN sys_user u ON u.id=p.user_id
                WHERE u.username='13900000001' AND p.deleted=0 LIMIT 1
                """, Long.class);
        Long userId = jdbc.queryForObject(
                "SELECT user_id FROM patient WHERE id=?", Long.class, patientId);
        LoginUser user = new LoginUser(userId, "13900000001", "患者A", "patient",
                List.of(new SimpleGrantedAuthority("patient:self")));

        Long emptyConversationId = insertConversation(userId, patientId, "空会话", "NOW()");
        Long oldConversationId = insertConversation(userId, patientId, "旧问题摘要",
                "DATE_SUB(NOW(), INTERVAL 1 DAY)");
        Long recentConversationId = insertConversation(userId, patientId, "新问题摘要", "NOW()");
        insertUserMessage(oldConversationId, "上次咨询");
        insertUserMessage(recentConversationId, "最近咨询");

        Map<String, Object> history = aiService.conversations(user, patientId, 1, 50);
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> records = (List<Map<String, Object>>) history.get("records");

        assertEquals(2L, records.stream().filter(record -> {
            long id = ((Number) record.get("id")).longValue();
            return id == oldConversationId || id == recentConversationId;
        }).count());
        int recentIndex = indexOf(records, recentConversationId);
        int oldIndex = indexOf(records, oldConversationId);
        assertEquals(true, recentIndex >= 0);
        assertEquals(true, oldIndex >= 0);
        assertEquals(true, recentIndex < oldIndex);
        assertEquals(false, records.stream().anyMatch(record ->
                ((Number) record.get("id")).longValue() == emptyConversationId));
    }

    private int indexOf(List<Map<String, Object>> records, Long conversationId) {
        for (int index = 0; index < records.size(); index++) {
            if (((Number) records.get(index).get("id")).longValue() == conversationId) {
                return index;
            }
        }
        return -1;
    }

    private Long insertConversation(Long userId, Long patientId, String title, String timestamp) {
        jdbc.update("""
                INSERT INTO ai_conversation(user_id,patient_id,title,create_time,update_time,deleted)
                VALUES (?,?,?,%s,%s,0)
                """.formatted(timestamp, timestamp), userId, patientId, title);
        return jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }

    private void insertUserMessage(Long conversationId, String content) {
        jdbc.update("""
                INSERT INTO ai_message(conversation_id,role,content,create_time,update_time,deleted)
                VALUES (?,'user',?,NOW(),NOW(),0)
                """, conversationId, content);
    }
}
