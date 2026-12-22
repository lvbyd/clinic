package com.clinic.module.registration.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.clinic.module.registration.entity.Registration;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface RegistrationMapper extends BaseMapper<Registration> {
    @Select("SELECT * FROM registration WHERE id=#{id} AND deleted=0 FOR UPDATE")
    @Options(flushCache = Options.FlushCachePolicy.TRUE, useCache = false)
    Registration selectByIdForUpdate(Long id);
}
