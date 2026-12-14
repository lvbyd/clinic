package com.clinic.module.auth.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.clinic.common.BizException;
import com.clinic.common.ErrorCode;
import com.clinic.module.auth.dto.LoginDTO;
import com.clinic.module.auth.dto.LoginVO;
import com.clinic.module.auth.dto.RegisterDTO;
import com.clinic.module.auth.dto.UserVO;
import com.clinic.module.auth.service.AuthService;
import com.clinic.module.basic.entity.Patient;
import com.clinic.module.basic.mapper.PatientMapper;
import com.clinic.module.system.entity.SysRole;
import com.clinic.module.system.entity.SysUser;
import com.clinic.module.system.mapper.SysRoleMapper;
import com.clinic.module.system.mapper.SysUserMapper;
import com.clinic.security.JwtUtils;
import com.clinic.security.PermissionService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
public class AuthServiceImpl implements AuthService {

    private final SysUserMapper userMapper;
    private final SysRoleMapper roleMapper;
    private final PatientMapper patientMapper;
    private final PasswordEncoder passwordEncoder;
    private final JwtUtils jwtUtils;
    private final PermissionService permissionService;

    public AuthServiceImpl(SysUserMapper userMapper, SysRoleMapper roleMapper,
                           PatientMapper patientMapper, PasswordEncoder passwordEncoder,
                           JwtUtils jwtUtils, PermissionService permissionService) {
        this.userMapper = userMapper;
        this.roleMapper = roleMapper;
        this.patientMapper = patientMapper;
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
    @Transactional
    public LoginVO register(RegisterDTO dto) {
        if (userMapper.selectCount(Wrappers.<SysUser>lambdaQuery()
                .eq(SysUser::getUsername, dto.phone())) > 0) {
            throw new BizException(ErrorCode.BIZ_ERROR, "该手机号已注册，请直接登录");
        }
        if (StringUtils.hasText(dto.idCard()) && patientMapper.selectCount(
                Wrappers.<Patient>lambdaQuery().eq(Patient::getIdCard, dto.idCard())) > 0) {
            throw new BizException(ErrorCode.BIZ_ERROR, "该身份证已建档，请用原手机号登录或到前台处理");
        }
        SysRole role = roleMapper.selectOne(Wrappers.<SysRole>lambdaQuery()
                .eq(SysRole::getRoleCode, "patient").last("LIMIT 1"));
        if (role == null) {
            throw new BizException(ErrorCode.BIZ_ERROR, "患者角色未初始化，请联系管理员");
        }

        Patient patient = new Patient();
        patient.setName(dto.realName());
        patient.setGender(dto.gender() == null ? 1 : dto.gender());
        patient.setPhone(dto.phone());
        patient.setIdCard(StringUtils.hasText(dto.idCard()) ? dto.idCard() : null);
        patientMapper.insert(patient);

        SysUser user = new SysUser();
        user.setUsername(dto.phone());
        user.setPassword(passwordEncoder.encode(dto.password()));
        user.setRealName(dto.realName());
        user.setPhone(dto.phone());
        user.setRoleId(role.getId());
        user.setStatus(1);
        user.setCreateBy("register");
        user.setDeleted(0);
        userMapper.insert(user);

        patient.setUserId(user.getId());
        patientMapper.updateById(patient);

        String token = jwtUtils.createToken(user.getId(), user.getUsername(), role.getRoleCode());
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
