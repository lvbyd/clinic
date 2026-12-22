package com.clinic.module.basic.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.clinic.common.BizException;
import com.clinic.common.ErrorCode;
import com.clinic.common.PinyinInitials;
import com.clinic.module.basic.dto.EmployeeDTO;
import com.clinic.module.basic.dto.EmployeeVO;
import com.clinic.module.basic.entity.Department;
import com.clinic.module.basic.entity.Employee;
import com.clinic.module.basic.mapper.DepartmentMapper;
import com.clinic.module.basic.mapper.EmployeeMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class EmployeeService {

    private final EmployeeMapper mapper;
    private final DepartmentMapper departmentMapper;

    public EmployeeService(EmployeeMapper mapper, DepartmentMapper departmentMapper) {
        this.mapper = mapper;
        this.departmentMapper = departmentMapper;
    }

    public IPage<EmployeeVO> page(long page, long size, String keyword, Integer empType, Integer status) {
        var wrapper = Wrappers.<Employee>lambdaQuery();
        if (empType != null) {
            wrapper.eq(Employee::getEmpType, empType);
        }
        if (status != null) {
            wrapper.eq(Employee::getStatus, status);
        }
        wrapper.orderByAsc(Employee::getEmpType).orderByAsc(Employee::getEmpNo);

        List<Employee> all = mapper.selectList(wrapper);
        Map<Long, String> deptNames = departmentNames(all);
        List<EmployeeVO> filtered = all.stream()
                .map(e -> toVO(e, deptNames.get(e.getDeptId())))
                .filter(item -> PinyinInitials.matchesAny(keyword,
                        item.name(), item.empNo(), item.phone(), item.deptName()))
                .toList();
        long safePage = Math.max(1, page);
        long safeSize = Math.max(1, Math.min(size, 200));
        int from = (int) Math.min((safePage - 1) * safeSize, filtered.size());
        int to = (int) Math.min(from + safeSize, filtered.size());
        Page<EmployeeVO> result = new Page<>(safePage, safeSize, filtered.size());
        result.setRecords(filtered.subList(from, to));
        return result;
    }

    public EmployeeVO get(Long id) {
        Employee entity = require(id);
        return toVO(entity, deptName(entity.getDeptId()));
    }

    @Transactional
    public Long create(EmployeeDTO dto) {
        if (mapper.selectCount(Wrappers.<Employee>lambdaQuery().eq(Employee::getEmpNo, dto.empNo())) > 0) {
            throw new BizException(ErrorCode.BIZ_ERROR, "工号已存在");
        }
        checkDept(dto.deptId());
        Employee entity = new Employee();
        apply(entity, dto);
        mapper.insert(entity);
        return entity.getId();
    }

    @Transactional
    public void update(Long id, EmployeeDTO dto) {
        Employee entity = require(id);
        long duplicated = mapper.selectCount(Wrappers.<Employee>lambdaQuery()
                .eq(Employee::getEmpNo, dto.empNo())
                .ne(Employee::getId, id));
        if (duplicated > 0) {
            throw new BizException(ErrorCode.BIZ_ERROR, "工号已存在");
        }
        checkDept(dto.deptId());
        apply(entity, dto);
        mapper.updateById(entity);
    }

    @Transactional
    public void delete(Long id) {
        require(id);
        mapper.deleteById(id);
    }

    private void checkDept(Long deptId) {
        if (deptId != null && departmentMapper.selectById(deptId) == null) {
            throw new BizException(ErrorCode.BIZ_ERROR, "所选科室不存在");
        }
    }

    private Employee require(Long id) {
        Employee entity = mapper.selectById(id);
        if (entity == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "职工不存在");
        }
        return entity;
    }

    private String deptName(Long deptId) {
        if (deptId == null) {
            return null;
        }
        Department dept = departmentMapper.selectById(deptId);
        return dept == null ? null : dept.getDeptName();
    }

    private Map<Long, String> departmentNames(List<Employee> employees) {
        List<Long> ids = employees.stream().map(Employee::getDeptId)
                .filter(java.util.Objects::nonNull).distinct().toList();
        if (ids.isEmpty()) {
            return Map.of();
        }
        return departmentMapper.selectBatchIds(ids).stream()
                .collect(Collectors.toMap(Department::getId, Department::getDeptName, (a, b) -> a));
    }

    private void apply(Employee entity, EmployeeDTO dto) {
        entity.setEmpNo(dto.empNo());
        entity.setName(dto.name());
        entity.setGender(dto.gender() == null ? 1 : dto.gender());
        entity.setTitle(dto.title());
        entity.setEmpType(dto.empType());
        entity.setDeptId(dto.deptId());
        entity.setSpecialty(dto.specialty());
        entity.setPhone(dto.phone());
        entity.setUserId(dto.userId());
        entity.setStatus(dto.status() == null ? 1 : dto.status());
    }

    private EmployeeVO toVO(Employee entity, String deptName) {
        return new EmployeeVO(entity.getId(), entity.getEmpNo(), entity.getName(), entity.getGender(),
                entity.getTitle(), entity.getEmpType(), entity.getDeptId(), deptName,
                entity.getSpecialty(), entity.getPhone(), entity.getUserId(),
                entity.getStatus(), entity.getCreateTime());
    }
}
