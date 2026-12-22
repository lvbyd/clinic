package com.clinic.module.system.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.clinic.module.system.entity.SysUser;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface SysUserMapper extends BaseMapper<SysUser> {

    @Delete("DELETE FROM sys_user WHERE id = #{id}")
    int physicalDeleteById(@Param("id") Long id);

    @Select("SELECT COUNT(*) FROM sys_user WHERE username = #{username}")
    long countByUsernameIncludingDeleted(@Param("username") String username);

    @Select("SELECT COUNT(*) FROM sys_user WHERE phone = #{phone}")
    long countByPhoneIncludingDeleted(@Param("phone") String phone);

    @Select("SELECT username FROM sys_user WHERE username LIKE CONCAT(#{prefix}, '%')")
    List<String> selectUsernamesByPrefixIncludingDeleted(@Param("prefix") String prefix);
}
