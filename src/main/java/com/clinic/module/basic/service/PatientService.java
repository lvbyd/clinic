package com.clinic.module.basic.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.clinic.common.BizException;
import com.clinic.common.ErrorCode;
import com.clinic.module.basic.entity.Employee;
import com.clinic.module.basic.dto.PatientDTO;
import com.clinic.module.basic.dto.PatientVO;
import com.clinic.module.basic.entity.Patient;
import com.clinic.module.basic.mapper.PatientMapper;
import com.clinic.module.basic.mapper.EmployeeMapper;
import com.clinic.module.registration.entity.Registration;
import com.clinic.module.registration.mapper.RegistrationMapper;
import com.clinic.security.LoginUser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.List;

@Service
public class PatientService {

    private final PatientMapper mapper;
    private final EmployeeMapper employeeMapper;
    private final RegistrationMapper registrationMapper;

    public PatientService(PatientMapper mapper, EmployeeMapper employeeMapper,
                          RegistrationMapper registrationMapper) {
        this.mapper = mapper;
        this.employeeMapper = employeeMapper;
        this.registrationMapper = registrationMapper;
    }

    public IPage<PatientVO> page(long page, long size, String keyword, LoginUser user) {
        var wrapper = Wrappers.<Patient>lambdaQuery();
        if (user != null && "doctor".equals(user.getRoleCode())) {
            List<Long> patientIds = relatedPatientIds(user);
            if (patientIds.isEmpty()) {
                wrapper.apply("1 = 0");
            } else {
                wrapper.in(Patient::getId, patientIds);
            }
        }
        if (StringUtils.hasText(keyword)) {
            wrapper.and(q -> q.like(Patient::getName, keyword)
                    .or().like(Patient::getPhone, keyword)
                    .or().like(Patient::getIdCard, keyword));
        }
        wrapper.orderByDesc(Patient::getId);
        return mapper.selectPage(new Page<>(page, size), wrapper).convert(this::toVO);
    }

    public PatientVO get(Long id, LoginUser user) {
        if (user != null && "doctor".equals(user.getRoleCode())
                && !relatedPatientIds(user).contains(id)) {
            throw new BizException(ErrorCode.FORBIDDEN,
                    "无权查看该患者档案：仅可查看本人接诊或本科室接诊过的患者");
        }
        return toVO(require(id));
    }

    @Transactional
    public Long create(PatientDTO dto) {
        checkIdCard(dto.idCard(), null);
        Patient entity = new Patient();
        apply(entity, dto);
        mapper.insert(entity);
        return entity.getId();
    }

    @Transactional
    public void update(Long id, PatientDTO dto) {
        Patient entity = require(id);
        checkIdCard(dto.idCard(), id);
        apply(entity, dto);
        mapper.updateById(entity);
    }

    @Transactional
    public void delete(Long id) {
        require(id);
        mapper.deleteById(id);
    }

    private void checkIdCard(String idCard, Long excludeId) {
        if (!StringUtils.hasText(idCard)) {
            return;
        }
        var wrapper = Wrappers.<Patient>lambdaQuery().eq(Patient::getIdCard, idCard);
        if (excludeId != null) {
            wrapper.ne(Patient::getId, excludeId);
        }
        if (mapper.selectCount(wrapper) > 0) {
            throw new BizException(ErrorCode.BIZ_ERROR, "身份证号已存在");
        }
    }

    private Patient require(Long id) {
        Patient entity = mapper.selectById(id);
        if (entity == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "患者不存在");
        }
        return entity;
    }

    private List<Long> relatedPatientIds(LoginUser user) {
        Employee doctor = employeeMapper.selectOne(Wrappers.<Employee>lambdaQuery()
                .eq(Employee::getUserId, user.getId())
                .eq(Employee::getEmpType, 1)
                .last("LIMIT 1"));
        if (doctor == null) {
            throw new BizException(ErrorCode.FORBIDDEN, "当前账号未关联医生档案，无权查看患者档案");
        }
        var query = Wrappers.<Registration>lambdaQuery();
        if (doctor.getDeptId() == null) {
            query.eq(Registration::getDoctorId, doctor.getId());
        } else {
            query.and(q -> q.eq(Registration::getDoctorId, doctor.getId())
                    .or().eq(Registration::getDeptId, doctor.getDeptId()));
        }
        return registrationMapper.selectList(query).stream()
                .map(Registration::getPatientId).distinct().toList();
    }

    private void apply(Patient entity, PatientDTO dto) {
        entity.setName(dto.name());
        entity.setGender(dto.gender() == null ? 1 : dto.gender());
        entity.setBirthday(dto.birthday());
        entity.setIdCard(StringUtils.hasText(dto.idCard()) ? dto.idCard() : null);
        entity.setPhone(dto.phone());
        entity.setAddress(dto.address());
        entity.setAllergyHistory(dto.allergyHistory());
    }

    private PatientVO toVO(Patient entity) {
        return new PatientVO(entity.getId(), entity.getName(), entity.getGender(), entity.getBirthday(),
                entity.getIdCard(), entity.getPhone(), entity.getAddress(),
                entity.getAllergyHistory(), entity.getCreateTime());
    }
}
