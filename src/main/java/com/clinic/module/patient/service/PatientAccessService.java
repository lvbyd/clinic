package com.clinic.module.patient.service;

import com.clinic.common.BizException;
import com.clinic.common.ErrorCode;
import com.clinic.security.LoginUser;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class PatientAccessService {
    private final JdbcTemplate jdbc;

    public PatientAccessService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Long ownPatientId(Long accountUserId) {
        List<Long> ids = jdbc.query("SELECT id FROM patient WHERE user_id=? AND deleted=0 ORDER BY id LIMIT 1",
                (rs, rowNum) -> rs.getLong(1), accountUserId);
        if (ids.isEmpty()) {
            throw new BizException(ErrorCode.FORBIDDEN, "当前账号未关联本人就诊档案");
        }
        return ids.get(0);
    }

    public Long resolve(LoginUser user, Long requestedPatientId) {
        if (user == null || !"patient".equals(user.getRoleCode())) {
            throw new BizException(ErrorCode.FORBIDDEN, "仅患者账号可访问");
        }
        Long ownId = ownPatientId(user.getId());
        if (requestedPatientId == null || requestedPatientId.equals(ownId)) {
            return ownId;
        }
        Integer count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM patient_family
                WHERE account_user_id=? AND patient_id=? AND deleted=0
                """, Integer.class, user.getId(), requestedPatientId);
        if (count == null || count == 0) {
            throw new BizException(ErrorCode.FORBIDDEN, "无权访问该就诊人的数据");
        }
        return requestedPatientId;
    }

    public Long current(Long accountUserId) {
        Long selected = com.clinic.module.patient.support.PatientContext.get();
        return selected == null ? ownPatientId(accountUserId) : selected;
    }
}
