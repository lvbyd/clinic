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

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
@Transactional
class RolePermissionSelfHealIntegrationTest {

    @Autowired JdbcTemplate jdbc;

    @Test
    void restoresSoftDeletedDefaultRelationshipsAndIsRepeatable() {
        Long roleId = jdbc.queryForObject(
                "SELECT id FROM sys_role WHERE role_code='admin'", Long.class);
        Long permissionId = jdbc.queryForObject(
                "SELECT id FROM sys_permission WHERE perm_code='report:view' AND deleted=0", Long.class);
        jdbc.update("UPDATE sys_role SET customized=0 WHERE id=?", roleId);
        jdbc.update("UPDATE sys_role_permission SET customized=0,create_by='test-seed' WHERE role_id=?",
                roleId);
        jdbc.update("""
                UPDATE sys_role_permission
                SET deleted=1,customized=0
                WHERE role_id=? AND permission_id=?
                """, roleId, permissionId);

        applyM33();

        assertEquals(0, jdbc.queryForObject("""
                SELECT deleted FROM sys_role_permission
                WHERE role_id=? AND permission_id=?
                """, Integer.class, roleId, permissionId));
        int active = jdbc.queryForObject(
                "SELECT COUNT(*) FROM sys_role_permission WHERE deleted=0", Integer.class);

        applyM33();

        assertEquals(active, jdbc.queryForObject(
                "SELECT COUNT(*) FROM sys_role_permission WHERE deleted=0", Integer.class));
    }

    @Test
    void doesNotReAddPermissionsRemovedFromACustomizedRole() {
        Long roleId = jdbc.queryForObject(
                "SELECT id FROM sys_role WHERE role_code='admin'", Long.class);
        Long missingPermissionId = jdbc.queryForObject(
                "SELECT id FROM sys_permission WHERE perm_code='report:view' AND deleted=0", Long.class);
        jdbc.update("UPDATE sys_role SET customized=1 WHERE id=?", roleId);
        jdbc.update("DELETE FROM sys_role_permission WHERE role_id=?", roleId);

        applyM33();

        assertEquals(0, jdbc.queryForObject("""
                SELECT COUNT(*) FROM sys_role_permission
                WHERE role_id=? AND permission_id=? AND deleted=0
                """, Integer.class, roleId, missingPermissionId));
        assertEquals(0, jdbc.queryForObject(
                "SELECT COUNT(*) FROM sys_role_permission WHERE role_id=? AND deleted=0",
                Integer.class, roleId));
        assertEquals(1, jdbc.queryForObject(
                "SELECT customized FROM sys_role WHERE id=?", Integer.class, roleId));
    }

    @Test
    void auditHistoryProtectsRolesPreviouslySavedWithAnEmptyPermissionSet() {
        Long roleId = jdbc.queryForObject(
                "SELECT id FROM sys_role WHERE role_code='admin'", Long.class);
        jdbc.update("UPDATE sys_role SET customized=0 WHERE id=?", roleId);
        jdbc.update("DELETE FROM sys_role_permission WHERE role_id=?", roleId);
        jdbc.update("""
                INSERT INTO operation_audit_log
                (module_code,action_code,biz_type,biz_id,operator_name,summary,create_time,deleted)
                VALUES ('SYSTEM','ROLE_PERMISSION_UPDATE','SYS_ROLE',?,'测试','权限：',NOW(),0)
                """, roleId);

        applyM33();

        assertEquals(1, jdbc.queryForObject(
                "SELECT customized FROM sys_role WHERE id=?", Integer.class, roleId));
        assertEquals(0, jdbc.queryForObject(
                "SELECT COUNT(*) FROM sys_role_permission WHERE role_id=? AND deleted=0",
                Integer.class, roleId));
        assertEquals(0, jdbc.queryForObject("""
                SELECT COUNT(*) FROM sys_permission
                WHERE perm_code='menu:dashboard' AND perm_name='menu:dashboard'
                   OR perm_code='menu:dashboard' AND (path IS NULL OR status<>1)
                """, Integer.class));
    }

    @Test
    void restoresMissingRoleAndPermissionSeedRows() {
        Long roleId = jdbc.queryForObject(
                "SELECT id FROM sys_role WHERE role_code='patient'", Long.class);
        Long permissionId = jdbc.queryForObject(
                "SELECT id FROM sys_permission WHERE perm_code='patient:self'", Long.class);
        jdbc.update("DELETE FROM sys_role_permission WHERE role_id=? OR permission_id=?",
                roleId, permissionId);
        jdbc.update("DELETE FROM sys_role WHERE id=?", roleId);
        jdbc.update("DELETE FROM sys_permission WHERE id=?", permissionId);

        applyM33();

        Long restoredRoleId = jdbc.queryForObject(
                "SELECT id FROM sys_role WHERE role_code='patient'", Long.class);
        Long restoredPermissionId = jdbc.queryForObject(
                "SELECT id FROM sys_permission WHERE perm_code='patient:self'", Long.class);
        assertTrue(jdbc.queryForObject("""
                SELECT COUNT(*) FROM sys_role_permission
                WHERE role_id=? AND permission_id=? AND deleted=0
                """, Integer.class, restoredRoleId, restoredPermissionId) > 0);
    }

    private void applyM33() {
        jdbc.execute((ConnectionCallback<Void>) connection -> {
            ScriptUtils.executeSqlScript(connection, new EncodedResource(
                    new FileSystemResource(Path.of("sql", "m33_role_permission_self_heal.sql")),
                    StandardCharsets.UTF_8));
            return null;
        });
    }
}
