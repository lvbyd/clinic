package com.clinic.security;

import com.clinic.module.auth.dto.MenuVO;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

@Component
public class PermissionService {

    public static final String ROLE_ADMIN = "admin";
    public static final String ROLE_DOCTOR = "doctor";
    public static final String ROLE_PHARMACIST = "pharmacist";
    public static final String ROLE_CASHIER = "cashier";
    public static final String ROLE_PATIENT = "patient";

    public static final List<String> ALL_PERMISSIONS = List.of(
            "basic:view", "basic:add", "basic:edit", "basic:delete",
            "schedule:view", "schedule:add", "schedule:edit", "schedule:delete",
            "reg:view", "reg:add", "reg:cancel",
            "clinic:view", "clinic:prescribe",
            "pharmacy:view", "pharmacy:dispense", "stock:view", "stock:edit",
            "charge:view", "charge:add", "charge:refund",
            "report:view", "system:view", "system:edit", "patient:self", "audit:view",
            "hospital:view", "hospital:edit");

    private static final Map<String, List<String>> ROLE_PERMISSIONS = Map.of(
            ROLE_ADMIN, ALL_PERMISSIONS,
            ROLE_DOCTOR, List.of("clinic:view", "clinic:prescribe", "reg:view", "schedule:view"),
            ROLE_PHARMACIST, List.of("pharmacy:view", "pharmacy:dispense", "stock:view", "stock:edit"),
            ROLE_CASHIER, List.of("reg:view", "reg:add", "reg:cancel", "schedule:view",
                    "charge:view", "charge:add", "charge:refund"),
            ROLE_PATIENT, List.of("patient:self")
    );

    private static final List<MenuVO> ADMIN_MENUS = List.of(
            new MenuVO("/dashboard", "工作台"),
            new MenuVO("/registration", "挂号台"),
            new MenuVO("/schedule", "排班号源"),
            new MenuVO("/clinic/queue", "医生接诊"),
            new MenuVO("/pharmacy/dispense", "药房发药"),
            new MenuVO("/pharmacy/stock", "药品库存"),
            new MenuVO("/charge", "收费结算"),
            new MenuVO("/report", "统计报表"),
            new MenuVO("/audit", "操作审计"),
            new MenuVO("/hospital", "医院信息管理"),
            new MenuVO("/basic/department", "科室管理"),
            new MenuVO("/basic/employee", "职工管理"),
            new MenuVO("/basic/medicine", "药品目录"),
            new MenuVO("/basic/patient", "患者档案"),
            new MenuVO("/system", "系统管理")
    );

    private static final List<MenuVO> DOCTOR_MENUS = List.of(
            new MenuVO("/dashboard", "工作台"),
            new MenuVO("/clinic/queue", "医生接诊")
    );

    private static final List<MenuVO> PHARMACIST_MENUS = List.of(
            new MenuVO("/dashboard", "工作台"),
            new MenuVO("/pharmacy/dispense", "药房发药"),
            new MenuVO("/pharmacy/stock", "药品库存")
    );

    private static final List<MenuVO> CASHIER_MENUS = List.of(
            new MenuVO("/dashboard", "工作台"),
            new MenuVO("/registration", "挂号台"),
            new MenuVO("/charge", "收费结算")
    );

    private static final List<MenuVO> PATIENT_MENUS = List.of(
            new MenuVO("/patient/home", "患者首页"),
            new MenuVO("/patient/booking", "在线挂号"),
            new MenuVO("/patient/appointments", "我的挂号"),
            new MenuVO("/patient/slips", "医生处方单"),
            new MenuVO("/patient/prescriptions", "缴费取药"),
            new MenuVO("/patient/hospital", "医院信息"),
            new MenuVO("/patient/profile", "个人中心")
    );

    public List<SimpleGrantedAuthority> permissionsOf(String roleCode) {
        List<String> codes = ROLE_PERMISSIONS.getOrDefault(roleCode, List.of());
        return codes.stream().map(SimpleGrantedAuthority::new).toList();
    }

    public List<String> permissionCodesOf(String roleCode) {
        return ROLE_PERMISSIONS.getOrDefault(roleCode, List.of());
    }

    public List<MenuVO> menusOf(String roleCode) {
        return switch (roleCode == null ? "" : roleCode) {
            case ROLE_ADMIN -> ADMIN_MENUS;
            case ROLE_DOCTOR -> DOCTOR_MENUS;
            case ROLE_PHARMACIST -> PHARMACIST_MENUS;
            case ROLE_CASHIER -> CASHIER_MENUS;
            case ROLE_PATIENT -> PATIENT_MENUS;
            default -> List.of(new MenuVO("/dashboard", "工作台"));
        };
    }
}
