package com.clinic.module.schedule.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.clinic.module.schedule.entity.Schedule;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface ScheduleMapper extends BaseMapper<Schedule> {

    @Delete("DELETE FROM schedule WHERE id = #{id}")
    int physicalDelete(@Param("id") Long id);

    @Select("SELECT COUNT(*) FROM registration WHERE schedule_id = #{id} AND visit_status < 5 AND deleted = 0")
    long countActiveRegistration(@Param("id") Long id);
}
