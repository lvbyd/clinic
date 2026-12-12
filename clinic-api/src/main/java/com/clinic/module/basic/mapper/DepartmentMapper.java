package com.clinic.module.basic.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.clinic.module.basic.entity.Department;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface DepartmentMapper extends BaseMapper<Department> {
}
