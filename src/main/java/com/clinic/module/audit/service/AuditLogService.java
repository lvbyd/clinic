package com.clinic.module.audit.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.clinic.module.audit.dto.AuditLogVO;
import com.clinic.module.audit.entity.OperationAuditLog;
import com.clinic.module.audit.mapper.OperationAuditLogMapper;
import com.clinic.module.system.entity.SysUser;
import com.clinic.module.system.mapper.SysUserMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
public class AuditLogService {

    private final OperationAuditLogMapper mapper;
    private final SysUserMapper userMapper;

    public AuditLogService(OperationAuditLogMapper mapper, SysUserMapper userMapper) {
        this.mapper = mapper;
        this.userMapper = userMapper;
    }

    /**
     * 在业务事务内写审计。业务回滚时，审计记录也会一起回滚。
     */
    @Transactional
    public void record(String moduleCode, String actionCode, String bizType, Long bizId,
                       String bizNo, Long operatorId, String summary,
                       String beforeData, String afterData) {
        SysUser user = operatorId == null ? null : userMapper.selectById(operatorId);
        OperationAuditLog log = new OperationAuditLog();
        log.setModuleCode(moduleCode);
        log.setActionCode(actionCode);
        log.setBizType(bizType);
        log.setBizId(bizId);
        log.setBizNo(trim(bizNo, 64));
        log.setOperatorId(operatorId);
        log.setOperatorName(user == null ? "系统" : user.getRealName());
        log.setSummary(trim(summary, 1000));
        log.setBeforeData(trim(beforeData, 1000));
        log.setAfterData(trim(afterData, 1000));
        log.setDeleted(0);
        mapper.insert(log);
    }

    public IPage<AuditLogVO> page(long page, long size, String moduleCode,
                                  String actionCode, String keyword) {
        var wrapper = Wrappers.<OperationAuditLog>lambdaQuery();
        if (StringUtils.hasText(moduleCode)) {
            wrapper.eq(OperationAuditLog::getModuleCode, moduleCode);
        }
        if (StringUtils.hasText(actionCode)) {
            wrapper.eq(OperationAuditLog::getActionCode, actionCode);
        }
        if (StringUtils.hasText(keyword)) {
            wrapper.and(q -> q.like(OperationAuditLog::getBizNo, keyword)
                    .or().like(OperationAuditLog::getOperatorName, keyword)
                    .or().like(OperationAuditLog::getSummary, keyword));
        }
        wrapper.orderByDesc(OperationAuditLog::getId);
        return mapper.selectPage(new Page<>(page, size), wrapper)
                .convert(log -> new AuditLogVO(log.getId(), log.getModuleCode(),
                        log.getActionCode(), log.getBizType(), log.getBizId(), log.getBizNo(),
                        log.getOperatorId(), log.getOperatorName(), log.getSummary(),
                        log.getBeforeData(), log.getAfterData(), log.getCreateTime()));
    }

    private String trim(String value, int maxLength) {
        if (value == null || value.length() <= maxLength) {
            return value;
        }
        return value.substring(0, maxLength - 3) + "...";
    }
}
