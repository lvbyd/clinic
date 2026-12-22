package com.clinic;

import com.clinic.common.BizException;
import com.clinic.common.ErrorCode;
import com.clinic.module.auth.dto.LoginDTO;
import com.clinic.module.auth.dto.LoginVO;
import com.clinic.module.auth.service.AuthService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
@Transactional
class LoginAuditIntegrationTest {

    private static final String DEMO_HASH =
            "$2a$10$4l6AP/icorq1hAJepnecleA7EKafKDA9tGzGdhiQ427xjAogAmyYC";

    @Autowired JdbcTemplate jdbc;
    @Autowired AuthService authService;

    @Test
    void loginSuccessAuditsActualAccountAndIdentifierType() {
        LoginVO numberLogin = authService.login(new LoginDTO("doctor4", "123456"));
        assertEquals("doctor4", numberLogin.user().username());
        Map<String, Object> byNumber = latestLogin("LOGIN_SUCCESS", "doctor4");
        assertTrue(text(byNumber, "summary").contains("实际账号=doctor4"));
        assertTrue(text(byNumber, "summary").contains("登录标识=doctor4"));
        assertTrue(text(byNumber, "summary").contains("标识类型=编号"));
        assertTrue(text(byNumber, "before_data").contains("登录标识类型=编号"));
        assertEquals("王建国", byNumber.get("operator_name"));

        LoginVO nameLogin = authService.login(new LoginDTO("王建国", "123456"));
        assertEquals("doctor4", nameLogin.user().username());
        Map<String, Object> byName = latestLogin("LOGIN_SUCCESS", "doctor4");
        assertTrue(text(byName, "summary").contains("登录标识=王建国"));
        assertTrue(text(byName, "summary").contains("标识类型=姓名"));
        assertTrue(text(byName, "summary").contains("实际账号=doctor4"));
        assertTrue(text(byName, "after_data").contains("实际账号=doctor4"));

        LoginVO phoneLogin = authService.login(new LoginDTO("13900000001", "123456"));
        assertEquals("patient", phoneLogin.user().roleCode());
        Map<String, Object> byPhone = latestLogin("LOGIN_SUCCESS", "13900000001");
        assertTrue(text(byPhone, "summary").contains("标识类型=手机号"));
        assertTrue(text(byPhone, "summary").contains("实际账号=13900000001"));
    }

    @Test
    void loginFailureAuditsReasonCategoryWithoutPassword() {
        String secret = "WrongSecret987!";
        BizException wrongPassword = assertThrows(BizException.class,
                () -> authService.login(new LoginDTO("doctor4", secret)));
        assertEquals(ErrorCode.LOGIN_FAILED, wrongPassword.getErrorCode());
        Map<String, Object> passwordRow = latestLogin("LOGIN_FAILED", "doctor4");
        assertTrue(text(passwordRow, "summary").contains("原因类别=密码错误"));
        assertTrue(text(passwordRow, "summary").contains("标识类型=编号"));
        assertTrue(text(passwordRow, "summary").contains("实际账号=doctor4"));
        for (String column : new String[]{"summary", "before_data", "after_data"}) {
            String value = text(passwordRow, column);
            assertFalse(value.contains(secret), column + " 不能记录登录密码");
            assertFalse(value.contains("123456"), column + " 不能记录真实密码");
        }

        assertThrows(BizException.class, () -> authService.login(new LoginDTO("doctor", "123456")));
        Map<String, Object> legacyRow = latestLogin("LOGIN_FAILED", "doctor");
        assertTrue(text(legacyRow, "summary").contains("原因类别=旧编号账号不存在"));

        assertThrows(BizException.class, () -> authService.login(new LoginDTO("no_such_user_x", "123456")));
        Map<String, Object> missingRow = latestLogin("LOGIN_FAILED", "no_such_user_x");
        assertTrue(text(missingRow, "summary").contains("原因类别=账号不存在"));

        BizException nonDoctorName = assertThrows(BizException.class,
                () -> authService.login(new LoginDTO("陈国强", "123456")));
        assertEquals(ErrorCode.BIZ_ERROR, nonDoctorName.getErrorCode());
        Map<String, Object> nonDoctorRow = latestByNameFailure("陈国强");
        assertTrue(text(nonDoctorRow, "summary").contains("原因类别=非医生账号不支持姓名登录"));
        assertTrue(text(nonDoctorRow, "summary").contains("标识类型=姓名"));

        jdbc.update("""
                INSERT INTO sys_user(username,password,real_name,phone,role_id,status,create_by,deleted)
                VALUES (?,?,'测试停用',?, (SELECT id FROM sys_role WHERE role_code='doctor'),0,'test',0)
                """, "audit_disabled_user", DEMO_HASH, "13977770009");
        BizException disabled = assertThrows(BizException.class,
                () -> authService.login(new LoginDTO("audit_disabled_user", "123456")));
        assertEquals(ErrorCode.ACCOUNT_DISABLED, disabled.getErrorCode());
        Map<String, Object> disabledRow = latestLogin("LOGIN_FAILED", "audit_disabled_user");
        assertTrue(text(disabledRow, "summary").contains("原因类别=账号已停用"));
    }

    @Test
    void resignedDoctorNameLoginIsRejectedAndAudited() {
        jdbc.update("""
                UPDATE employee e JOIN sys_user u ON u.id = e.user_id
                SET e.status = 0
                WHERE u.username = 'doctor41'
                """);
        BizException resigned = assertThrows(BizException.class,
                () -> authService.login(new LoginDTO("邓凯文", "123456")));
        assertTrue(resigned.getMessage().contains("离职"));
        Map<String, Object> auditRow = latestByNameFailure("邓凯文");
        assertTrue(text(auditRow, "summary").contains("原因类别=离职医生不支持姓名登录"));
        assertTrue(text(auditRow, "summary").contains("实际账号=doctor41"));
        assertEquals("doctor41", auditRow.get("biz_no"));

        LoginVO numbered = authService.login(new LoginDTO("doctor41", "123456"));
        assertEquals("邓凯文", numbered.user().realName());
        assertNotNull(numbered.token());
    }

    private Map<String, Object> latestLogin(String actionCode, String bizNo) {
        return jdbc.queryForMap("""
                SELECT * FROM operation_audit_log
                WHERE module_code='AUTH' AND action_code=? AND biz_no=?
                ORDER BY id DESC LIMIT 1
                """, actionCode, bizNo);
    }

    private Map<String, Object> latestByNameFailure(String loginName) {
        return jdbc.queryForMap("""
                SELECT * FROM operation_audit_log
                WHERE module_code='AUTH' AND action_code='LOGIN_FAILED'
                  AND summary LIKE CONCAT('%登录标识=', ?, '%')
                ORDER BY id DESC LIMIT 1
                """, loginName);
    }

    private String text(Map<String, Object> row, String column) {
        Object value = row.get(column);
        return value == null ? "" : value.toString();
    }
}
