package com.clinic.module.basic.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.clinic.common.BizException;
import com.clinic.common.ErrorCode;
import com.clinic.module.basic.dto.PatientDTO;
import com.clinic.module.basic.dto.PatientVO;
import com.clinic.module.basic.entity.Patient;
import com.clinic.module.basic.mapper.PatientMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
public class PatientService {

    private final PatientMapper mapper;

    public PatientService(PatientMapper mapper) {
        this.mapper = mapper;
    }

    public IPage<PatientVO> page(long page, long size, String keyword) {
        var wrapper = Wrappers.<Patient>lambdaQuery();
        if (StringUtils.hasText(keyword)) {
            wrapper.and(q -> q.like(Patient::getName, keyword)
                    .or().like(Patient::getPhone, keyword)
                    .or().like(Patient::getIdCard, keyword));
        }
        wrapper.orderByDesc(Patient::getId);
        return mapper.selectPage(new Page<>(page, size), wrapper).convert(this::toVO);
    }

    public PatientVO get(Long id) {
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
