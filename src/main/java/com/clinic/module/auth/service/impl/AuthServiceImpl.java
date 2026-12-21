package com.clinic.module.auth.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.clinic.common.BizException;
import com.clinic.common.ErrorCode;
import com.clinic.module.auth.dto.ChangePasswordDTO;
import com.clinic.module.auth.dto.LoginDTO;
import com.clinic.module.auth.dto.LoginVO;
import com.clinic.module.auth.dto.RegisterDTO;
import com.clinic.module.auth.dto.ResetPasswordDTO;
import com.clinic.module.auth.dto.UserVO;
import com.clinic.module.auth.service.AuthService;
import com.clinic.module.basic.entity.Patient;
import com.clinic.module.basic.mapper.PatientMapper;
import com.clinic.module.audit.service.AuditLogService;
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

import java.util.List;

@Service
public class AuthServiceImpl implements AuthService {

    private final SysUserMapper userMapper;
    private final SysRoleMapper roleMapper;
    private final PatientMapper patientMapper;
    private final PasswordEncoder passwordEncoder;
    private final JwtUtils jwtUtils;
    private final PermissionService permissionService;
    private final AuditLogService auditLogService;

    public AuthServiceImpl(SysUserMapper userMapper, SysRoleMapper roleMapper,
                           PatientMapper patientMapper, PasswordEncoder passwordEncoder,
                           JwtUtils jwtUtils, PermissionService permissionService,
                           AuditLogService auditLogService) {
        this.userMapper = userMapper;
        this.roleMapper = roleMapper;
        this.patientMapper = patientMapper;
        this.passwordEncoder = passwordEncoder;
        this.jwtUtils = jwtUtils;
        this.permissionService = permissionService;
        this.auditLogService = auditLogService;
    }

    @Override
    public LoginVO login(LoginDTO dto) {
        String loginName = dto.username().trim();
        SysUser user = userMapper.selectOne(
                Wrappers.<SysUser>lambdaQuery().eq(SysUser::getUsername, loginName));
        if (user == null) {
            user = resolveDoctorByRealName(loginName);
        }
        if (user == null || !passwordEncoder.matches(dto.password(), user.getPassword())) {
            if (user == null && (loginName.equals("doctor") || loginName.matches("doctor\\d+"))) {
                throw new BizException(ErrorCode.LOGIN_FAILED,
                        "账号 " + loginName + " 不存在，请使用当前 doctorN 编号账号登录");
            }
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

    /**
     * 除编号账号外，医生可使用真实姓名登录；非医生姓名和重名情况都明确拒绝。
     */
    private SysUser resolveDoctorByRealName(String realName) {
        SysRole doctorRole = roleMapper.selectOne(Wrappers.<SysRole>lambdaQuery()
                .eq(SysRole::getRoleCode, "doctor").last("LIMIT 1"));
        if (doctorRole == null) {
            return null;
        }
        List<SysUser> doctors = userMapper.selectList(Wrappers.<SysUser>lambdaQuery()
                .eq(SysUser::getRealName, realName)
                .eq(SysUser::getRoleId, doctorRole.getId())
                .eq(SysUser::getStatus, 1)
                .last("LIMIT 2"));
        if (doctors.size() > 1) {
            throw new BizException(ErrorCode.BIZ_ERROR,
                    "存在多名同名医生，请使用 doctorN 编号账号登录");
        }
        if (doctors.size() == 1) {
            return doctors.get(0);
        }
        long nonDoctorMatches = userMapper.selectCount(Wrappers.<SysUser>lambdaQuery()
                .eq(SysUser::getRealName, realName)
                .eq(SysUser::getStatus, 1));
        if (nonDoctorMatches > 0) {
            throw new BizException(ErrorCode.BIZ_ERROR,
                    "仅医生账号支持姓名登录，请使用用户名或手机号登录");
        }
        return null;
    }

    @Override
    @Transactional
    public LoginVO register(RegisterDTO dto) {
        if (userMapper.selectCount(Wrappers.<SysUser>lambdaQuery()
                .eq(SysUser::getUsername, dto.phone())) > 0) {
            throw new BizException(ErrorCode.BIZ_ERROR, "该手机号已注册，请直接登录");
        }
        SysRole role = roleMapper.selectOne(Wrappers.<SysRole>lambdaQuery()
                .eq(SysRole::getRoleCode, "patient").last("LIMIT 1"));
        if (role == null) {
            throw new BizException(ErrorCode.BIZ_ERROR, "患者角色未初始化，请联系管理员");
        }

        Patient patient = null;
        boolean existingProfile = StringUtils.hasText(dto.idCard());
        if (existingProfile) {
            patient = patientMapper.selectOne(Wrappers.<Patient>lambdaQuery()
                    .eq(Patient::getIdCard, dto.idCard().toUpperCase()).last("LIMIT 1"));
        }
        if (patient != null) {
            if (patient.getUserId() != null) {
                throw new BizException(ErrorCode.BIZ_ERROR, "该门诊档案已绑定其他账号");
            }
            if (!dto.realName().trim().equals(patient.getName())
                    || !dto.phone().equals(patient.getPhone())) {
                throw new BizException(ErrorCode.BIZ_ERROR, "姓名、手机号与原门诊档案不一致");
            }
        } else {
            patient = new Patient();
            patient.setName(dto.realName().trim());
            patient.setGender(dto.gender() == null ? 1 : dto.gender());
            patient.setPhone(dto.phone());
            patient.setIdCard(existingProfile ? dto.idCard().toUpperCase() : null);
            patientMapper.insert(patient);
        }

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
    @Transactional
    public void resetPatientPassword(ResetPasswordDTO dto) {
        Patient patient = patientMapper.selectOne(Wrappers.<Patient>lambdaQuery()
                .eq(Patient::getIdCard, dto.idCard().toUpperCase()).last("LIMIT 1"));
        boolean identityMatched = patient != null && patient.getUserId() != null
                && dto.realName().trim().equals(patient.getName())
                && dto.phone().equals(patient.getPhone());
        SysUser user = identityMatched ? userMapper.selectById(patient.getUserId()) : null;
        SysRole role = user == null ? null : roleMapper.selectById(user.getRoleId());
        if (!identityMatched || user == null || role == null
                || !"patient".equals(role.getRoleCode())) {
            throw new BizException(ErrorCode.BIZ_ERROR, "姓名、手机号或身份证信息不匹配");
        }
        if (passwordEncoder.matches(dto.newPassword(), user.getPassword())) {
            throw new BizException(ErrorCode.BIZ_ERROR, "新密码不能与当前密码相同");
        }
        user.setPassword(passwordEncoder.encode(dto.newPassword()));
        userMapper.updateById(user);
        auditLogService.record("PATIENT", "PASSWORD_RESET", "SYS_USER", user.getId(),
                user.getUsername(), user.getId(), "患者通过实名信息重置密码",
                "密码已设置", "密码已重置");
    }

    @Override
    @Transactional
    public void changeOwnPassword(Long userId, ChangePasswordDTO dto) {
        SysUser user = userMapper.selectById(userId);
        if (user == null) {
            throw new BizException(ErrorCode.UNAUTHORIZED);
        }
        if (!passwordEncoder.matches(dto.oldPassword(), user.getPassword())) {
            throw new BizException(ErrorCode.BIZ_ERROR, "当前密码不正确");
        }
        if (passwordEncoder.matches(dto.newPassword(), user.getPassword())) {
            throw new BizException(ErrorCode.BIZ_ERROR, "新密码不能与当前密码相同");
        }
        boolean forced = user.getMustChangePassword() != null && user.getMustChangePassword() == 1;
        if (forced && !isStrongPassword(dto.newPassword())) {
            throw new BizException(ErrorCode.BIZ_ERROR,
                    "首次登录修改初始密码时，新密码需至少 8 位且同时包含字母和数字");
        }
        SysRole role = roleMapper.selectById(user.getRoleId());
        user.setPassword(passwordEncoder.encode(dto.newPassword()));
        user.setMustChangePassword(0);
        userMapper.updateById(user);
        auditLogService.record("SYSTEM", forced ? "USER_INITIAL_PASSWORD_CHANGE" : "USER_PASSWORD_CHANGE",
                "SYS_USER", user.getId(), user.getUsername(), user.getId(),
                (forced ? "账号首次登录修改初始密码：" : "用户修改当前账号密码：") + user.getUsername()
                        + "，角色：" + (role == null ? "-" : role.getRoleName()),
                "密码哈希已设置", "密码哈希已更新；强制改密已解除");
    }

    @Override
    public UserVO current(Long userId) {
        SysUser user = userMapper.selectById(userId);
        if (user == null) {
            throw new BizException(ErrorCode.UNAUTHORIZED);
        }
        if (user.getStatus() == null || user.getStatus() != 1) {
            throw new BizException(ErrorCode.ACCOUNT_DISABLED);
        }
        SysRole role = roleMapper.selectById(user.getRoleId());
        return toUserVO(user, role);
    }

    private UserVO toUserVO(SysUser user, SysRole role) {
        String roleCode = role == null ? "" : role.getRoleCode();
        String roleName = role == null ? "" : role.getRoleName();
        return new UserVO(user.getId(), user.getUsername(), user.getRealName(),
                roleCode, roleName, permissionService.menusOf(roleCode),
                permissionService.permissionCodesOf(roleCode),
                user.getMustChangePassword() != null && user.getMustChangePassword() == 1);
    }

    private boolean isStrongPassword(String password) {
        boolean hasLetter = password.chars().anyMatch(Character::isLetter);
        boolean hasDigit = password.chars().anyMatch(Character::isDigit);
        return password.length() >= 8 && hasLetter && hasDigit;
    }
}
