package com.clinic.module.basic.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.clinic.common.BizException;
import com.clinic.common.ErrorCode;
import com.clinic.common.PinyinInitials;
import com.clinic.module.basic.dto.DepartmentDTO;
import com.clinic.module.basic.dto.DepartmentVO;
import com.clinic.module.basic.entity.Department;
import com.clinic.module.basic.entity.Employee;
import com.clinic.module.basic.mapper.DepartmentMapper;
import com.clinic.module.basic.mapper.EmployeeMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.Map;

@Service
public class DepartmentService {

    private final DepartmentMapper mapper;
    private final EmployeeMapper employeeMapper;

    public DepartmentService(DepartmentMapper mapper, EmployeeMapper employeeMapper) {
        this.mapper = mapper;
        this.employeeMapper = employeeMapper;
    }

    public IPage<DepartmentVO> page(long page, long size, String keyword, Integer status) {
        var wrapper = Wrappers.<Department>lambdaQuery();
        if (status != null) {
            wrapper.eq(Department::getStatus, status);
        }
        wrapper.orderByAsc(Department::getSortNo).orderByDesc(Department::getId);
        List<Department> filtered = mapper.selectList(wrapper).stream()
                .filter(item -> PinyinInitials.matchesAny(keyword,
                        item.getDeptName(), item.getDeptCode()))
                .toList();
        long safePage = Math.max(1, page);
        long safeSize = Math.max(1, Math.min(size, 200));
        int from = (int) Math.min((safePage - 1) * safeSize, filtered.size());
        int to = (int) Math.min(from + safeSize, filtered.size());
        Page<DepartmentVO> result = new Page<>(safePage, safeSize, filtered.size());
        result.setRecords(filtered.subList(from, to).stream().map(this::toVO).toList());
        return result;
    }

    public DepartmentVO get(Long id) {
        return toVO(require(id));
    }

    @Transactional
    public Long create(DepartmentDTO dto) {
        if (mapper.selectCount(Wrappers.<Department>lambdaQuery()
                .eq(Department::getDeptCode, dto.deptCode())) > 0) {
            throw new BizException(ErrorCode.BIZ_ERROR, "科室编码已存在");
        }
        Department entity = new Department();
        apply(entity, dto);
        mapper.insert(entity);
        return entity.getId();
    }

    @Transactional
    public void update(Long id, DepartmentDTO dto) {
        Department entity = require(id);
        long duplicated = mapper.selectCount(Wrappers.<Department>lambdaQuery()
                .eq(Department::getDeptCode, dto.deptCode())
                .ne(Department::getId, id));
        if (duplicated > 0) {
            throw new BizException(ErrorCode.BIZ_ERROR, "科室编码已存在");
        }
        apply(entity, dto);
        mapper.updateById(entity);
    }

    @Transactional
    public void delete(Long id) {
        require(id);
        long employees = employeeMapper.selectCount(Wrappers.<Employee>lambdaQuery()
                .eq(Employee::getDeptId, id));
        if (employees > 0) {
            throw new BizException(ErrorCode.BIZ_ERROR, "该科室下仍有 " + employees + " 名职工，无法删除");
        }
        mapper.deleteById(id);
    }

    public List<Map<String, Object>> options() {
        return mapper.selectList(Wrappers.<Department>lambdaQuery()
                        .eq(Department::getStatus, 1)
                        .orderByAsc(Department::getSortNo))
                .stream()
                .map(d -> Map.<String, Object>of("id", d.getId(), "name", d.getDeptName()))
                .toList();
    }

    private Department require(Long id) {
        Department entity = mapper.selectById(id);
        if (entity == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "科室不存在");
        }
        return entity;
    }

    private void apply(Department entity, DepartmentDTO dto) {
        entity.setDeptCode(dto.deptCode());
        entity.setDeptName(dto.deptName());
        entity.setLocation(dto.location());
        entity.setPhone(dto.phone());
        entity.setCanReg(dto.canReg() == null ? 1 : dto.canReg());
        entity.setSortNo(dto.sortNo() == null ? 0 : dto.sortNo());
        entity.setStatus(dto.status() == null ? 1 : dto.status());
    }

    private DepartmentVO toVO(Department entity) {
        return new DepartmentVO(entity.getId(), entity.getDeptCode(), entity.getDeptName(),
                entity.getLocation(), entity.getPhone(), entity.getCanReg(),
                entity.getSortNo(), entity.getStatus(), entity.getCreateTime());
    }
}
