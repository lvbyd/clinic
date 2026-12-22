package com.clinic;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.clinic.common.BizException;
import com.clinic.common.ErrorCode;
import com.clinic.module.dashboard.service.DashboardService;
import com.clinic.module.audit.entity.OperationAuditLog;
import com.clinic.module.audit.mapper.OperationAuditLogMapper;
import com.clinic.module.system.dto.SaveRolePermissionsDTO;
import com.clinic.module.system.dto.UpdateUserPasswordDTO;
import com.clinic.module.system.dto.UpdateUserRoleDTO;
import com.clinic.module.system.mapper.SysPermissionMapper;
import com.clinic.module.system.mapper.SysRoleMapper;
import com.clinic.module.system.service.SystemManageService;
import com.clinic.module.system.entity.SysUser;
import com.clinic.module.system.mapper.SysUserMapper;
import com.clinic.security.LoginUser;
import com.clinic.security.PermissionService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Transactional
class RoleDashboardIntegrationTest {
    @Autowired PermissionService permissionService;
    @Autowired DashboardService dashboardService;
    @Autowired SysUserMapper userMapper;
    @Autowired SysRoleMapper roleMapper;
    @Autowired SysPermissionMapper permissionMapper;
    @Autowired OperationAuditLogMapper auditMapper;
    @Autowired SystemManageService systemManageService;

    @Test
    void administratorHasOperationsOnlyAndNoClinicalOrChargePermissions() {
        List<String> codes = permissionService.permissionCodesOf("admin");
        assertTrue(codes.containsAll(List.of("schedule:edit", "report:view", "audit:view",
                "hospital:edit", "basic:edit", "system:edit", "record:view")));
        for (String forbidden : List.of("clinic:view", "clinic:prescribe", "exam:order",
                "exam:execute", "exam:report", "pharmacy:view", "pharmacy:dispense",
                "stock:view", "stock:edit", "charge:view", "charge:add", "charge:refund",
                "record:edit", "reg:add", "reg:cancel", "patient:manage")) {
            assertFalse(codes.contains(forbidden), "管理员不应拥有权限：" + forbidden);
        }
        List<String> menus = permissionService.menusOf("admin").stream().map(menu -> menu.path()).toList();
        assertTrue(menus.containsAll(List.of("/dashboard", "/schedule", "/registration", "/report",
                "/hospital", "/basic/department", "/basic/employee", "/basic/medicine",
                "/basic/patient", "/audit", "/system")));
        assertFalse(menus.stream().anyMatch(path -> List.of("/clinic/queue", "/exam/workbench",
                "/pharmacy/dispense", "/pharmacy/stock", "/charge").contains(path)));
    }

    @Test
    void cashierHandlesBothChargeAndRegistrationFunctions() {
        List<String> cashier = permissionService.permissionCodesOf("cashier");
        assertTrue(cashier.containsAll(List.of("charge:view", "charge:add", "charge:refund",
                "payment:view", "reg:view", "reg:add", "reg:cancel", "schedule:view")));
        List<String> menus = permissionService.menusOf("cashier").stream().map(menu -> menu.path()).toList();
        assertTrue(menus.containsAll(List.of("/dashboard", "/registration", "/schedule", "/charge")));
        var cashierRole = roleMapper.selectOne(Wrappers.<com.clinic.module.system.entity.SysRole>lambdaQuery()
                .eq(com.clinic.module.system.entity.SysRole::getRoleCode, "cashier").last("LIMIT 1"));
        assertEquals("挂号收费员", cashierRole.getRoleName());
        assertNotNull(userMapper.selectOne(Wrappers.<SysUser>lambdaQuery()
                .eq(SysUser::getUsername, "cashier2").last("LIMIT 1")));
        assertNull(roleMapper.selectOne(Wrappers.<com.clinic.module.system.entity.SysRole>lambdaQuery()
                .eq(com.clinic.module.system.entity.SysRole::getRoleCode, "registrar").last("LIMIT 1")));
        assertNull(userMapper.selectOne(Wrappers.<SysUser>lambdaQuery()
                .eq(SysUser::getUsername, "registrar").last("LIMIT 1")));
    }

    @Test
    void everyRoleCardBuildsAndAdminCannotRequestClinicalCards() {
        for (String role : List.of("admin", "doctor", "examiner", "pharmacist", "cashier")) {
            LoginUser user = loginUser(role);
            for (String key : keysOf(role)) {
                var card = dashboardService.card(user, key);
                assertEquals(key, card.key());
                assertEquals(key, dashboardService.items(user, key).key());
            }
        }
        BizException denied = assertThrows(BizException.class,
                () -> dashboardService.card(loginUser("admin"), "doctor-waiting"));
        assertEquals(ErrorCode.FORBIDDEN, denied.getErrorCode());
    }

    @Test
    void operationalCardsNavigateToActionableListsAndDepartmentCountMatchesItems() {
        assertEquals("/exam/workbench?tab=waiting&overdue=1",
                dashboardService.card(loginUser("examiner"), "examiner-overdue").path());
        assertTrue(dashboardService.card(loginUser("pharmacist"), "pharmacist-dispensed-today")
                .path().startsWith("/pharmacy/dispense?status=3&date="));
        assertTrue(dashboardService.card(loginUser("cashier"), "cashier-collected-today")
                .path().contains("tab=records"));
        assertTrue(dashboardService.card(loginUser("cashier"), "cashier-collected-today")
                .path().contains("payStatus=2"));
        assertEquals("/charge?tab=pending&kind=registration",
                dashboardService.card(loginUser("cashier"), "cashier-pending-registration").path());
        assertEquals("/registration?checkinPending=1&visitStatus=1",
                dashboardService.card(loginUser("cashier"), "registrar-checkin-pending").path());
        assertEquals("/schedule?tight=1",
                dashboardService.card(loginUser("cashier"), "registrar-tight-departments").path());
        assertTrue(dashboardService.card(loginUser("cashier"), "registrar-cancellations-pending")
                .path().startsWith("/registration?cancelPending=1&visitStatus=5"));

        var departments = dashboardService.items(loginUser("admin"), "admin-departments");
        var departmentCard = dashboardService.card(loginUser("admin"), "admin-departments");
        assertEquals(departments.items().size(), Integer.parseInt(departmentCard.value()));
    }

    @Test
    void adminCannotRegrantClinicalPermissionsAndBlockedAttemptIsAudited() {
        var adminRole = roleMapper.selectOne(Wrappers.<com.clinic.module.system.entity.SysRole>lambdaQuery()
                .eq(com.clinic.module.system.entity.SysRole::getRoleCode, "admin").last("LIMIT 1"));
        List<Long> allIds = permissionMapper.selectList(Wrappers.emptyWrapper()).stream()
                .map(com.clinic.module.system.entity.SysPermission::getId).toList();
        assertThrows(BizException.class, () -> systemManageService.saveRolePermissions(
                adminRole.getId(), new SaveRolePermissionsDTO(allIds), 1L));
        assertFalse(permissionService.permissionCodesOf("admin").contains("clinic:prescribe"));
        assertFalse(permissionService.permissionCodesOf("admin").contains("pharmacy:dispense"));
        assertTrue(auditMapper.selectCount(Wrappers.<OperationAuditLog>lambdaQuery()
                .eq(OperationAuditLog::getActionCode, "ROLE_PERMISSION_BLOCKED")
                .eq(OperationAuditLog::getBizId, adminRole.getId())) > 0);
    }

    @Test
    void savingAnEmptyPermissionSetMarksTheRoleAsCustomizedAtRoleLevel() {
        var doctorRole = roleMapper.selectOne(Wrappers.<com.clinic.module.system.entity.SysRole>lambdaQuery()
                .eq(com.clinic.module.system.entity.SysRole::getRoleCode, "doctor").last("LIMIT 1"));
        systemManageService.saveRolePermissions(
                doctorRole.getId(), new SaveRolePermissionsDTO(List.of()), 1L);

        assertEquals(1, roleMapper.selectById(doctorRole.getId()).getCustomized());
        assertEquals(0, systemManageService.rolePermissionIds(doctorRole.getId()).size());
    }

    @Test
    void resettingAnotherUsersPasswordIsMarkedHighRiskInAudit() {
        var doctorRole = roleMapper.selectOne(Wrappers.<com.clinic.module.system.entity.SysRole>lambdaQuery()
                .eq(com.clinic.module.system.entity.SysRole::getRoleCode, "doctor").last("LIMIT 1"));
        SysUser doctor = userMapper.selectOne(Wrappers.<SysUser>lambdaQuery()
                .eq(SysUser::getRoleId, doctorRole.getId()).last("LIMIT 1"));
        systemManageService.updatePassword(doctor.getId(), new UpdateUserPasswordDTO("reset123"), 1L);
        OperationAuditLog log = auditMapper.selectOne(Wrappers.<OperationAuditLog>lambdaQuery()
                .eq(OperationAuditLog::getActionCode, "USER_PASSWORD_RESET")
                .eq(OperationAuditLog::getBizId, doctor.getId())
                .orderByDesc(OperationAuditLog::getId).last("LIMIT 1"));
        assertNotNull(log);
        assertTrue(log.getSummary().contains("高风险"));
        assertFalse(log.getAfterData().contains("reset123"));
    }

    @Test
    void adminCannotPromoteSelfOrAnyAccountIntoClinicalChargeOrDispenseRoles() {
        var adminRole = roleMapper.selectOne(Wrappers.<com.clinic.module.system.entity.SysRole>lambdaQuery()
                .eq(com.clinic.module.system.entity.SysRole::getRoleCode, "admin").last("LIMIT 1"));
        SysUser admin = userMapper.selectOne(Wrappers.<SysUser>lambdaQuery()
                .eq(SysUser::getRoleId, adminRole.getId()).last("LIMIT 1"));
        for (String protectedRole : List.of("doctor", "cashier", "pharmacist", "examiner")) {
            var target = roleMapper.selectOne(Wrappers.<com.clinic.module.system.entity.SysRole>lambdaQuery()
                    .eq(com.clinic.module.system.entity.SysRole::getRoleCode, protectedRole).last("LIMIT 1"));
            assertNotNull(target);
            assertThrows(BizException.class, () -> systemManageService.updateUserRole(
                    admin.getId(), new UpdateUserRoleDTO(target.getId()), admin.getId()));
            assertEquals(adminRole.getId(), userMapper.selectById(admin.getId()).getRoleId());
        }
        OperationAuditLog blocked = auditMapper.selectOne(Wrappers.<OperationAuditLog>lambdaQuery()
                .eq(OperationAuditLog::getActionCode, "ROLE_ASSIGNMENT_BLOCKED")
                .eq(OperationAuditLog::getBizId, admin.getId())
                .orderByDesc(OperationAuditLog::getId).last("LIMIT 1"));
        assertNotNull(blocked);
        assertTrue(blocked.getSummary().contains("高风险拦截"));
        assertTrue(blocked.getAfterData().contains("examiner"));
    }

    private List<String> keysOf(String role) {
        return switch (role) {
            case "admin" -> List.of("admin-registrations-today", "admin-revenue-today", "admin-exceptions",
                    "admin-departments", "admin-employees", "admin-visit-trend");
            case "doctor" -> List.of("doctor-waiting", "doctor-in-progress", "doctor-no-show", "doctor-report-reminders",
                    "doctor-followups-today", "doctor-schedule");
            case "examiner" -> List.of("examiner-waiting",
                    "examiner-reported-today", "examiner-overdue");
            case "pharmacist" -> List.of("pharmacist-dispense-pending", "pharmacist-stock-alerts",
                    "pharmacist-dispensed-today");
            case "cashier" -> List.of("cashier-pending-registration", "cashier-pending-exam", "cashier-pending-prescription",
                    "cashier-collected-today", "cashier-refunds-pending", "registrar-checkin-pending",
                    "registrar-tight-departments",
                    "registrar-cancellations-pending");
            default -> List.of();
        };
    }

    private LoginUser loginUser(String role) {
        String username = "doctor".equals(role) ? "doctor1" : role;
        SysUser account = userMapper.selectOne(Wrappers.<SysUser>lambdaQuery()
                .eq(SysUser::getUsername, username).last("LIMIT 1"));
        assertNotNull(account, "缺少演示账号：" + username);
        return new LoginUser(account.getId(), username, account.getRealName(), role,
                List.of(new SimpleGrantedAuthority("ROLE_" + role)));
    }
}
