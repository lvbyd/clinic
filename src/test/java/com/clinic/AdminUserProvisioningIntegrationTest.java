package com.clinic;

import com.clinic.common.BizException;
import com.clinic.module.auth.dto.ChangePasswordDTO;
import com.clinic.module.auth.dto.LoginDTO;
import com.clinic.module.auth.dto.LoginVO;
import com.clinic.module.auth.service.AuthService;
import com.clinic.module.system.dto.CreateUserDTO;
import com.clinic.module.system.dto.CreateUserVO;
import com.clinic.module.system.dto.EmployeeOptionVO;
import com.clinic.module.system.dto.SaveRolePermissionsDTO;
import com.clinic.module.system.dto.UserDisableCheckVO;
import com.clinic.module.system.dto.UsernameSuggestionVO;
import com.clinic.module.system.service.SystemManageService;
import com.clinic.security.JwtUtils;
import com.clinic.security.PermissionService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.sql.PreparedStatement;
import java.sql.Statement;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AdminUserProvisioningIntegrationTest {

    private static final String DEMO_HASH =
            "$2a$10$4l6AP/icorq1hAJepnecleA7EKafKDA9tGzGdhiQ427xjAogAmyYC";

    @Autowired JdbcTemplate jdbc;
    @Autowired SystemManageService systemManageService;
    @Autowired AuthService authService;
    @Autowired PermissionService permissionService;
    @Autowired JwtUtils jwtUtils;
    @Autowired MockMvc mockMvc;

    @Test
    void adminCreatesDoctorAccountBoundToEmployeeAndDoctorCanLoginAndSeeQueue() throws Exception {
        long employeeId = insertEmployee("T9001", "测试医生甲", 1, "13990000001");
        CreateUserVO created = systemManageService.createUser(
                new CreateUserDTO("doctor9001", null, "13990000001", roleId("doctor"), null, employeeId),
                adminId());

        assertEquals("doctor9001", created.username());
        assertEquals("测试医生甲", created.realName());
        assertEquals("doctor", created.roleCode());
        assertEquals(employeeId, created.employeeId());
        assertTrue(created.mustChangePassword());
        assertTrue(created.loginHint().contains("测试医生甲"));
        assertEquals(created.id(), employeeUserId(employeeId));
        assertEquals("测试医生甲", jdbc.queryForObject(
                "SELECT real_name FROM sys_user WHERE id=?", String.class, created.id()));

        LoginVO byNumber = authService.login(new LoginDTO("doctor9001", "123456"));
        assertEquals("doctor9001", byNumber.user().username());
        assertEquals("doctor", byNumber.user().roleCode());
        assertTrue(byNumber.user().mustChangePassword());

        LoginVO byName = authService.login(new LoginDTO("测试医生甲", "123456"));
        assertEquals("doctor9001", byName.user().username());

        assertEquals(1, count("SELECT COUNT(*) FROM operation_audit_log WHERE action_code='USER_CREATE' AND biz_no='doctor9001'"));
        assertEquals(1, count("SELECT COUNT(*) FROM operation_audit_log WHERE action_code='USER_EMPLOYEE_BIND' AND biz_id=" + employeeId));

        String token = jwtUtils.createToken(created.id(), "doctor9001", "doctor");
        mockMvc.perform(get("/api/clinic/queue").header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403));

        authService.changeOwnPassword(created.id(), new ChangePasswordDTO("123456", "Doctor9001abc"));
        assertEquals(0, jdbc.queryForObject(
                "SELECT must_change_password FROM sys_user WHERE id=?", Integer.class, created.id()));
        assertEquals(1, count("SELECT COUNT(*) FROM operation_audit_log WHERE action_code='USER_INITIAL_PASSWORD_CHANGE' AND biz_id=" + created.id()));

        String refreshed = jwtUtils.createToken(created.id(), "doctor9001", "doctor");
        mockMvc.perform(get("/api/clinic/queue").header("Authorization", "Bearer " + refreshed))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));
        assertEquals("doctor9001", authService.login(new LoginDTO("doctor9001", "Doctor9001abc")).user().username());
    }

    @Test
    void duplicateUsernameIsRejectedIncludingSoftDeletedAccounts() {
        long employeeId = insertEmployee("T9002", "测试医生乙", 1, "13990000002");
        BizException existing = assertThrows(BizException.class, () -> systemManageService.createUser(
                new CreateUserDTO("admin", null, "13990000002", roleId("doctor"), null, employeeId), adminId()));
        assertTrue(existing.getMessage().contains("已被占用"));

        jdbc.update("""
                INSERT INTO sys_user (username,password,real_name,phone,role_id,status,must_change_password,
                                      create_time,update_time,create_by,deleted)
                VALUES ('ghostdoc',?,'幽灵医生','13990000098',?,0,0,NOW(),NOW(),'test',1)
                """, DEMO_HASH, roleId("doctor"));
        BizException softDeleted = assertThrows(BizException.class, () -> systemManageService.createUser(
                new CreateUserDTO("ghostdoc", null, "13990000002", roleId("doctor"), null, employeeId), adminId()));
        assertTrue(softDeleted.getMessage().contains("已被占用"));
        assertEquals(0, count("SELECT COUNT(*) FROM sys_user WHERE username='ghostdoc' AND deleted=0"));
        assertEquals(0, count("SELECT COUNT(*) FROM operation_audit_log WHERE action_code='USER_CREATE' AND biz_no='ghostdoc'"));
    }

    @Test
    void duplicatePhoneAndAlreadyBoundEmployeeAreRejected() {
        long employeeId = insertEmployee("T9003", "测试医生丙", 1, "13990000003");
        BizException phoneTaken = assertThrows(BizException.class, () -> systemManageService.createUser(
                new CreateUserDTO("doctor9003", null, "13900000001", roleId("doctor"), null, employeeId), adminId()));
        assertTrue(phoneTaken.getMessage().contains("手机号"));

        Long boundEmployeeId = jdbc.queryForObject(
                "SELECT id FROM employee WHERE emp_type=1 AND user_id IS NOT NULL AND deleted=0 ORDER BY id LIMIT 1",
                Long.class);
        Long boundUserId = employeeUserId(boundEmployeeId);
        BizException bound = assertThrows(BizException.class, () -> systemManageService.createUser(
                new CreateUserDTO("doctor9004", null, "13990000004", roleId("doctor"), null, boundEmployeeId), adminId()));
        assertTrue(bound.getMessage().contains("已绑定"));
        assertEquals(boundUserId, employeeUserId(boundEmployeeId));
        assertEquals(0, count("SELECT COUNT(*) FROM sys_user WHERE username='doctor9004' AND deleted=0"));
    }

    @Test
    void roleAndEmployeeTypeMustMatch() {
        long doctorEmployee = insertEmployee("T9005", "测试医生丁", 1, "13990000005");
        long pharmacistEmployee = insertEmployee("T9006", "测试药师甲", 2, "13990000006");

        BizException doctorWithPharmacist = assertThrows(BizException.class, () -> systemManageService.createUser(
                new CreateUserDTO("doctor9005", null, "13990000005", roleId("doctor"), null, pharmacistEmployee), adminId()));
        assertTrue(doctorWithPharmacist.getMessage().contains("只能绑定医生职工"));

        BizException pharmacistWithDoctor = assertThrows(BizException.class, () -> systemManageService.createUser(
                new CreateUserDTO("pharmacist9005", null, "13990000006", roleId("pharmacist"), null, doctorEmployee), adminId()));
        assertTrue(pharmacistWithDoctor.getMessage().contains("只能绑定药师职工"));

        BizException missingEmployee = assertThrows(BizException.class, () -> systemManageService.createUser(
                new CreateUserDTO("doctor9006", null, "13990000007", roleId("doctor"), null, null), adminId()));
        assertTrue(missingEmployee.getMessage().contains("必须绑定职工"));

        assertEquals(0, count("SELECT COUNT(*) FROM sys_user WHERE username IN ('doctor9005','pharmacist9005','doctor9006')"));
        assertNull(employeeUserId(doctorEmployee));
        assertNull(employeeUserId(pharmacistEmployee));
    }

    @Test
    void patientRoleAndAdminEmployeeBindingAreRejected() {
        BizException patient = assertThrows(BizException.class, () -> systemManageService.createUser(
                new CreateUserDTO("patient9001", "测试患者", "13990000008", roleId("patient"), null, null), adminId()));
        assertTrue(patient.getMessage().contains("患者账号"));

        long employeeId = insertEmployee("T9007", "测试医生戊", 1, "13990000009");
        BizException adminWithEmployee = assertThrows(BizException.class, () -> systemManageService.createUser(
                new CreateUserDTO("admin9001", "测试管理员", "13990000009", roleId("admin"), null, employeeId), adminId()));
        assertTrue(adminWithEmployee.getMessage().contains("管理员账号不能绑定职工"));
    }

    @Test
    void adminCannotGrantClinicalPermissionsToAdminRole() {
        List<Long> permissionIds = jdbc.queryForList(
                "SELECT id FROM sys_permission WHERE perm_code IN ('menu:system','system:view','system:edit','clinic:prescribe','charge:add')",
                Long.class);
        BizException blocked = assertThrows(BizException.class, () -> systemManageService.saveRolePermissions(
                roleId("admin"), new SaveRolePermissionsDTO(permissionIds), adminId()));
        assertTrue(blocked.getMessage().contains("管理员角色不能授予"));
        assertFalse(permissionService.permissionCodesOf("admin").contains("clinic:prescribe"));
        assertFalse(permissionService.permissionCodesOf("admin").contains("charge:add"));
        assertTrue(permissionService.permissionCodesOf("admin").contains("system:user:add"));
        assertTrue(count("SELECT COUNT(*) FROM operation_audit_log WHERE action_code='ROLE_PERMISSION_BLOCKED' AND biz_id=" + roleId("admin")) >= 1);
    }

    @Test
    void usernameSuggestionContinuesExistingNumberingAndOptionsOnlyListUnboundStaff() {
        long employeeId = insertEmployee("T9008", "测试医生己", 1, "13990000010");
        UsernameSuggestionVO suggestion = systemManageService.suggestUsername("doctor");
        int maxExisting = jdbc.queryForObject(
                "SELECT COALESCE(MAX(CAST(SUBSTRING(username,7) AS UNSIGNED)),0) FROM sys_user WHERE username REGEXP '^doctor[0-9]+$'",
                Integer.class);
        assertEquals("doctor" + (maxExisting + 1), suggestion.username());

        List<EmployeeOptionVO> options = systemManageService.employeeOptions("doctor");
        assertTrue(options.stream().anyMatch(item -> item.id().equals(employeeId)));
        assertTrue(options.stream().allMatch(item -> item.empType() == 1));
        assertTrue(systemManageService.employeeOptions("admin").isEmpty());
        assertNotEquals(0, options.size());
    }

    @Test
    void disableCheckReportsPendingRegistrationsForDoctorAccounts() {
        long employeeId = insertEmployee("T9009", "测试医生庚", 1, "13990000011");
        CreateUserVO created = systemManageService.createUser(
                new CreateUserDTO("doctor9009", null, "13990000011", roleId("doctor"), null, employeeId), adminId());
        Long patientId = jdbc.queryForObject("SELECT id FROM patient WHERE deleted=0 ORDER BY id LIMIT 1", Long.class);
        Long deptId = jdbc.queryForObject("SELECT id FROM department WHERE deleted=0 ORDER BY id LIMIT 1", Long.class);
        jdbc.update("""
                INSERT INTO registration (reg_no,patient_id,doctor_id,dept_id,schedule_id,reg_fee,source,visit_status,
                                          active_flag,reg_time,create_time,update_time,create_by,deleted)
                VALUES ('T-REG-9009',?,?,?,0,10.00,1,1,1,NOW(),NOW(),NOW(),'test',0)
                """, patientId, employeeId, deptId);

        UserDisableCheckVO check = systemManageService.disableCheck(created.id());
        assertTrue(check.doctor());
        assertEquals(1, check.pendingRegistrationCount());
        assertEquals("T-REG-9009", check.pendingRegistrations().get(0).regNo());

        UserDisableCheckVO adminCheck = systemManageService.disableCheck(adminId());
        assertFalse(adminCheck.doctor());
        assertEquals(0, adminCheck.pendingRegistrationCount());
    }

    private long roleId(String roleCode) {
        return jdbc.queryForObject("SELECT id FROM sys_role WHERE role_code=?", Long.class, roleCode);
    }

    private long adminId() {
        return jdbc.queryForObject("SELECT id FROM sys_user WHERE username='admin' AND deleted=0", Long.class);
    }

    private long insertEmployee(String empNo, String name, int empType, String phone) {
        Long deptId = jdbc.queryForObject("SELECT id FROM department WHERE deleted=0 ORDER BY id LIMIT 1", Long.class);
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            PreparedStatement ps = connection.prepareStatement("""
                    INSERT INTO employee (emp_no,name,gender,title,emp_type,dept_id,specialty,phone,status,
                                          create_time,update_time,create_by,deleted)
                    VALUES (?,?,1,'主治医师',?,?,?,?,1,NOW(),NOW(),'test',0)
                    """, Statement.RETURN_GENERATED_KEYS);
            ps.setString(1, empNo);
            ps.setString(2, name);
            ps.setInt(3, empType);
            ps.setLong(4, deptId);
            ps.setString(5, "测试专长");
            ps.setString(6, phone);
            return ps;
        }, keyHolder);
        return keyHolder.getKey().longValue();
    }

    private Long employeeUserId(Long employeeId) {
        return jdbc.queryForObject("SELECT user_id FROM employee WHERE id=?", Long.class, employeeId);
    }

    private long count(String sql) {
        return jdbc.queryForObject(sql, Long.class);
    }
}
