package com.clinic.module.system.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.clinic.common.BizException;
import com.clinic.common.ErrorCode;
import com.clinic.module.audit.service.AuditLogService;
import com.clinic.module.system.dto.SystemRoleVO;
import com.clinic.module.system.dto.SystemUserVO;
import com.clinic.module.system.dto.UpdateUserPasswordDTO;
import com.clinic.module.system.dto.UpdateUserStatusDTO;
import com.clinic.module.system.dto.SystemPermissionVO;
import com.clinic.module.system.dto.SaveRolePermissionsDTO;
import com.clinic.module.system.dto.UpdateUserRoleDTO;
import com.clinic.module.system.entity.SysPermission;
import com.clinic.module.system.entity.SysRole;
import com.clinic.module.system.entity.SysRolePermission;
import com.clinic.module.system.entity.SysUser;
import com.clinic.module.system.mapper.SysPermissionMapper;
import com.clinic.module.system.mapper.SysRoleMapper;
import com.clinic.module.system.mapper.SysRolePermissionMapper;
import com.clinic.module.system.mapper.SysUserMapper;
import com.clinic.security.PermissionService;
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
    /**
     * 这些角色具备临床、收费或药品发放能力，不能通过通用“用户角色”入口授予。
     * 新员工岗位应由受控初始化流程配置，避免管理员把自己或普通账号提权成经办角色。
     */
    private static final Set<String> PROTECTED_ASSIGNABLE_ROLES =
            Set.of(PermissionService.ROLE_DOCTOR, PermissionService.ROLE_CASHIER,
                    PermissionService.ROLE_PHARMACIST, PermissionService.ROLE_EXAMINER);

    private final SysUserMapper userMapper;
    private final SysRoleMapper roleMapper;
    private final PasswordEncoder passwordEncoder;
    private final PermissionService permissionService;
    private final AuditLogService auditLogService;
    private final SysPermissionMapper permissionMapper;
    private final SysRolePermissionMapper rolePermissionMapper;

    public SystemManageService(SysUserMapper userMapper, SysRoleMapper roleMapper,
                               PasswordEncoder passwordEncoder, PermissionService permissionService,
                               AuditLogService auditLogService, SysPermissionMapper permissionMapper,
                               SysRolePermissionMapper rolePermissionMapper) {
        this.userMapper = userMapper;
        this.roleMapper = roleMapper;
        this.passwordEncoder = passwordEncoder;
        this.permissionService = permissionService;
        this.auditLogService = auditLogService;
        this.permissionMapper = permissionMapper;
        this.rolePermissionMapper = rolePermissionMapper;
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

        return userPage.convert(u -> {
            SysRole role = roleMap.get(u.getRoleId());
            return new SystemUserVO(
                    u.getId(),
                    u.getUsername(),
                    u.getRealName(),
                    u.getPhone(),
                    u.getRoleId(),
                    role == null ? "" : role.getRoleCode(),
                    role == null ? "-" : role.getRoleName(),
                    u.getStatus(),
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
        rolePermissionMapper.deleteByRoleId(roleId);
        for (Long permissionId : ids) {
            SysRolePermission relation = new SysRolePermission();
            relation.setRoleId(roleId);
            relation.setPermissionId(permissionId);
            relation.setCreateBy("system:" + operatorId);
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

    @Transactional
    public void updatePassword(Long userId, UpdateUserPasswordDTO dto, Long operatorId) {
        SysUser user = userMapper.selectById(userId);
        if (user == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "用户不存在");
        }
        user.setPassword(passwordEncoder.encode(dto.newPassword()));
        userMapper.updateById(user);
        boolean resettingAnotherAccount = !Objects.equals(user.getId(), operatorId);
        auditLogService.record(
                "SYSTEM",
                resettingAnotherAccount ? "USER_PASSWORD_RESET" : "USER_PASSWORD_UPDATE",
                "SYS_USER",
                user.getId(),
                user.getUsername(),
                operatorId,
                resettingAnotherAccount
                        ? "【高风险】管理员重置他人密码：" + user.getUsername() + "（" + safeName(user) + "）"
                        : "用户修改当前账号密码：" + user.getUsername(),
                "密码哈希已设置",
                resettingAnotherAccount ? "密码哈希已由管理员重置" : "密码哈希已更新"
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

    private String safeName(SysUser user) {
        return StringUtils.hasText(user.getRealName()) ? user.getRealName() : user.getUsername();
    }
}
