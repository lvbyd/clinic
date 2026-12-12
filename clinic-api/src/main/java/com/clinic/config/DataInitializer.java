package com.clinic.config;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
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
    private final PasswordEncoder passwordEncoder;

    public DataInitializer(SysRoleMapper roleMapper, SysUserMapper userMapper,
                           PasswordEncoder passwordEncoder) {
        this.roleMapper = roleMapper;
        this.userMapper = userMapper;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    public void run(String... args) {
        if (roleMapper.selectCount(null) == 0) {
            roleMapper.insert(role("admin", "管理员", "系统全部权限"));
            roleMapper.insert(role("doctor", "医生", "接诊与开方"));
            roleMapper.insert(role("pharmacist", "药师", "发药与库存"));
            roleMapper.insert(role("cashier", "收费员", "挂号与收费"));
            log.info("seed roles done");
        }

        if (userMapper.selectCount(null) == 0) {
            SysRole admin = roleMapper.selectOne(
                    Wrappers.<SysRole>lambdaQuery().eq(SysRole::getRoleCode, "admin"));
            SysRole doctor = roleMapper.selectOne(
                    Wrappers.<SysRole>lambdaQuery().eq(SysRole::getRoleCode, "doctor"));
            SysRole pharmacist = roleMapper.selectOne(
                    Wrappers.<SysRole>lambdaQuery().eq(SysRole::getRoleCode, "pharmacist"));
            SysRole cashier = roleMapper.selectOne(
                    Wrappers.<SysRole>lambdaQuery().eq(SysRole::getRoleCode, "cashier"));

            userMapper.insert(user("admin", "系统管理员", admin.getId()));
            userMapper.insert(user("doctor", "王医生", doctor.getId()));
            userMapper.insert(user("pharmacist", "李药师", pharmacist.getId()));
            userMapper.insert(user("cashier", "张收费", cashier.getId()));
            log.info("seed users done, default password: 123456");
        }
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
