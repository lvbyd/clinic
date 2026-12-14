package com.clinic.config;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.clinic.module.basic.entity.Patient;
import com.clinic.module.basic.mapper.PatientMapper;
import com.clinic.module.system.entity.SysRole;
import com.clinic.module.system.entity.SysUser;
import com.clinic.module.system.mapper.SysRoleMapper;
import com.clinic.module.system.mapper.SysUserMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

@Component
public class DataInitializer implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(DataInitializer.class);

    private final SysRoleMapper roleMapper;
    private final SysUserMapper userMapper;
    private final PatientMapper patientMapper;
    private final PasswordEncoder passwordEncoder;

    public DataInitializer(SysRoleMapper roleMapper, SysUserMapper userMapper,
                           PatientMapper patientMapper, PasswordEncoder passwordEncoder) {
        this.roleMapper = roleMapper;
        this.userMapper = userMapper;
        this.patientMapper = patientMapper;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    public void run(String... args) {
        ensureRole("admin", "管理员", "系统全部权限");
        ensureRole("doctor", "医生", "接诊与开方");
        ensureRole("pharmacist", "药师", "发药与库存");
        ensureRole("cashier", "收费员", "挂号与收费");
        ensureRole("patient", "患者", "患者自助端");

        if (userMapper.selectCount(Wrappers.<SysUser>lambdaQuery()
                .eq(SysUser::getUsername, "admin")) == 0) {
            userMapper.insert(user("admin", "系统管理员", roleId("admin")));
            userMapper.insert(user("doctor", "王医生", roleId("doctor")));
            userMapper.insert(user("pharmacist", "李药师", roleId("pharmacist")));
            userMapper.insert(user("cashier", "张收费", roleId("cashier")));
            log.info("seed users done, default password: 123456");
        }

        ensurePatientAccount();
    }

    private void ensureRole(String code, String name, String remark) {
        if (roleMapper.selectCount(Wrappers.<SysRole>lambdaQuery()
                .eq(SysRole::getRoleCode, code)) == 0) {
            roleMapper.insert(role(code, name, remark));
            log.info("seed role {}", code);
        }
    }

    private void ensurePatientAccount() {
        SysRole patientRole = roleMapper.selectOne(Wrappers.<SysRole>lambdaQuery()
                .eq(SysRole::getRoleCode, "patient").last("LIMIT 1"));
        if (patientRole == null) {
            return;
        }
        Patient patient = patientMapper.selectOne(Wrappers.<Patient>lambdaQuery()
                .eq(Patient::getPhone, "13900000001")
                .last("LIMIT 1"));
        if (patient == null || patient.getUserId() != null) {
            return;
        }
        String username = patient.getPhone();
        SysUser exist = userMapper.selectOne(Wrappers.<SysUser>lambdaQuery()
                .eq(SysUser::getUsername, username).last("LIMIT 1"));
        Long userId;
        if (exist == null) {
            SysUser user = user(username, patient.getName(), patientRole.getId());
            user.setPhone(patient.getPhone());
            userMapper.insert(user);
            userId = user.getId();
            log.info("seed patient account {}, default password: 123456", username);
        } else {
            userId = exist.getId();
        }
        patient.setUserId(userId);
        patientMapper.updateById(patient);
    }

    private Long roleId(String code) {
        SysRole role = roleMapper.selectOne(Wrappers.<SysRole>lambdaQuery()
                .eq(SysRole::getRoleCode, code));
        return role == null ? null : role.getId();
    }

    private SysRole role(String code, String name, String remark) {
        SysRole role = new SysRole();
        role.setRoleCode(code);
        role.setRoleName(name);
        role.setRemark(remark);
        return role;
    }

    private SysUser user(String username, String realName, Long roleId) {
        SysUser user = new SysUser();
        user.setUsername(username);
        user.setPassword(passwordEncoder.encode("123456"));
        user.setRealName(realName);
        user.setPhone("13800000000");
        user.setRoleId(roleId);
        user.setStatus(1);
        user.setCreateBy("system");
        user.setDeleted(0);
        return user;
    }
}
