package com.clinic.module.system.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.clinic.common.BizException;
import com.clinic.common.ErrorCode;
import com.clinic.module.audit.service.AuditLogService;
import com.clinic.module.basic.entity.Department;
import com.clinic.module.basic.entity.Employee;
import com.clinic.module.basic.entity.Patient;
import com.clinic.module.basic.mapper.DepartmentMapper;
import com.clinic.module.basic.mapper.EmployeeMapper;
import com.clinic.module.basic.mapper.PatientMapper;
import com.clinic.module.clinic.support.VisitStatuses;
import com.clinic.module.registration.entity.Registration;
import com.clinic.module.registration.mapper.RegistrationMapper;
import com.clinic.module.system.dto.CreateUserDTO;
import com.clinic.module.system.dto.CreateUserVO;
import com.clinic.module.system.dto.EmployeeOptionVO;
import com.clinic.module.system.dto.SaveRolePermissionsDTO;
import com.clinic.module.system.dto.SystemPermissionVO;
import com.clinic.module.system.dto.SystemRoleVO;
import com.clinic.module.system.dto.SystemUserVO;
import com.clinic.module.system.dto.UpdateUserPasswordDTO;
import com.clinic.module.system.dto.UpdateUserRoleDTO;
import com.clinic.module.system.dto.UpdateUserStatusDTO;
import com.clinic.module.system.dto.UserDisableCheckVO;
import com.clinic.module.system.dto.UsernameSuggestionVO;
import com.clinic.module.system.entity.SysPermission;
import com.clinic.module.system.entity.SysRole;
import com.clinic.module.system.entity.SysRolePermission;
import com.clinic.module.system.entity.SysUser;
import com.clinic.module.system.mapper.SysPermissionMapper;
import com.clinic.module.system.mapper.SysRoleMapper;
import com.clinic.module.system.mapper.SysRolePermissionMapper;
import com.clinic.module.system.mapper.SysUserMapper;
import com.clinic.security.PermissionService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class SystemManageService {

    private static final Set<String> PROTECTED_ASSIGNABLE_ROLES =
            Set.of(PermissionService.ROLE_DOCTOR, PermissionService.ROLE_CASHIER,
                    PermissionService.ROLE_PHARMACIST, PermissionService.ROLE_EXAMINER);

    private static final Map<String, Integer> ROLE_EMPLOYEE_TYPE = Map.of(
            PermissionService.ROLE_DOCTOR, 1,
            PermissionService.ROLE_PHARMACIST, 2,
            PermissionService.ROLE_CASHIER, 3,
            PermissionService.ROLE_EXAMINER, 4);

    private static final Map<Integer, String> EMPLOYEE_TYPE_LABEL = Map.of(
            1, "医生", 2, "药师", 3, "挂号收费员", 4, "检验检查医生");

    private static final Set<String> CREATABLE_ROLES = Set.of(
            PermissionService.ROLE_ADMIN, PermissionService.ROLE_DOCTOR, PermissionService.ROLE_PHARMACIST,
            PermissionService.ROLE_CASHIER, PermissionService.ROLE_EXAMINER);

    private static final String DEFAULT_INITIAL_PASSWORD = "123456";

    private final SysUserMapper userMapper;
    private final SysRoleMapper roleMapper;
    private final PasswordEncoder passwordEncoder;
    private final PermissionService permissionService;
    private final AuditLogService auditLogService;
    private final SysPermissionMapper permissionMapper;
    private final SysRolePermissionMapper rolePermissionMapper;
    private final EmployeeMapper employeeMapper;
    private final DepartmentMapper departmentMapper;
    private final RegistrationMapper registrationMapper;
    private final PatientMapper patientMapper;

    @Value("${clinic.security.force-password-change:true}")
    private boolean forcePasswordChange;

    public SystemManageService(SysUserMapper userMapper, SysRoleMapper roleMapper,
                               PasswordEncoder passwordEncoder, PermissionService permissionService,
                               AuditLogService auditLogService, SysPermissionMapper permissionMapper,
                               SysRolePermissionMapper rolePermissionMapper, EmployeeMapper employeeMapper,
                               DepartmentMapper departmentMapper, RegistrationMapper registrationMapper,
                               PatientMapper patientMapper) {
        this.userMapper = userMapper;
        this.roleMapper = roleMapper;
        this.passwordEncoder = passwordEncoder;
        this.permissionService = permissionService;
        this.auditLogService = auditLogService;
        this.permissionMapper = permissionMapper;
        this.rolePermissionMapper = rolePermissionMapper;
        this.employeeMapper = employeeMapper;
        this.departmentMapper = departmentMapper;
        this.registrationMapper = registrationMapper;
        this.patientMapper = patientMapper;
    }

    public IPage<SystemUserVO> userPage(long page, long size, String keyword, Long roleId, Integer status) {
        var wrapper = Wrappers.<SysUser>lambdaQuery();
        if (StringUtils.hasText(keyword)) {
            String kw = keyword.trim();
            wrapper.and(q -> q.like(SysUser::getUsername, kw)
                    .or().like(SysUser::getRealName, kw)
                    .or().like(SysUser::getPhone, kw));
        }
        if (roleId != null) {
            wrapper.eq(SysUser::getRoleId, roleId);
        }
        if (status != null) {
            wrapper.eq(SysUser::getStatus, status);
        }
        wrapper.orderByAsc(SysUser::getId);

        IPage<SysUser> userPage = userMapper.selectPage(new Page<>(page, size), wrapper);
        Map<Long, SysRole> roleMap = roleMapper.selectList(Wrappers.emptyWrapper()).stream()
                .collect(Collectors.toMap(SysRole::getId, Function.identity()));
        Map<Long, Employee> employeeMap = employeesByUserId(userPage.getRecords().stream()
                .map(SysUser::getId).filter(Objects::nonNull).toList());
        Map<Long, String> deptNameMap = departmentNames(employeeMap.values().stream()
                .map(Employee::getDeptId).filter(Objects::nonNull).distinct().toList());

        return userPage.convert(u -> {
            SysRole role = roleMap.get(u.getRoleId());
            Employee employee = employeeMap.get(u.getId());
            return new SystemUserVO(
                    u.getId(),
                    u.getUsername(),
                    u.getRealName(),
                    u.getPhone(),
                    u.getRoleId(),
                    role == null ? "" : role.getRoleCode(),
                    role == null ? "-" : role.getRoleName(),
                    u.getStatus(),
                    u.getMustChangePassword(),
                    employee == null ? null : employee.getId(),
                    employee == null ? null : employee.getName(),
                    employee == null ? null : deptNameMap.get(employee.getDeptId()),
                    employee == null ? null : employee.getTitle(),
                    u.getCreateTime(),
                    u.getUpdateTime()
            );
        });
    }

    public List<SystemRoleVO> roles() {
        List<SysRole> roles = roleMapper.selectList(
                Wrappers.<SysRole>lambdaQuery().orderByAsc(SysRole::getId));
        Map<Long, Long> countMap = userMapper.selectList(
                        Wrappers.<SysUser>lambdaQuery().select(SysUser::getRoleId))
                .stream()
                .filter(u -> u.getRoleId() != null)
                .collect(Collectors.groupingBy(SysUser::getRoleId, Collectors.counting()));

        return roles.stream()
                .map(r -> new SystemRoleVO(
                        r.getId(),
                        r.getRoleCode(),
                        r.getRoleName(),
                        r.getRemark(),
                        countMap.getOrDefault(r.getId(), 0L),
                        permissionService.permissionCodesOf(r.getRoleCode())
                ))
                .toList();
    }

    public List<SystemPermissionVO> permissions() {
        return permissionMapper.selectList(Wrappers.<SysPermission>lambdaQuery()
                        .eq(SysPermission::getStatus, 1)
                        .orderByAsc(SysPermission::getSortNo)
                        .orderByAsc(SysPermission::getId))
                .stream().map(p -> new SystemPermissionVO(p.getId(), p.getPermCode(), p.getPermName(),
                        p.getPermType(), p.getParentId(), p.getPath(), p.getIcon(), p.getSortNo())).toList();
    }

    public List<Long> rolePermissionIds(Long roleId) {
        return rolePermissionMapper.selectList(Wrappers.<SysRolePermission>lambdaQuery()
                        .eq(SysRolePermission::getRoleId, roleId))
                .stream().map(SysRolePermission::getPermissionId).toList();
    }

    @Transactional(noRollbackFor = BizException.class)
    public void saveRolePermissions(Long roleId, SaveRolePermissionsDTO dto, Long operatorId) {
        SysRole role = roleMapper.selectById(roleId);
        if (role == null) throw new BizException(ErrorCode.NOT_FOUND, "角色不存在");
        List<Long> ids = dto.permissionIds().stream().distinct().toList();
        if (PermissionService.ROLE_ADMIN.equals(role.getRoleCode())) {
            List<String> required = List.of("menu:system", "system:view", "system:edit");
            List<String> codes = permissionMapper.selectList(Wrappers.<SysPermission>lambdaQuery()
                            .in(SysPermission::getId, ids))
                    .stream().map(SysPermission::getPermCode).toList();
            if (!codes.containsAll(required)) {
                throw new BizException(ErrorCode.BIZ_ERROR,
                        "管理员角色至少必须保留系统管理菜单、查看和编辑权限");
            }
            List<String> forbidden = codes.stream()
                    .filter(PermissionService.ADMIN_FORBIDDEN_PERMISSIONS::contains).toList();
            if (!forbidden.isEmpty()) {
                auditLogService.record("SYSTEM", "ROLE_PERMISSION_BLOCKED", "SYS_ROLE", roleId,
                        role.getRoleCode(), operatorId,
                        "【权限拦截】禁止管理员重新授予临床、检查、药房、收费或患者写权限",
                        "当前权限：" + String.join(",", permissionService.permissionCodesOf(role.getRoleCode())),
                        "被拒绝权限：" + String.join(",", forbidden));
                throw new BizException(ErrorCode.BIZ_ERROR,
                        "管理员角色不能授予临床、检查、药房、收费或患者写权限：" + String.join("、", forbidden));
            }
        }
        List<String> before = permissionService.permissionCodesOf(role.getRoleCode());
        role.setCustomized(1);
        roleMapper.updateById(role);
        rolePermissionMapper.deleteByRoleId(roleId);
        for (Long permissionId : ids) {
            SysRolePermission relation = new SysRolePermission();
            relation.setRoleId(roleId);
            relation.setPermissionId(permissionId);
            relation.setCreateBy("system:" + operatorId);
            relation.setCustomized(1);
            relation.setDeleted(0);
            rolePermissionMapper.insert(relation);
        }
        permissionService.invalidateCache();
        List<String> after = permissionService.permissionCodesOf(role.getRoleCode());
        auditLogService.record("SYSTEM", "ROLE_PERMISSION_UPDATE", "SYS_ROLE", roleId,
                role.getRoleCode(), operatorId, "管理员调整角色权限：" + role.getRoleName(),
                "权限：" + String.join(",", before), "权限：" + String.join(",", after));
    }

    @Transactional(noRollbackFor = BizException.class)
    public void updateUserRole(Long userId, UpdateUserRoleDTO dto, Long operatorId) {
        SysUser user = userMapper.selectById(userId);
        SysRole target = roleMapper.selectById(dto.roleId());
        if (user == null || target == null) throw new BizException(ErrorCode.NOT_FOUND, "用户或角色不存在");
        SysRole before = roleMapper.selectById(user.getRoleId());
        if (Objects.equals(user.getRoleId(), target.getId())) {
            return;
        }
        if (PROTECTED_ASSIGNABLE_ROLES.contains(target.getRoleCode())) {
            auditLogService.record("SYSTEM", "ROLE_ASSIGNMENT_BLOCKED", "SYS_USER", userId,
                    user.getUsername(), operatorId,
                    "【高风险拦截】禁止通过用户管理授予医生、检查、药房或收费角色",
                    "当前角色：" + (before == null ? "-" : before.getRoleName()),
                    "被拒绝的目标角色：" + target.getRoleName() + "（" + target.getRoleCode() + "）");
            throw new BizException(ErrorCode.FORBIDDEN,
                    "不能在用户管理中授予医生、检查、药房或收费角色；管理员也不能自行转为经办岗位");
        }
        if (before != null && PermissionService.ROLE_ADMIN.equals(before.getRoleCode())
                && !PermissionService.ROLE_ADMIN.equals(target.getRoleCode())) {
            long activeAdmins = userMapper.selectCount(Wrappers.<SysUser>lambdaQuery()
                    .eq(SysUser::getRoleId, before.getId()).eq(SysUser::getStatus, 1));
            if (activeAdmins <= 1) throw new BizException(ErrorCode.BIZ_ERROR, "系统至少需保留一位管理员");
        }
        user.setRoleId(target.getId());
        userMapper.updateById(user);
        auditLogService.record("SYSTEM", "USER_ROLE_UPDATE", "SYS_USER", userId,
                user.getUsername(), operatorId, "管理员调整用户角色",
                "角色：" + (before == null ? "-" : before.getRoleName()),
                "角色：" + target.getRoleName());
    }

    @Transactional(noRollbackFor = BizException.class)
    public CreateUserVO createUser(CreateUserDTO dto, Long operatorId) {
        SysRole role = roleMapper.selectById(dto.roleId());
        if (role == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "角色不存在");
        }
        String roleCode = role.getRoleCode();
        if (PermissionService.ROLE_PATIENT.equals(roleCode)) {
            throw reject("USER_CREATE_BLOCKED", null, dto.username(), operatorId,
                    "【建号拦截】患者账号不走系统管理入口",
                    "患者账号请通过自助注册或窗口建档创建");
        }
        if (!CREATABLE_ROLES.contains(roleCode)) {
            throw reject("USER_CREATE_BLOCKED", null, dto.username(), operatorId,
                    "【建号拦截】角色不支持在此创建账号：" + role.getRoleName(),
                    "该角色不支持在系统管理中创建账号");
        }

        String username = dto.username().trim();
        if (userMapper.countByUsernameIncludingDeleted(username) > 0) {
            throw reject("USER_CREATE_BLOCKED", null, username, operatorId,
                    "【建号拦截】登录账号已被占用：" + username,
                    "登录账号 " + username + " 已被占用（含已删除账号），请更换");
        }

        String phone = dto.phone().trim();
        if (userMapper.countByPhoneIncludingDeleted(phone) > 0) {
            throw reject("USER_CREATE_BLOCKED", null, username, operatorId,
                    "【建号拦截】手机号已被占用：" + phone,
                    "手机号 " + phone + " 已被其他账号使用，请更换");
        }

        String rawPassword = StringUtils.hasText(dto.password()) ? dto.password() : DEFAULT_INITIAL_PASSWORD;
        if (rawPassword.length() < 6 || rawPassword.length() > 20) {
            throw new BizException(ErrorCode.PARAM_ERROR, "初始密码长度需为 6~20 位");
        }
        if (!isStrongPassword(rawPassword) && !forcePasswordChange) {
            throw new BizException(ErrorCode.BIZ_ERROR,
                    "初始密码需至少 8 位且同时包含字母和数字；演示豁免关闭时不允许弱口令");
        }

        Integer requiredEmpType = ROLE_EMPLOYEE_TYPE.get(roleCode);
        Employee employee = null;
        if (requiredEmpType != null) {
            if (dto.employeeId() == null) {
                throw new BizException(ErrorCode.PARAM_ERROR,
                        role.getRoleName() + "账号必须绑定职工档案");
            }
            employee = employeeMapper.selectById(dto.employeeId());
            if (employee == null) {
                throw new BizException(ErrorCode.NOT_FOUND, "职工不存在");
            }
            if (employee.getUserId() != null) {
                throw reject("USER_CREATE_BLOCKED", null, username, operatorId,
                        "【建号拦截】职工已绑定其他账号：" + employee.getName(),
                        "职工 " + employee.getName() + " 已绑定其他账号，不能重复绑定");
            }
            if (employee.getStatus() == null || employee.getStatus() != 1) {
                throw new BizException(ErrorCode.BIZ_ERROR, "只能绑定在职职工：" + employee.getName());
            }
            if (!Objects.equals(employee.getEmpType(), requiredEmpType)) {
                String expected = EMPLOYEE_TYPE_LABEL.getOrDefault(requiredEmpType, "对应岗位");
                String actual = EMPLOYEE_TYPE_LABEL.getOrDefault(employee.getEmpType(), "其他岗位");
                throw reject("USER_CREATE_BLOCKED", null, username, operatorId,
                        "【建号拦截】角色与职工类型不匹配：" + role.getRoleName() + " / " + actual,
                        role.getRoleName() + "角色只能绑定" + expected + "职工，当前职工为" + actual);
            }
            if (StringUtils.hasText(dto.realName()) && !employee.getName().equals(dto.realName().trim())) {
                throw new BizException(ErrorCode.BIZ_ERROR,
                        "姓名需与职工档案一致，应为：" + employee.getName());
            }
        } else if (dto.employeeId() != null) {
            throw new BizException(ErrorCode.BIZ_ERROR, "管理员账号不能绑定职工档案");
        }

        String realName = employee != null ? employee.getName() : trimToNull(dto.realName());
        if (!StringUtils.hasText(realName)) {
            throw new BizException(ErrorCode.PARAM_ERROR, "请输入姓名");
        }

        boolean mustChange = forcePasswordChange;
        SysUser user = new SysUser();
        user.setUsername(username);
        user.setPassword(passwordEncoder.encode(rawPassword));
        user.setRealName(realName);
        user.setPhone(phone);
        user.setRoleId(role.getId());
        user.setStatus(1);
        user.setMustChangePassword(mustChange ? 1 : 0);
        user.setCreateBy("system:" + operatorId);
        user.setDeleted(0);
        try {
            userMapper.insert(user);
        } catch (DuplicateKeyException exception) {
            String key = duplicateKeyOf(exception);
            if (key.contains("phone")) {
                throw reject("USER_CREATE_BLOCKED", null, username, operatorId,
                        "【建号拦截】手机号已被占用：" + phone,
                        "手机号 " + phone + " 已被其他账号使用，请更换");
            }
            if (key.contains("username")) {
                throw reject("USER_CREATE_BLOCKED", null, username, operatorId,
                        "【建号拦截】登录账号已被占用：" + username,
                        "登录账号 " + username + " 已被占用（含已删除账号），请更换");
            }
            throw reject("USER_CREATE_BLOCKED", null, username, operatorId,
                    "【建号拦截】账号信息并发冲突：" + username,
                    "账号信息已被占用，请刷新后重试");
        }

        if (employee != null) {
            int bound;
            try {
                bound = employeeMapper.bindUserIfUnbound(employee.getId(), user.getId());
            } catch (DuplicateKeyException exception) {
                userMapper.physicalDeleteById(user.getId());
                throw reject("USER_CREATE_BLOCKED", null, username, operatorId,
                        "【建号拦截】职工已绑定其他账号：" + employee.getName(),
                        "职工 " + employee.getName() + " 已被其他账号绑定，请刷新后重试");
            }
            if (bound == 0) {
                userMapper.physicalDeleteById(user.getId());
                throw reject("USER_CREATE_BLOCKED", null, username, operatorId,
                        "【建号拦截】职工已绑定其他账号：" + employee.getName(),
                        "职工 " + employee.getName() + " 已被其他账号绑定，请刷新后重试");
            }
            employee.setUserId(user.getId());
            auditLogService.record("SYSTEM", "USER_EMPLOYEE_BIND", "EMPLOYEE", employee.getId(),
                    employee.getEmpNo(), operatorId,
                    "账号 " + username + " 绑定职工 " + employee.getName() + "（" + employee.getEmpNo() + "）",
                    "user_id=空", "user_id=" + user.getId() + "；角色=" + role.getRoleName());
        }

        auditLogService.record("SYSTEM", "USER_CREATE", "SYS_USER", user.getId(), username, operatorId,
                "管理员创建账号：" + username + "（" + realName + "），角色：" + role.getRoleName(),
                "无",
                "角色=" + role.getRoleName() + "；手机号=" + phone
                        + "；绑定职工=" + (employee == null ? "无" : employee.getName())
                        + "；首次登录强制改密=" + (mustChange ? "是" : "否"));

        String loginHint = PermissionService.ROLE_DOCTOR.equals(roleCode)
                ? "可使用编号账号 " + username + " 或姓名「" + realName + "」登录"
                : "可使用账号 " + username + " 登录";
        return new CreateUserVO(user.getId(), username, realName, phone, role.getId(), roleCode,
                role.getRoleName(), employee == null ? null : employee.getId(),
                employee == null ? null : employee.getName(),
                employee == null ? null : departmentName(employee.getDeptId()),
                mustChange, loginHint);
    }

    public List<EmployeeOptionVO> employeeOptions(String roleCode) {
        Integer empType = ROLE_EMPLOYEE_TYPE.get(roleCode);
        if (empType == null) {
            return List.of();
        }
        List<Employee> employees = employeeMapper.selectList(Wrappers.<Employee>lambdaQuery()
                .eq(Employee::getEmpType, empType)
                .eq(Employee::getStatus, 1)
                .isNull(Employee::getUserId)
                .orderByAsc(Employee::getEmpNo));
        Map<Long, String> deptNameMap = departmentNames(employees.stream()
                .map(Employee::getDeptId).filter(Objects::nonNull).distinct().toList());
        return employees.stream()
                .map(e -> new EmployeeOptionVO(e.getId(), e.getEmpNo(), e.getName(),
                        deptNameMap.get(e.getDeptId()), e.getTitle(), e.getEmpType(), e.getPhone()))
                .toList();
    }

    public UsernameSuggestionVO suggestUsername(String roleCode) {
        if (!CREATABLE_ROLES.contains(roleCode)) {
            throw new BizException(ErrorCode.BIZ_ERROR, "该角色不支持在系统管理中创建账号");
        }
        int max = 0;
        for (String username : userMapper.selectUsernamesByPrefixIncludingDeleted(roleCode)) {
            String suffix = username.substring(roleCode.length());
            if (suffix.isEmpty()) {
                max = Math.max(max, 1);
            } else if (suffix.chars().allMatch(Character::isDigit)) {
                max = Math.max(max, Integer.parseInt(suffix));
            }
        }
        return new UsernameSuggestionVO(roleCode + (max + 1));
    }

    public UserDisableCheckVO disableCheck(Long userId) {
        SysUser user = userMapper.selectById(userId);
        if (user == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "用户不存在");
        }
        SysRole role = roleMapper.selectById(user.getRoleId());
        boolean doctor = role != null && PermissionService.ROLE_DOCTOR.equals(role.getRoleCode());
        if (!doctor) {
            return new UserDisableCheckVO(false, 0, List.of());
        }
        Employee employee = employeeMapper.selectOne(Wrappers.<Employee>lambdaQuery()
                .eq(Employee::getUserId, userId).last("LIMIT 1"));
        if (employee == null) {
            return new UserDisableCheckVO(true, 0, List.of());
        }
        var wrapper = Wrappers.<Registration>lambdaQuery()
                .eq(Registration::getDoctorId, employee.getId())
                .eq(Registration::getVisitStatus, VisitStatuses.WAITING);
        long count = registrationMapper.selectCount(wrapper);
        List<Registration> registrations = registrationMapper.selectList(Wrappers.<Registration>lambdaQuery()
                .eq(Registration::getDoctorId, employee.getId())
                .eq(Registration::getVisitStatus, VisitStatuses.WAITING)
                .orderByAsc(Registration::getRegTime)
                .last("LIMIT 10"));
        Map<Long, String> patientNames = patientNames(registrations.stream()
                .map(Registration::getPatientId).filter(Objects::nonNull).distinct().toList());
        List<UserDisableCheckVO.PendingRegistrationVO> items = registrations.stream()
                .map(r -> new UserDisableCheckVO.PendingRegistrationVO(r.getId(), r.getRegNo(),
                        patientNames.get(r.getPatientId()), r.getRegTime()))
                .toList();
        return new UserDisableCheckVO(true, count, items);
    }

    @Transactional
    public void updatePassword(Long userId, UpdateUserPasswordDTO dto, Long operatorId) {
        SysUser user = userMapper.selectById(userId);
        if (user == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "用户不存在");
        }
        SysRole role = roleMapper.selectById(user.getRoleId());
        String roleName = role == null ? "-" : role.getRoleName();
        boolean resettingAnotherAccount = !Objects.equals(user.getId(), operatorId);
        user.setPassword(passwordEncoder.encode(dto.newPassword()));
        user.setMustChangePassword(resettingAnotherAccount && forcePasswordChange ? 1 : 0);
        userMapper.updateById(user);
        auditLogService.record(
                "SYSTEM",
                resettingAnotherAccount ? "USER_PASSWORD_RESET" : "USER_PASSWORD_UPDATE",
                "SYS_USER",
                user.getId(),
                user.getUsername(),
                operatorId,
                resettingAnotherAccount
                        ? "【高风险】管理员重置他人密码：" + user.getUsername() + "（" + safeName(user) + "），角色：" + roleName
                        : "用户修改当前账号密码：" + user.getUsername() + "，角色：" + roleName,
                "密码哈希已设置",
                resettingAnotherAccount ? "密码哈希已由管理员重置；下次登录需修改密码" : "密码哈希已更新"
        );
    }

    @Transactional
    public void updateStatus(Long userId, UpdateUserStatusDTO dto, Long operatorId) {
        Integer targetStatus = dto.status();
        if (targetStatus == null || (targetStatus != 0 && targetStatus != 1)) {
            throw new BizException(ErrorCode.PARAM_ERROR, "账号状态只能为 0（停用）或 1（启用）");
        }
        SysUser user = userMapper.selectById(userId);
        if (user == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "用户不存在");
        }
        if (Objects.equals(user.getStatus(), targetStatus)) {
            return;
        }
        if (targetStatus == 0) {
            if (Objects.equals(userId, operatorId)) {
                throw new BizException(ErrorCode.BIZ_ERROR, "不能禁用当前登录账号");
            }
            SysRole role = roleMapper.selectById(user.getRoleId());
            if (role != null && PermissionService.ROLE_ADMIN.equals(role.getRoleCode())) {
                long activeAdmins = userMapper.selectCount(Wrappers.<SysUser>lambdaQuery()
                        .eq(SysUser::getRoleId, role.getId())
                        .eq(SysUser::getStatus, 1));
                if (activeAdmins <= 1) {
                    throw new BizException(ErrorCode.BIZ_ERROR, "系统至少需保留一个启用状态的管理员账号");
                }
            }
        }

        String beforeLabel = Objects.equals(user.getStatus(), 1) ? "启用" : "停用";
        String afterLabel = targetStatus == 1 ? "启用" : "停用";
        user.setStatus(targetStatus);
        userMapper.updateById(user);

        auditLogService.record(
                "SYSTEM",
                "USER_STATUS_UPDATE",
                "SYS_USER",
                user.getId(),
                user.getUsername(),
                operatorId,
                "管理员将账号 " + user.getUsername() + "（" + safeName(user) + "）状态变更为" + afterLabel,
                "状态=" + beforeLabel,
                "状态=" + afterLabel
        );
    }

    private Map<Long, Employee> employeesByUserId(List<Long> userIds) {
        if (userIds.isEmpty()) {
            return Map.of();
        }
        return employeeMapper.selectList(Wrappers.<Employee>lambdaQuery()
                        .in(Employee::getUserId, userIds))
                .stream()
                .filter(e -> e.getUserId() != null)
                .collect(Collectors.toMap(Employee::getUserId, Function.identity(), (a, b) -> a));
    }

    private Map<Long, String> departmentNames(List<Long> deptIds) {
        if (deptIds.isEmpty()) {
            return Map.of();
        }
        return departmentMapper.selectBatchIds(deptIds).stream()
                .collect(Collectors.toMap(Department::getId, Department::getDeptName, (a, b) -> a));
    }

    private Map<Long, String> patientNames(List<Long> patientIds) {
        if (patientIds.isEmpty()) {
            return Map.of();
        }
        return patientMapper.selectBatchIds(patientIds).stream()
                .collect(Collectors.toMap(Patient::getId, Patient::getName, (a, b) -> a));
    }

    private String departmentName(Long deptId) {
        if (deptId == null) {
            return null;
        }
        Department department = departmentMapper.selectById(deptId);
        return department == null ? null : department.getDeptName();
    }

    private String duplicateKeyOf(DuplicateKeyException exception) {
        Throwable cause = exception.getMostSpecificCause();
        String message = cause == null ? exception.getMessage() : cause.getMessage();
        return message == null ? "" : message.toLowerCase();
    }

    private BizException reject(String actionCode, Long bizId, String bizNo, Long operatorId,
                                String summary, String message) {
        auditLogService.record("SYSTEM", actionCode, "SYS_USER", bizId, bizNo, operatorId,
                summary, "-", message);
        return new BizException(ErrorCode.BIZ_ERROR, message);
    }

    private boolean isStrongPassword(String password) {
        boolean hasLetter = password.chars().anyMatch(Character::isLetter);
        boolean hasDigit = password.chars().anyMatch(Character::isDigit);
        return password.length() >= 8 && hasLetter && hasDigit;
    }

    private String trimToNull(String value) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        return value.trim();
    }

    private String safeName(SysUser user) {
        return StringUtils.hasText(user.getRealName()) ? user.getRealName() : user.getUsername();
    }
}
