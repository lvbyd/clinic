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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

@Component
public class DataInitializer implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(DataInitializer.class);

    private final SysRoleMapper roleMapper;
    private final SysUserMapper userMapper;
    private final PatientMapper patientMapper;
    private final PasswordEncoder passwordEncoder;
    private final JdbcTemplate jdbc;

    public DataInitializer(SysRoleMapper roleMapper, SysUserMapper userMapper,
                           PatientMapper patientMapper, PasswordEncoder passwordEncoder,
                           JdbcTemplate jdbc) {
        this.roleMapper = roleMapper;
        this.userMapper = userMapper;
        this.patientMapper = patientMapper;
        this.passwordEncoder = passwordEncoder;
        this.jdbc = jdbc;
    }

    @Override
    public void run(String... args) {
        ensureRole("admin", "管理员", "系统全部权限");
        ensureRole("doctor", "医生", "接诊与开方");
        ensureRole("pharmacist", "药师", "发药与库存");
        ensureRole("cashier", "挂号收费员", "挂号、签到、收费与退费");
        ensureRole("patient", "患者", "患者自助端");
        ensureRole("examiner", "检验检查医生", "检查执行与报告");

        ensureDemoUser("admin", "系统管理员", "admin", "13800000000");
        ensureDemoUser("doctor", "王医生", "doctor", "13800000001");
        ensureDemoUser("pharmacist", "李药师", "pharmacist", "13800000004");
        ensureDemoUser("cashier", "张收费", "cashier", "13800000005");
        ensureDemoUser("examiner", "陈检验", "examiner", "13800000006");
        bindEmployee("doctor", 1);
        bindEmployee("pharmacist", 2);
        bindEmployee("cashier", 3);
        bindEmployee("examiner", 4);

        ensurePatientAccount();
    }

    private void ensureDemoUser(String username, String realName, String roleCode, String phone) {
        if (userMapper.selectCount(Wrappers.<SysUser>lambdaQuery()
                .eq(SysUser::getUsername, username)) > 0) {
            return;
        }
        SysUser account = user(username, realName, roleId(roleCode));
        account.setPhone(phone);
        userMapper.insert(account);
        log.info("seed demo user {}, default password: 123456", username);
    }

    private void bindEmployee(String username, int employeeType) {
        Long userId = jdbc.query("SELECT id FROM sys_user WHERE username=? AND deleted=0 LIMIT 1",
                (rs, rowNum) -> rs.getLong(1), username).stream().findFirst().orElse(null);
        if (userId == null) {
            return;
        }
        Integer bound = jdbc.queryForObject("""
                SELECT COUNT(*) FROM employee WHERE user_id=? AND emp_type=? AND deleted=0
                """, Integer.class, userId, employeeType);
        if (bound != null && bound > 0) {
            return;
        }
        String sql;
        if (employeeType == 1) {
            sql = """
                    SELECT e.id FROM employee e LEFT JOIN department d ON d.id=e.dept_id
                    WHERE e.emp_type=1 AND e.user_id IS NULL AND e.deleted=0
                      AND e.status=1 AND d.deleted=0
                    ORDER BY CASE d.dept_code WHEN 'QK' THEN 0 WHEN 'NK' THEN 1 ELSE 2 END,e.id
                    LIMIT 1
                    """;
        } else {
            sql = """
                    SELECT id FROM employee
                    WHERE emp_type=? AND user_id IS NULL AND deleted=0 AND status=1
                    ORDER BY id LIMIT 1
                    """;
        }
        Long employeeId;
        if (employeeType == 1) {
            employeeId = jdbc.query(sql, (rs, rowNum) -> rs.getLong(1)).stream().findFirst().orElse(null);
        } else {
            employeeId = jdbc.query(sql, (rs, rowNum) -> rs.getLong(1), employeeType)
                    .stream().findFirst().orElse(null);
        }
        if (employeeId != null) {
            jdbc.update("UPDATE employee SET user_id=? WHERE id=? AND user_id IS NULL",
                    userId, employeeId);
            log.info("bind demo user {} to employee {}", username, employeeId);
        }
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
