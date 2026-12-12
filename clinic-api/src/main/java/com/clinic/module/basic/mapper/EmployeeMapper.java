package com.clinic.module.basic.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.clinic.module.basic.entity.Employee;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface EmployeeMapper extends BaseMapper<Employee> {
}
