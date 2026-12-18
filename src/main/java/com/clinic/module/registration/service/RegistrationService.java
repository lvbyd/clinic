package com.clinic.module.registration.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.clinic.common.BizException;
import com.clinic.common.ErrorCode;
import com.clinic.module.basic.dto.PatientDTO;
import com.clinic.module.basic.entity.Department;
import com.clinic.module.basic.entity.Employee;
import com.clinic.module.basic.entity.Patient;
import com.clinic.module.basic.mapper.DepartmentMapper;
import com.clinic.module.basic.mapper.EmployeeMapper;
import com.clinic.module.basic.mapper.PatientMapper;
import com.clinic.module.basic.service.PatientService;
import com.clinic.module.registration.dto.DeptOptionVO;
import com.clinic.module.registration.dto.PatientBriefVO;
import com.clinic.module.registration.dto.RegistrationDTO;
import com.clinic.module.registration.dto.RegistrationVO;
import com.clinic.module.registration.entity.Registration;
import com.clinic.module.registration.mapper.RegistrationMapper;
import com.clinic.module.schedule.dto.DoctorScheduleVO;
import com.clinic.module.schedule.dto.SlotInfo;
import com.clinic.module.schedule.entity.Schedule;
import com.clinic.module.schedule.mapper.ScheduleMapper;
import com.clinic.module.schedule.service.ScheduleService;
import com.clinic.module.charge.service.ChargeService;
import com.clinic.module.clinic.support.VisitStatuses;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class RegistrationService {

    private static final DateTimeFormatter NO_FORMAT = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    private final RegistrationMapper mapper;
    private final PatientMapper patientMapper;
    private final EmployeeMapper employeeMapper;
    private final DepartmentMapper departmentMapper;
    private final ScheduleMapper scheduleMapper;
    private final ScheduleService scheduleService;
    private final PatientService patientService;
    private final ChargeService chargeService;

    public RegistrationService(RegistrationMapper mapper, PatientMapper patientMapper,
                               EmployeeMapper employeeMapper, DepartmentMapper departmentMapper,
                               ScheduleMapper scheduleMapper, ScheduleService scheduleService,
                               PatientService patientService, ChargeService chargeService) {
        this.mapper = mapper;
        this.patientMapper = patientMapper;
        this.employeeMapper = employeeMapper;
        this.departmentMapper = departmentMapper;
        this.scheduleMapper = scheduleMapper;
        this.scheduleService = scheduleService;
        this.patientService = patientService;
        this.chargeService = chargeService;
    }

    public IPage<RegistrationVO> page(long page, long size, String keyword, Integer visitStatus, LocalDate date) {
        var wrapper = Wrappers.<Registration>lambdaQuery();
        if (visitStatus != null) {
            wrapper.eq(Registration::getVisitStatus, visitStatus);
        }
        if (date != null) {
            LocalDateTime start = date.atStartOfDay();
            wrapper.ge(Registration::getRegTime, start).lt(Registration::getRegTime, start.plusDays(1));
        }
        if (StringUtils.hasText(keyword)) {
            List<Long> patientIds = patientMapper.selectList(Wrappers.<Patient>lambdaQuery()
                            .like(Patient::getName, keyword)
                            .or().like(Patient::getPhone, keyword)
                            .or().like(Patient::getIdCard, keyword))
                    .stream().map(Patient::getId).toList();
            wrapper.and(q -> {
                q.like(Registration::getRegNo, keyword);
                if (!patientIds.isEmpty()) {
                    q.or().in(Registration::getPatientId, patientIds);
                }
            });
        }
        wrapper.orderByDesc(Registration::getRegTime).orderByDesc(Registration::getId);

        IPage<Registration> result = mapper.selectPage(new Page<>(page, size), wrapper);
        List<Registration> records = result.getRecords();
        if (records.isEmpty()) {
            return result.convert(e -> toVO(e, null, null, null, null));
        }
        Map<Long, Patient> patients = patientMapper.selectBatchIds(
                        records.stream().map(Registration::getPatientId).distinct().toList())
                .stream().collect(Collectors.toMap(Patient::getId, Function.identity()));
        Map<Long, Employee> doctors = employeeMapper.selectBatchIds(
                        records.stream().map(Registration::getDoctorId).distinct().toList())
                .stream().collect(Collectors.toMap(Employee::getId, Function.identity()));
        Map<Long, Department> depts = departmentMapper.selectBatchIds(
                        records.stream().map(Registration::getDeptId).distinct().toList())
                .stream().collect(Collectors.toMap(Department::getId, Function.identity()));
        Map<Long, Schedule> schedules = scheduleMapper.selectBatchIds(
                        records.stream().map(Registration::getScheduleId).distinct().toList())
                .stream().collect(Collectors.toMap(Schedule::getId, Function.identity()));
        return result.convert(e -> toVO(e, patients.get(e.getPatientId()),
                doctors.get(e.getDoctorId()), depts.get(e.getDeptId()),
                schedules.get(e.getScheduleId())));
    }

    public RegistrationVO get(Long id) {
        Registration entity = require(id);
        return toVO(entity, patientMapper.selectById(entity.getPatientId()),
                employeeMapper.selectById(entity.getDoctorId()),
                departmentMapper.selectById(entity.getDeptId()),
                scheduleMapper.selectById(entity.getScheduleId()));
    }

    @Transactional
    public RegistrationVO create(RegistrationDTO dto, Long operatorId) {
        Patient patient = patientMapper.selectById(dto.patientId());
        if (patient == null) {
            throw new BizException(ErrorCode.BIZ_ERROR, "患者不存在");
        }
        long duplicated = mapper.selectCount(Wrappers.<Registration>lambdaQuery()
                .eq(Registration::getPatientId, dto.patientId())
                .eq(Registration::getScheduleId, dto.scheduleId())
                .eq(Registration::getActiveFlag, 1));
        if (duplicated > 0) {
            throw new BizException(ErrorCode.BIZ_ERROR, "该患者本次号源已挂号，请勿重复挂号");
        }

        SlotInfo slot = scheduleService.occupy(dto.scheduleId());
        Registration entity = new Registration();
        entity.setRegNo(nextRegNo());
        entity.setPatientId(patient.getId());
        entity.setDoctorId(slot.doctorId());
        entity.setDeptId(slot.deptId());
        entity.setScheduleId(slot.scheduleId());
        entity.setRegFee(slot.regFee());
        entity.setSource(dto.source() == null ? 1 : dto.source());
        entity.setVisitStatus(1);
        entity.setActiveFlag(1);
        entity.setRegTime(LocalDateTime.now());
        entity.setOperatorId(operatorId);
        mapper.insert(entity);
        chargeService.createRegistrationCharge(entity);
        return toVO(entity, patient, employeeMapper.selectById(slot.doctorId()),
                departmentMapper.selectById(slot.deptId()), scheduleMapper.selectById(slot.scheduleId()));
    }

    @Transactional
    public void cancel(Long id, String reason, Long operatorId) {
        Registration entity = require(id);
        if (entity.getVisitStatus() != 1) {
            throw new BizException(ErrorCode.BIZ_ERROR, "只有待接诊的挂号可以退号");
        }
        var update = Wrappers.<Registration>lambdaUpdate()
                .eq(Registration::getId, id)
                .eq(Registration::getVisitStatus, 1)
                .set(Registration::getVisitStatus, 5)
                .set(Registration::getActiveFlag, null)
                .set(Registration::getCancelTime, LocalDateTime.now())
                .set(Registration::getCancelReason, reason)
                .set(Registration::getOperatorId, operatorId);
        if (mapper.update(null, update) == 0) {
            throw new BizException(ErrorCode.BIZ_ERROR, "退号失败，请刷新后重试");
        }
        scheduleService.release(entity.getScheduleId());
        chargeService.cancelRegistrationCharge(id, reason, operatorId);
    }

    public List<PatientBriefVO> searchPatients(String keyword) {
        if (!StringUtils.hasText(keyword)) {
            return List.of();
        }
        return patientMapper.selectList(Wrappers.<Patient>lambdaQuery()
                        .like(Patient::getName, keyword)
                        .or().like(Patient::getPhone, keyword)
                        .or().like(Patient::getIdCard, keyword)
                        .orderByDesc(Patient::getId)
                        .last("LIMIT 10"))
                .stream()
                .map(p -> new PatientBriefVO(p.getId(), p.getName(), p.getGender(), p.getBirthday(),
                        p.getIdCard(), p.getPhone(), p.getAllergyHistory()))
                .toList();
    }

    public Long createPatient(PatientDTO dto) {
        return patientService.create(dto);
    }

    public List<DeptOptionVO> departments() {
        return departmentMapper.selectList(Wrappers.<Department>lambdaQuery()
                        .eq(Department::getCanReg, 1)
                        .eq(Department::getStatus, 1)
                        .orderByAsc(Department::getSortNo))
                .stream()
                .map(d -> new DeptOptionVO(d.getId(), d.getDeptName(), d.getLocation()))
                .toList();
    }

    public List<DoctorScheduleVO> available(Long deptId, LocalDate date) {
        return scheduleService.available(deptId, date);
    }

    public Map<String, Object> todaySummary() {
        LocalDateTime start = LocalDate.now().atStartOfDay();
        LocalDateTime end = start.plusDays(1);
        long total = mapper.selectCount(Wrappers.<Registration>lambdaQuery()
                .ge(Registration::getRegTime, start)
                .lt(Registration::getRegTime, end)
                .notIn(Registration::getVisitStatus, 5, 6));
        long waiting = mapper.selectCount(Wrappers.<Registration>lambdaQuery()
                .ge(Registration::getRegTime, start)
                .lt(Registration::getRegTime, end)
                .eq(Registration::getVisitStatus, 1));
        long cancelled = mapper.selectCount(Wrappers.<Registration>lambdaQuery()
                .ge(Registration::getRegTime, start)
                .lt(Registration::getRegTime, end)
                .eq(Registration::getVisitStatus, 5));
        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("total", total);
        summary.put("waiting", waiting);
        summary.put("cancelled", cancelled);
        return summary;
    }

    private Registration require(Long id) {
        Registration entity = mapper.selectById(id);
        if (entity == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "挂号记录不存在");
        }
        return entity;
    }

    private String nextRegNo() {
        return "R" + LocalDateTime.now().format(NO_FORMAT)
                + String.format("%03d", ThreadLocalRandom.current().nextInt(1000));
    }

    private RegistrationVO toVO(Registration entity, Patient patient, Employee doctor,
                                Department dept, Schedule schedule) {
        return new RegistrationVO(entity.getId(), entity.getRegNo(), entity.getPatientId(),
                patient == null ? null : patient.getName(),
                patient == null ? null : patient.getGender(),
                patient == null ? null : patient.getPhone(),
                patient == null ? null : patient.getIdCard(),
                patient == null ? null : patient.getAllergyHistory(),
                entity.getDoctorId(), doctor == null ? null : doctor.getName(),
                entity.getDeptId(), dept == null ? null : dept.getDeptName(),
                entity.getScheduleId(), schedule == null ? null : schedule.getWorkDate(),
                schedule == null ? null : schedule.getTimeSlot(), entity.getRegFee(),
                entity.getSource(), VisitStatuses.canonical(entity.getVisitStatus()), entity.getRegTime(),
                entity.getCancelTime(), entity.getCancelReason(),
                entity.getFollowUpOfRegId(), entity.getFollowUpReason(), entity.getCompletedTime());
    }
}
