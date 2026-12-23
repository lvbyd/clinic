package com.clinic.module.schedule.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.clinic.common.BizException;
import com.clinic.common.ErrorCode;
import com.clinic.module.basic.entity.Department;
import com.clinic.module.basic.entity.Employee;
import com.clinic.module.basic.mapper.DepartmentMapper;
import com.clinic.module.basic.mapper.EmployeeMapper;
import com.clinic.module.schedule.dto.DoctorScheduleVO;
import com.clinic.module.schedule.dto.ScheduleBatchDTO;
import com.clinic.module.schedule.dto.ScheduleDTO;
import com.clinic.module.schedule.dto.ScheduleVO;
import com.clinic.module.schedule.dto.SlotInfo;
import com.clinic.module.schedule.dto.SlotVO;
import com.clinic.module.schedule.entity.Schedule;
import com.clinic.module.schedule.mapper.ScheduleMapper;
import com.clinic.module.schedule.support.ScheduleSlots;
import org.springframework.stereotype.Service;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class ScheduleService {

    private static final BigDecimal FEE_CHIEF = new BigDecimal("20.00");
    private static final BigDecimal FEE_ASSOCIATE = new BigDecimal("15.00");
    private static final BigDecimal FEE_ATTENDING = new BigDecimal("10.00");
    private static final BigDecimal FEE_RESIDENT = new BigDecimal("8.00");
    private static final int DEFAULT_TOTAL_NUM = 10;
    private static final int SENIOR_TOTAL_NUM = 12;

    private final ScheduleMapper mapper;
    private final EmployeeMapper employeeMapper;
    private final DepartmentMapper departmentMapper;

    public ScheduleService(ScheduleMapper mapper, EmployeeMapper employeeMapper,
                           DepartmentMapper departmentMapper) {
        this.mapper = mapper;
        this.employeeMapper = employeeMapper;
        this.departmentMapper = departmentMapper;
    }

    public IPage<ScheduleVO> page(long page, long size, LocalDate workDate, Long deptId,
                                  Long doctorId, Integer status) {
        return page(page, size, workDate, deptId, doctorId, status, false);
    }

    public IPage<ScheduleVO> page(long page, long size, LocalDate workDate, Long deptId,
                                  Long doctorId, Integer status, Boolean tight) {
        if (Boolean.TRUE.equals(tight)) {
            LocalDate today = LocalDate.now();
            List<Schedule> filtered = mapper.selectList(Wrappers.<Schedule>lambdaQuery()
                            .between(Schedule::getWorkDate, today, today.plusDays(2))
                            .ne(Schedule::getStatus, 3)
                            .eq(deptId != null, Schedule::getDeptId, deptId))
                    .stream().filter(item -> item.getRemainNum() != null
                            && item.getRemainNum() <= Math.max(1,
                            item.getTotalNum() == null ? 0 : item.getTotalNum() / 5))
                    .sorted(java.util.Comparator.comparing(Schedule::getWorkDate)
                            .thenComparing(Schedule::getTimeSlot))
                    .toList();
            long safePage = Math.max(1, page);
            long safeSize = Math.max(1, size);
            int from = (int) Math.min((safePage - 1) * safeSize, filtered.size());
            int to = (int) Math.min(from + safeSize, filtered.size());
            Map<Long, Employee> doctors = doctorsOf(filtered);
            Map<Long, Department> depts = departmentsOf(filtered);
            Page<ScheduleVO> result = new Page<>(safePage, safeSize, filtered.size());
            result.setRecords(filtered.subList(from, to).stream()
                    .map(item -> toVO(item, doctors.get(item.getDoctorId()), depts.get(item.getDeptId())))
                    .toList());
            return result;
        }
        var wrapper = Wrappers.<Schedule>lambdaQuery();
        if (workDate != null) {
            wrapper.eq(Schedule::getWorkDate, workDate);
        } else {
            wrapper.ge(Schedule::getWorkDate, LocalDate.now());
        }
        if (deptId != null) {
            wrapper.eq(Schedule::getDeptId, deptId);
        }
        if (doctorId != null) {
            wrapper.eq(Schedule::getDoctorId, doctorId);
        }
        if (status != null) {
            wrapper.eq(Schedule::getStatus, status);
        }
        wrapper.orderByAsc(Schedule::getWorkDate).orderByAsc(Schedule::getTimeSlot)
                .orderByAsc(Schedule::getId);

        IPage<Schedule> result = mapper.selectPage(new Page<>(page, size), wrapper);
        Map<Long, Employee> doctors = doctorsOf(result.getRecords());
        Map<Long, Department> depts = departmentsOf(result.getRecords());
        return result.convert(s -> toVO(s, doctors.get(s.getDoctorId()), depts.get(s.getDeptId())));
    }

    public ScheduleVO get(Long id) {
        Schedule entity = require(id);
        return toVO(entity, employeeMapper.selectById(entity.getDoctorId()),
                departmentMapper.selectById(entity.getDeptId()));
    }

    @Transactional
    public Long create(ScheduleDTO dto) {
        Employee doctor = requireDoctor(dto.doctorId());
        Department dept = requireBookableDept(doctor.getDeptId());
        if (exists(dto.doctorId(), dto.workDate(), dto.timeSlot(), null)) {
            throw new BizException(ErrorCode.BIZ_ERROR, "该医生当天该时段已有排班");
        }
        Schedule entity = new Schedule();
        entity.setDoctorId(doctor.getId());
        entity.setDeptId(dept.getId());
        entity.setWorkDate(dto.workDate());
        entity.setTimeSlot(dto.timeSlot());
        entity.setTotalNum(dto.totalNum());
        entity.setRemainNum(dto.totalNum());
        // 挂号费以医生职称为唯一来源，请求中的 regFee 仅为旧客户端兼容字段。
        entity.setRegFee(feeForTitle(doctor.getTitle()));
        entity.setVersion(0);
        entity.setStatus(1);
        mapper.insert(entity);
        return entity.getId();
    }

    @Transactional
    public Map<String, Object> batchCreate(ScheduleBatchDTO dto) {
        if (dto.endDate().isBefore(dto.startDate())) {
            throw new BizException(ErrorCode.PARAM_ERROR, "结束日期不能早于开始日期");
        }
        if (ChronoUnit.DAYS.between(dto.startDate(), dto.endDate()) > 31) {
            throw new BizException(ErrorCode.PARAM_ERROR, "单次批量生成不能超过 31 天");
        }
        Employee doctor = requireDoctor(dto.doctorId());
        Department dept = requireBookableDept(doctor.getDeptId());
        List<String> slots = new ArrayList<>(new LinkedHashSet<>(dto.timeSlots()));

        int created = 0;
        int skipped = 0;
        for (LocalDate date = dto.startDate(); !date.isAfter(dto.endDate()); date = date.plusDays(1)) {
            for (String slot : slots) {
                if (!StringUtils.hasText(slot)) {
                    continue;
                }
                if (exists(doctor.getId(), date, slot, null)) {
                    skipped++;
                    continue;
                }
                Schedule entity = new Schedule();
                entity.setDoctorId(doctor.getId());
                entity.setDeptId(dept.getId());
                entity.setWorkDate(date);
                entity.setTimeSlot(slot);
                entity.setTotalNum(dto.totalNum());
                entity.setRemainNum(dto.totalNum());
                entity.setRegFee(feeForTitle(doctor.getTitle()));
                entity.setVersion(0);
                entity.setStatus(1);
                mapper.insert(entity);
                created++;
            }
        }
        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("created", created);
        summary.put("skipped", skipped);
        return summary;
    }

    @Transactional
    public void update(Long id, ScheduleDTO dto) {
        Schedule entity = require(id);
        int booked = entity.getTotalNum() - entity.getRemainNum();
        if (dto.totalNum() < booked) {
            throw new BizException(ErrorCode.BIZ_ERROR, "号源总数不能小于已挂号数 " + booked);
        }
        int diff = dto.totalNum() - entity.getTotalNum();
        entity.setTotalNum(dto.totalNum());
        entity.setRemainNum(Math.max(0, entity.getRemainNum() + diff));
        Employee doctor = employeeMapper.selectById(entity.getDoctorId());
        entity.setRegFee(feeForTitle(doctor == null ? null : doctor.getTitle()));
        if (entity.getRemainNum() == 0 && entity.getStatus() == 1) {
            entity.setStatus(2);
        } else if (entity.getRemainNum() > 0 && entity.getStatus() == 2) {
            entity.setStatus(1);
        }
        mapper.updateById(entity);
    }

    @Transactional
    public void changeStatus(Long id, Integer status) {
        if (status == null || (status != 1 && status != 3)) {
            throw new BizException(ErrorCode.PARAM_ERROR, "状态只能为 1 恢复或 3 停诊");
        }
        Schedule entity = require(id);
        if (status == 3) {
            entity.setStatus(3);
        } else if (entity.getStatus() == 0) {
            entity.setStatus(0);
        } else {
            entity.setStatus(entity.getRemainNum() > 0 ? 1 : 2);
        }
        mapper.updateById(entity);
    }

    @Transactional
    public void delete(Long id) {
        require(id);
        long active = mapper.countActiveRegistration(id);
        if (active > 0) {
            throw new BizException(ErrorCode.BIZ_ERROR, "该号源已有 " + active + " 条挂号记录，不能删除，可改为停诊");
        }
        mapper.physicalDelete(id);
    }

    public List<Map<String, Object>> doctors() {
        List<Employee> list = employeeMapper.selectList(Wrappers.<Employee>lambdaQuery()
                .eq(Employee::getEmpType, 1)
                .eq(Employee::getStatus, 1)
                .orderByAsc(Employee::getEmpNo));
        Map<Long, String> deptNames = departmentMapper.selectList(null).stream()
                .collect(Collectors.toMap(Department::getId, Department::getDeptName));
        return list.stream().map(e -> {
            Map<String, Object> item = new HashMap<>();
            item.put("id", e.getId());
            item.put("name", e.getName());
            item.put("title", e.getTitle());
            item.put("deptId", e.getDeptId());
            item.put("deptName", deptNames.get(e.getDeptId()));
            item.put("regFee", feeForTitle(e.getTitle()));
            return item;
        }).toList();
    }

    public List<DoctorScheduleVO> available(Long deptId, LocalDate date) {
        List<Schedule> list = mapper.selectList(Wrappers.<Schedule>lambdaQuery()
                .eq(Schedule::getDeptId, deptId)
                .eq(Schedule::getWorkDate, date)
                .in(Schedule::getStatus, 1, 2)
                .orderByAsc(Schedule::getTimeSlot));
        if (list.isEmpty()) {
            return List.of();
        }
        Map<Long, Employee> doctors = doctorsOf(list);
        Map<Long, Department> depts = departmentsOf(list);
        Map<Long, List<Schedule>> grouped = list.stream().collect(Collectors.groupingBy(
                Schedule::getDoctorId, LinkedHashMap::new, Collectors.toList()));
        List<DoctorScheduleVO> result = new ArrayList<>();
        grouped.forEach((doctorId, slots) -> {
            Employee doctor = doctors.get(doctorId);
            if (!matchesDepartment(doctor, deptId)) {
                return;
            }
            Department dept = depts.get(slots.get(0).getDeptId());
            result.add(new DoctorScheduleVO(doctor.getId(), doctor.getName(), doctor.getTitle(),
                    doctor.getSpecialty(), dept == null ? null : dept.getId(),
                    dept == null ? null : dept.getDeptName(),
                    slots.stream().map(s -> new SlotVO(s.getId(), s.getTimeSlot(), s.getTotalNum(),
                            s.getRemainNum(), s.getRegFee(), s.getStatus())).toList()));
        });
        return result;
    }

    @Transactional
    public SlotInfo occupy(Long scheduleId) {
        for (int attempt = 0; attempt < 3; attempt++) {
            Schedule entity = mapper.selectById(scheduleId);
            if (entity == null) {
                throw new BizException(ErrorCode.NOT_FOUND, "号源不存在");
            }
            if (entity.getStatus() != 1 && entity.getStatus() != 2) {
                throw new BizException(ErrorCode.BIZ_ERROR, "该号源已停诊");
            }
            if (!matchesDepartment(employeeMapper.selectById(entity.getDoctorId()), entity.getDeptId())) {
                throw new BizException(ErrorCode.BIZ_ERROR, "该医生的科室已调整，请重新选择号源");
            }
            if (entity.getRemainNum() <= 0 || entity.getStatus() == 2) {
                throw new BizException(ErrorCode.BIZ_ERROR, "该号源已挂满");
            }
            LocalDate today = LocalDate.now();
            if (entity.getWorkDate().isBefore(today)) {
                throw new BizException(ErrorCode.BIZ_ERROR, "不能挂过去的号，请选择今天或之后的号源");
            }
            if (ScheduleSlots.started(entity.getTimeSlot(), entity.getWorkDate(), LocalDateTime.now())) {
                throw new BizException(ErrorCode.BIZ_ERROR, "该时段已经开始，请选择其他时段");
            }
            entity.setRemainNum(entity.getRemainNum() - 1);
            if (entity.getRemainNum() == 0) {
                entity.setStatus(2);
            }
            if (mapper.updateById(entity) > 0) {
                return new SlotInfo(entity.getId(), entity.getDoctorId(), entity.getDeptId(),
                        entity.getRegFee(), entity.getWorkDate(), entity.getTimeSlot());
            }
        }
        throw new BizException(ErrorCode.BIZ_ERROR, "号源紧张，请稍后重试");
    }

    private boolean matchesDepartment(Employee doctor, Long deptId) {
        return doctor != null && Objects.equals(doctor.getDeptId(), deptId);
    }

    @Transactional
    public void release(Long scheduleId) {
        for (int attempt = 0; attempt < 3; attempt++) {
            Schedule entity = mapper.selectById(scheduleId);
            if (entity == null || entity.getStatus() == 3) {
                return;
            }
            entity.setRemainNum(Math.min(entity.getRemainNum() + 1, entity.getTotalNum()));
            if (entity.getStatus() == 2 && entity.getRemainNum() > 0) {
                entity.setStatus(1);
            }
            if (mapper.updateById(entity) > 0) {
                return;
            }
        }
        throw new BizException(ErrorCode.BIZ_ERROR, "退号回补失败，请重试");
    }

    public long countByDoctorAndDate(Long doctorId, LocalDate date) {
        return mapper.selectCount(Wrappers.<Schedule>lambdaQuery()
                .eq(Schedule::getDoctorId, doctorId)
                .eq(Schedule::getWorkDate, date));
    }

    /**
     * 按全天 24 个整点时段补齐每位在职临床医生未来 14 个自然日缺失的号源。
     * 已存在的日期/时段不更新，保护管理员调整和既有挂号；今天已经结束的时段不再补建。
     */
    @Transactional
    public Map<String, Object> renewFutureSchedules() {
        LocalDate today = LocalDate.now();
        LocalDate end = today.plusDays(13);
        LocalDateTime now = LocalDateTime.now();
        List<Employee> doctors = employeeMapper.selectList(Wrappers.<Employee>lambdaQuery()
                .eq(Employee::getEmpType, 1)
                .eq(Employee::getStatus, 1)
                .orderByAsc(Employee::getId));
        int created = 0;
        int skipped = 0;
        for (Employee doctor : doctors) {
            List<Schedule> history = mapper.selectList(Wrappers.<Schedule>lambdaQuery()
                    .eq(Schedule::getDoctorId, doctor.getId())
                    .orderByDesc(Schedule::getId));
            Map<String, Schedule> templates = new LinkedHashMap<>();
            for (Schedule item : history) {
                if (StringUtils.hasText(item.getTimeSlot())) {
                    templates.putIfAbsent(item.getTimeSlot(), item);
                }
            }
            Schedule latest = history.isEmpty() ? null : history.get(0);
            boolean rotatingSeed = isRotatingSeedDoctor(doctor);
            Set<String> existing = new HashSet<>();
            for (Schedule item : mapper.selectList(Wrappers.<Schedule>lambdaQuery()
                    .eq(Schedule::getDoctorId, doctor.getId())
                    .between(Schedule::getWorkDate, today, end))) {
                existing.add(item.getWorkDate() + "|" + item.getTimeSlot());
            }
            for (LocalDate date = today; !date.isAfter(end); date = date.plusDays(1)) {
                for (String timeSlot : ScheduleSlots.allDaySlots()) {
                    if (ScheduleSlots.ended(timeSlot, date, now)) {
                        skipped++;
                        continue;
                    }
                    if (existing.contains(date + "|" + timeSlot)) {
                        skipped++;
                        continue;
                    }
                    Schedule template = rotatingSeed ? null : templates.get(timeSlot);
                    if (template == null && !rotatingSeed) {
                        template = latest;
                    }
                    Schedule entity = new Schedule();
                    entity.setDoctorId(doctor.getId());
                    entity.setDeptId(doctor.getDeptId());
                    entity.setWorkDate(date);
                    entity.setTimeSlot(timeSlot);
                    entity.setTotalNum(totalOf(template, doctor));
                    entity.setRemainNum(entity.getTotalNum());
                    entity.setRegFee(feeForTitle(doctor.getTitle()));
                    entity.setVersion(0);
                    entity.setStatus(1);
                    try {
                        mapper.insert(entity);
                        created++;
                    } catch (DuplicateKeyException concurrentInsert) {
                        skipped++;
                    }
                }
            }
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("created", created);
        result.put("skipped", skipped);
        result.put("startDate", today);
        result.put("endDate", end);
        return result;
    }

    private int totalOf(Schedule template, Employee doctor) {
        if (template != null && template.getTotalNum() != null && template.getTotalNum() > 0) {
            return template.getTotalNum();
        }
        return isSeniorTitle(doctor) ? SENIOR_TOTAL_NUM : DEFAULT_TOTAL_NUM;
    }

    private boolean isSeniorTitle(Employee doctor) {
        String title = doctor == null ? null : doctor.getTitle();
        return "主任医师".equals(title) || "副主任医师".equals(title);
    }

    /**
     * m23 扩展医生的种子规则是“每个日期恰好 1 个轮转时段”，号源数按职称固定，
     * 不沿用历史排班里可能被管理员改过的数值。
     */
    private boolean isRotatingSeedDoctor(Employee doctor) {
        return doctor != null && "m23".equals(doctor.getCreateBy());
    }

    private boolean exists(Long doctorId, LocalDate workDate, String timeSlot, Long excludeId) {
        var wrapper = Wrappers.<Schedule>lambdaQuery()
                .eq(Schedule::getDoctorId, doctorId)
                .eq(Schedule::getWorkDate, workDate)
                .eq(Schedule::getTimeSlot, timeSlot);
        if (excludeId != null) {
            wrapper.ne(Schedule::getId, excludeId);
        }
        return mapper.selectCount(wrapper) > 0;
    }

    private Schedule require(Long id) {
        Schedule entity = mapper.selectById(id);
        if (entity == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "排班不存在");
        }
        return entity;
    }

    private Employee requireDoctor(Long doctorId) {
        Employee doctor = doctorId == null ? null : employeeMapper.selectById(doctorId);
        if (doctor == null || doctor.getEmpType() != 1) {
            throw new BizException(ErrorCode.BIZ_ERROR, "医生不存在");
        }
        if (doctor.getStatus() != 1) {
            throw new BizException(ErrorCode.BIZ_ERROR, "该医生已停用");
        }
        return doctor;
    }

    private Department requireBookableDept(Long deptId) {
        Department dept = deptId == null ? null : departmentMapper.selectById(deptId);
        if (dept == null) {
            throw new BizException(ErrorCode.BIZ_ERROR, "医生尚未分配科室，无法排班");
        }
        if (dept.getCanReg() != 1) {
            throw new BizException(ErrorCode.BIZ_ERROR, "科室「" + dept.getDeptName() + "」不开放挂号");
        }
        return dept;
    }

    /**
     * 号源展示、挂号应收和收费单共用同一职称阶梯，避免“卡片 15 元、实收 8 元”。
     */
    public static BigDecimal feeForTitle(String title) {
        if ("主任医师".equals(title)) {
            return FEE_CHIEF;
        }
        if ("副主任医师".equals(title)) {
            return FEE_ASSOCIATE;
        }
        if ("主治医师".equals(title)) {
            return FEE_ATTENDING;
        }
        return FEE_RESIDENT;
    }

    private Map<Long, Employee> doctorsOf(List<Schedule> list) {
        List<Long> ids = list.stream().map(Schedule::getDoctorId).distinct().toList();
        if (ids.isEmpty()) {
            return Collections.emptyMap();
        }
        return employeeMapper.selectBatchIds(ids).stream()
                .collect(Collectors.toMap(Employee::getId, Function.identity()));
    }

    private Map<Long, Department> departmentsOf(List<Schedule> list) {
        List<Long> ids = list.stream().map(Schedule::getDeptId).distinct().toList();
        if (ids.isEmpty()) {
            return Collections.emptyMap();
        }
        return departmentMapper.selectBatchIds(ids).stream()
                .collect(Collectors.toMap(Department::getId, Function.identity()));
    }

    private ScheduleVO toVO(Schedule entity, Employee doctor, Department dept) {
        return new ScheduleVO(entity.getId(), entity.getDoctorId(),
                doctor == null ? null : doctor.getName(),
                doctor == null ? null : doctor.getTitle(),
                entity.getDeptId(), dept == null ? null : dept.getDeptName(),
                entity.getWorkDate(), entity.getTimeSlot(), entity.getTotalNum(),
                entity.getRemainNum(), entity.getRegFee(), entity.getStatus(), entity.getCreateTime());
    }
}
