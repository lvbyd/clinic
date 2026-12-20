package com.clinic.security;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.clinic.module.auth.dto.MenuVO;
import com.clinic.module.system.entity.SysPermission;
import com.clinic.module.system.entity.SysRole;
import com.clinic.module.system.entity.SysRolePermission;
import com.clinic.module.system.mapper.SysPermissionMapper;
import com.clinic.module.system.mapper.SysRoleMapper;
import com.clinic.module.system.mapper.SysRolePermissionMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.stereotype.Component;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class PermissionService {
    private static final Logger log = LoggerFactory.getLogger(PermissionService.class);
    public static final String ROLE_ADMIN = "admin";
    public static final String ROLE_DOCTOR = "doctor";
    public static final String ROLE_PHARMACIST = "pharmacist";
    public static final String ROLE_CASHIER = "cashier";
    public static final String ROLE_PATIENT = "patient";
    public static final String ROLE_EXAMINER = "examiner";
    public static final String ROLE_REGISTRAR = "registrar";

    public static final List<String> ALL_PERMISSIONS = List.of(
            "basic:view", "basic:add", "basic:edit", "basic:delete",
            "schedule:view", "schedule:add", "schedule:edit", "schedule:delete",
            "reg:view", "reg:add", "reg:cancel", "clinic:view", "clinic:prescribe",
            "pharmacy:view", "pharmacy:dispense", "stock:view", "stock:edit", "dispense:trace",
            "charge:view", "charge:add", "charge:refund", "payment:view", "report:view",
            "system:view", "system:edit", "patient:self", "audit:view", "hospital:view",
            "hospital:edit", "exam:view", "exam:order", "exam:execute", "exam:report",
            "record:view", "record:edit", "patient:manage");

    /**
     * 管理员是运营与只读治理角色，不能通过系统管理页重新获得临床、发药、收费或患者写权限。
     */
    public static final List<String> ADMIN_FORBIDDEN_PERMISSIONS = List.of(
            "menu:clinic", "menu:exam", "menu:dispense", "menu:stock", "menu:charge",
            "clinic:view", "clinic:prescribe", "reg:add", "reg:cancel",
            "exam:view", "exam:order", "exam:execute", "exam:report",
            "pharmacy:view", "pharmacy:dispense", "stock:view", "stock:edit", "dispense:trace",
            "charge:view", "charge:add", "charge:refund", "payment:view",
            "record:edit", "patient:manage", "patient:self");

    private static final Map<String, List<String>> LEGACY_PERMISSIONS = Map.of(
            ROLE_ADMIN, List.of("basic:view", "basic:add", "basic:edit", "basic:delete",
                    "schedule:view", "schedule:add", "schedule:edit", "schedule:delete",
                    "reg:view", "report:view", "audit:view", "hospital:view", "hospital:edit",
                    "system:view", "system:edit", "record:view"),
            ROLE_DOCTOR, List.of("clinic:view", "clinic:prescribe", "reg:view", "schedule:view",
                    "record:view", "record:edit", "exam:view", "exam:order", "exam:report"),
            ROLE_PHARMACIST, List.of("pharmacy:view", "pharmacy:dispense", "stock:view", "stock:edit", "dispense:trace"),
            ROLE_CASHIER, List.of("charge:view", "charge:add", "charge:refund", "payment:view"),
            ROLE_REGISTRAR, List.of("reg:view", "reg:add", "reg:cancel", "schedule:view"),
            ROLE_PATIENT, List.of("patient:self"),
            ROLE_EXAMINER, List.of("exam:view", "exam:execute", "exam:report", "record:view"));

    private static final Map<String, List<MenuVO>> LEGACY_MENUS = Map.of(
            ROLE_ADMIN, List.of(
                    new MenuVO("/dashboard", "工作台"), new MenuVO("/registration", "挂号台"),
                    new MenuVO("/schedule", "排班号源"), new MenuVO("/report", "统计报表"),
                    new MenuVO("/audit", "操作审计"),
                    new MenuVO("/hospital", "医院信息管理"), new MenuVO("/basic/department", "科室管理"),
                    new MenuVO("/basic/employee", "职工管理"), new MenuVO("/basic/medicine", "药品目录"),
                    new MenuVO("/basic/patient", "患者档案"), new MenuVO("/system", "系统管理")),
            ROLE_DOCTOR, List.of(new MenuVO("/dashboard", "工作台"), new MenuVO("/clinic/queue", "医生接诊")),
            ROLE_PHARMACIST, List.of(new MenuVO("/dashboard", "工作台"), new MenuVO("/pharmacy/dispense", "药房发药"),
                    new MenuVO("/pharmacy/stock", "药品库存")),
            ROLE_CASHIER, List.of(new MenuVO("/dashboard", "工作台"), new MenuVO("/charge", "收费结算")),
            ROLE_REGISTRAR, List.of(new MenuVO("/dashboard", "工作台"),
                    new MenuVO("/registration", "挂号台")),
            ROLE_EXAMINER, List.of(new MenuVO("/dashboard", "工作台"), new MenuVO("/exam/workbench", "检查工作台")),
            ROLE_PATIENT, List.of(new MenuVO("/patient/home", "患者首页"), new MenuVO("/patient/booking", "在线挂号"),
                    new MenuVO("/patient/appointments", "我的挂号"), new MenuVO("/patient/slips", "医生处方单"),
                    new MenuVO("/patient/exams", "检查报告"), new MenuVO("/patient/records", "我的病历"),
                    new MenuVO("/patient/prescriptions", "缴费取药"), new MenuVO("/patient/hospital", "医院信息"),
                    new MenuVO("/patient/profile", "个人中心")));

    private final SysPermissionMapper permissionMapper;
    private final SysRolePermissionMapper rolePermissionMapper;
    private final SysRoleMapper roleMapper;
    private final Map<String, RoleAccess> cache = new ConcurrentHashMap<>();

    public PermissionService(SysPermissionMapper permissionMapper,
                             SysRolePermissionMapper rolePermissionMapper,
                             SysRoleMapper roleMapper) {
        this.permissionMapper = permissionMapper;
        this.rolePermissionMapper = rolePermissionMapper;
        this.roleMapper = roleMapper;
    }

    public List<SimpleGrantedAuthority> permissionsOf(String roleCode) {
        return permissionCodesOf(roleCode).stream().map(SimpleGrantedAuthority::new).toList();
    }

    public List<String> permissionCodesOf(String roleCode) {
        return access(roleCode).codes();
    }

    public List<String> permissionCodesOfRoleId(Long roleId) {
        SysRole role = roleMapper.selectById(roleId);
        return role == null ? List.of() : permissionCodesOf(role.getRoleCode());
    }

    public List<MenuVO> menusOf(String roleCode) {
        return access(roleCode).menus();
    }

    public void invalidateCache() {
        cache.clear();
    }

    private RoleAccess access(String roleCode) {
        return cache.computeIfAbsent(roleCode == null ? "" : roleCode, this::loadAccess);
    }

    private RoleAccess loadAccess(String roleCode) {
        try {
            SysRole role = roleMapper.selectOne(Wrappers.<SysRole>lambdaQuery()
                    .eq(SysRole::getRoleCode, roleCode).last("LIMIT 1"));
            if (role != null && permissionMapper.selectCount(Wrappers.emptyWrapper()) > 0) {
                List<Long> ids = rolePermissionMapper.selectList(Wrappers.<SysRolePermission>lambdaQuery()
                                .eq(SysRolePermission::getRoleId, role.getId()))
                        .stream().map(SysRolePermission::getPermissionId).toList();
                if (!ids.isEmpty()) {
                    List<SysPermission> permissions = permissionMapper.selectList(
                            Wrappers.<SysPermission>lambdaQuery().in(SysPermission::getId, ids)
                                    .eq(SysPermission::getStatus, 1));
                    List<String> codes = permissions.stream()
                            .filter(p -> p.getPermType() == null || p.getPermType() != 1)
                            .map(SysPermission::getPermCode).distinct().sorted().toList();
                    List<MenuVO> menus = permissions.stream()
                            .filter(p -> p.getPermType() != null && p.getPermType() == 1
                                    && p.getPath() != null && !p.getPath().isBlank())
                            .sorted(Comparator.comparing(p -> p.getSortNo() == null ? Integer.MAX_VALUE : p.getSortNo()))
                            .map(p -> new MenuVO(p.getPath(), p.getPermName())).toList();
                    return new RoleAccess(codes, menus);
                }
            }
        } catch (Exception exception) {
            log.error("权限表不可用，角色 {} 使用兼容回退配置；请执行 sql/m11_schema.sql", roleCode, exception);
        }
        List<String> codes = LEGACY_PERMISSIONS.getOrDefault(roleCode, List.of());
        if (codes.isEmpty()) {
            throw new IllegalStateException("角色不存在或未配置任何权限：" + roleCode);
        }
        return new RoleAccess(codes, LEGACY_MENUS.getOrDefault(roleCode,
                List.of(new MenuVO("/dashboard", "工作台"))));
    }

    private record RoleAccess(List<String> codes, List<MenuVO> menus) {
    }
}
