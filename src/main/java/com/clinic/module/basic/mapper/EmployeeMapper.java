package com.clinic.module.basic.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.clinic.module.basic.entity.Employee;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface EmployeeMapper extends BaseMapper<Employee> {

    @Select("SELECT COUNT(*) FROM employee WHERE user_id = #{userId} AND emp_type = 1")
    long countDoctorRecordsByUserId(@Param("userId") Long userId);

    @Select("""
            SELECT COUNT(*) FROM employee
            WHERE user_id = #{userId} AND emp_type = 1 AND status = 1 AND deleted = 0
            """)
    long countActiveDoctorByUserId(@Param("userId") Long userId);

    @Update("""
            UPDATE employee SET user_id = #{userId}, update_time = NOW()
            WHERE id = #{employeeId} AND user_id IS NULL AND deleted = 0
            """)
    int bindUserIfUnbound(@Param("employeeId") Long employeeId, @Param("userId") Long userId);
}
