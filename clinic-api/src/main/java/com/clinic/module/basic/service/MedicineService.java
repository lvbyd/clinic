package com.clinic.module.basic.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.clinic.common.BizException;
import com.clinic.common.ErrorCode;
import com.clinic.module.basic.dto.MedicineDTO;
import com.clinic.module.basic.dto.MedicineVO;
import com.clinic.module.basic.entity.Medicine;
import com.clinic.module.basic.mapper.MedicineMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

@Service
public class MedicineService {

    private final MedicineMapper mapper;

    public MedicineService(MedicineMapper mapper) {
        this.mapper = mapper;
    }

    public IPage<MedicineVO> page(long page, long size, String keyword, String type, Integer status) {
        var wrapper = Wrappers.<Medicine>lambdaQuery();
        if (StringUtils.hasText(keyword)) {
            wrapper.and(q -> q.like(Medicine::getMedName, keyword)
                    .or().like(Medicine::getGenericName, keyword)
                    .or().like(Medicine::getMedCode, keyword));
        }
        if (StringUtils.hasText(type)) {
            wrapper.eq(Medicine::getType, type);
        }
        if (status != null) {
            wrapper.eq(Medicine::getStatus, status);
        }
        wrapper.orderByDesc(Medicine::getId);
        return mapper.selectPage(new Page<>(page, size), wrapper).convert(this::toVO);
    }

    public MedicineVO get(Long id) {
        return toVO(require(id));
    }

    @Transactional
    public Long create(MedicineDTO dto) {
        if (mapper.selectCount(Wrappers.<Medicine>lambdaQuery()
                .eq(Medicine::getMedCode, dto.medCode())) > 0) {
            throw new BizException(ErrorCode.BIZ_ERROR, "药品编码已存在");
        }
        Medicine entity = new Medicine();
        apply(entity, dto);
        entity.setStockTotal(0);
        mapper.insert(entity);
        return entity.getId();
    }

    @Transactional
    public void update(Long id, MedicineDTO dto) {
        Medicine entity = require(id);
        long duplicated = mapper.selectCount(Wrappers.<Medicine>lambdaQuery()
                .eq(Medicine::getMedCode, dto.medCode())
                .ne(Medicine::getId, id));
        if (duplicated > 0) {
            throw new BizException(ErrorCode.BIZ_ERROR, "药品编码已存在");
        }
        apply(entity, dto);
        mapper.updateById(entity);
    }

    @Transactional
    public void delete(Long id) {
        require(id);
        mapper.deleteById(id);
    }

    public List<Map<String, Object>> options() {
        return mapper.selectList(Wrappers.<Medicine>lambdaQuery()
                        .eq(Medicine::getStatus, 1)
                        .orderByAsc(Medicine::getMedName))
                .stream()
                .map(m -> Map.<String, Object>of("id", m.getId(), "name", m.getMedName(),
                        "price", m.getPrice(), "spec", m.getSpec() == null ? "" : m.getSpec()))
                .toList();
    }

    public List<String> types() {
        return mapper.selectList(Wrappers.<Medicine>lambdaQuery()
                        .select(Medicine::getType)
                        .isNotNull(Medicine::getType)
                        .groupBy(Medicine::getType))
                .stream().map(Medicine::getType).filter(StringUtils::hasText).toList();
    }

    private Medicine require(Long id) {
        Medicine entity = mapper.selectById(id);
        if (entity == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "药品不存在");
        }
        return entity;
    }

    private void apply(Medicine entity, MedicineDTO dto) {
        entity.setMedCode(dto.medCode());
        entity.setMedName(dto.medName());
        entity.setGenericName(dto.genericName());
        entity.setSpec(dto.spec());
        entity.setUnit(dto.unit());
        entity.setType(dto.type());
        entity.setPrice(dto.price() == null ? BigDecimal.ZERO : dto.price());
        entity.setWarnStock(dto.warnStock() == null ? 10 : dto.warnStock());
        entity.setStatus(dto.status() == null ? 1 : dto.status());
    }

    private MedicineVO toVO(Medicine entity) {
        return new MedicineVO(entity.getId(), entity.getMedCode(), entity.getMedName(),
                entity.getGenericName(), entity.getSpec(), entity.getUnit(), entity.getType(),
                entity.getPrice(), entity.getWarnStock(), entity.getStockTotal(),
                entity.getStatus(), entity.getCreateTime());
    }
}
