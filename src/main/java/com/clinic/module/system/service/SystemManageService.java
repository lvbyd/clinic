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
import com.clinic.module.system.entity.SysRole;
import com.clinic.module.system.entity.SysUser;
import com.clinic.module.system.mapper.SysRoleMapper;
import com.clinic.module.system.mapper.SysUserMapper;
import com.clinic.security.PermissionService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class SystemManageService {

    private final SysUserMapper userMapper;
    private final SysRoleMapper roleMapper;
    private final PasswordEncoder passwordEncoder;
    private final PermissionService permissionService;
    private final AuditLogService auditLogService;

    public SystemManageService(SysUserMapper userMapper, SysRoleMapper roleMapper,
                               PasswordEncoder passwordEncoder, PermissionService permissionService,
                               AuditLogService auditLogService) {
        this.userMapper = userMapper;
        this.roleMapper = roleMapper;
        this.passwordEncoder = passwordEncoder;
        this.permissionService = permissionService;
        this.auditLogService = auditLogService;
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

    @Transactional
    public void updatePassword(Long userId, UpdateUserPasswordDTO dto, Long operatorId) {
        SysUser user = userMapper.selectById(userId);
        if (user == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "用户不存在");
        }
        user.setPassword(passwordEncoder.encode(dto.newPassword()));
        userMapper.updateById(user);
        auditLogService.record(
                "SYSTEM",
                "USER_PASSWORD_UPDATE",
                "SYS_USER",
                user.getId(),
                user.getUsername(),
                operatorId,
                "管理员修改账号密码：" + user.getUsername() + "（" + safeName(user) + "）",
                "密码已设置",
                "密码已更新"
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
