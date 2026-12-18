package com.clinic.module.clinic.support;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.clinic.common.BizException;
import com.clinic.common.ErrorCode;
import com.clinic.module.basic.entity.Employee;
import com.clinic.module.basic.mapper.EmployeeMapper;
import com.clinic.module.registration.entity.Registration;
import com.clinic.security.LoginUser;
import org.springframework.stereotype.Component;

/**
 * 接诊写操作的唯一权限边界：操作账号必须绑定为该挂号医生本人。
 * 管理员不会被隐式视为接诊医生。
 */
@Component
public class VisitDoctorGuard {
    private final EmployeeMapper employeeMapper;

    public VisitDoctorGuard(EmployeeMapper employeeMapper) {
        this.employeeMapper = employeeMapper;
    }

    public Employee requireAssignedDoctor(Registration registration, LoginUser user) {
        Employee employee = employeeOf(user);
        if (employee == null || registration.getDoctorId() == null
                || !registration.getDoctorId().equals(employee.getId())) {
            throw new BizException(ErrorCode.FORBIDDEN, "只有该挂号的接诊医生可以执行此操作");
        }
        return employee;
    }

    public boolean isAssignedDoctor(Registration registration, LoginUser user) {
        Employee employee = employeeOf(user);
        return employee != null && registration.getDoctorId() != null
                && registration.getDoctorId().equals(employee.getId());
    }

    public Long employeeIdOf(LoginUser user) {
        Employee employee = employeeOf(user);
        return employee == null ? null : employee.getId();
    }

    public Employee employeeOf(LoginUser user) {
        if (user == null || user.getId() == null) {
            return null;
        }
        return employeeMapper.selectOne(Wrappers.<Employee>lambdaQuery()
                .eq(Employee::getUserId, user.getId())
                .eq(Employee::getEmpType, 1)
                .last("LIMIT 1"));
    }
}
