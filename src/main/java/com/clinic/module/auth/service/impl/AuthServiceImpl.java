package com.clinic.module.auth.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.clinic.common.BizException;
import com.clinic.common.ErrorCode;
import com.clinic.module.auth.dto.LoginDTO;
import com.clinic.module.auth.dto.LoginVO;
import com.clinic.module.auth.dto.UserVO;
import com.clinic.module.auth.service.AuthService;
import com.clinic.module.system.entity.SysRole;
import com.clinic.module.system.entity.SysUser;
import com.clinic.module.system.mapper.SysRoleMapper;
import com.clinic.module.system.mapper.SysUserMapper;
import com.clinic.security.JwtUtils;
import com.clinic.security.PermissionService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class AuthServiceImpl implements AuthService {

    private final SysUserMapper userMapper;
    private final SysRoleMapper roleMapper;
    private final PasswordEncoder passwordEncoder;
    private final JwtUtils jwtUtils;
    private final PermissionService permissionService;

    public AuthServiceImpl(SysUserMapper userMapper, SysRoleMapper roleMapper,
                           PasswordEncoder passwordEncoder, JwtUtils jwtUtils,
                           PermissionService permissionService) {
        this.userMapper = userMapper;
        this.roleMapper = roleMapper;
        this.passwordEncoder = passwordEncoder;
        this.jwtUtils = jwtUtils;
        this.permissionService = permissionService;
    }

    @Override
    public LoginVO login(LoginDTO dto) {
        SysUser user = userMapper.selectOne(
                Wrappers.<SysUser>lambdaQuery().eq(SysUser::getUsername, dto.username()));
        if (user == null || !passwordEncoder.matches(dto.password(), user.getPassword())) {
            throw new BizException(ErrorCode.LOGIN_FAILED);
        }
        if (user.getStatus() == null || user.getStatus() != 1) {
            throw new BizException(ErrorCode.ACCOUNT_DISABLED);
        }
        SysRole role = roleMapper.selectById(user.getRoleId());
        String roleCode = role == null ? "" : role.getRoleCode();
        String token = jwtUtils.createToken(user.getId(), user.getUsername(), roleCode);
        return new LoginVO(token, toUserVO(user, role));
    }

    @Override
    public UserVO current(Long userId) {
        SysUser user = userMapper.selectById(userId);
        if (user == null) {
            throw new BizException(ErrorCode.UNAUTHORIZED);
        }
        SysRole role = roleMapper.selectById(user.getRoleId());
        return toUserVO(user, role);
    }

    private UserVO toUserVO(SysUser user, SysRole role) {
        String roleCode = role == null ? "" : role.getRoleCode();
        String roleName = role == null ? "" : role.getRoleName();
        return new UserVO(user.getId(), user.getUsername(), user.getRealName(),
                roleCode, roleName, permissionService.menusOf(roleCode),
                permissionService.permissionCodesOf(roleCode));
    }
}
