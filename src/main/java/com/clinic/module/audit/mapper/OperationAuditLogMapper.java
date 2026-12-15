package com.clinic.module.audit.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.clinic.module.audit.entity.OperationAuditLog;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface OperationAuditLogMapper extends BaseMapper<OperationAuditLog> {
}
