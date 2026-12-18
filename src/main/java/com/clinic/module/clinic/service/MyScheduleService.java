package com.clinic.module.clinic.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.clinic.common.BizException;
import com.clinic.common.ErrorCode;
import com.clinic.module.basic.entity.Department;
import com.clinic.module.basic.entity.Employee;
import com.clinic.module.basic.entity.Patient;
import com.clinic.module.basic.mapper.DepartmentMapper;
import com.clinic.module.basic.mapper.EmployeeMapper;
import com.clinic.module.basic.mapper.PatientMapper;
import com.clinic.module.charge.entity.Charge;
import com.clinic.module.charge.mapper.ChargeMapper;
import com.clinic.module.clinic.dto.*;
import com.clinic.module.clinic.support.VisitStatuses;
import com.clinic.module.record.entity.MedicalRecord;
import com.clinic.module.record.mapper.MedicalRecordMapper;
import com.clinic.module.registration.entity.Registration;
import com.clinic.module.registration.mapper.RegistrationMapper;
import com.clinic.module.schedule.entity.Schedule;
import com.clinic.module.schedule.mapper.ScheduleMapper;
import com.clinic.security.LoginUser;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.Period;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class MyScheduleService {
    private final ScheduleMapper scheduleMapper;
    private final RegistrationMapper registrationMapper;
    private final PatientMapper patientMapper;
    private final EmployeeMapper employeeMapper;
    private final DepartmentMapper departmentMapper;
    private final ChargeMapper chargeMapper;
    private final MedicalRecordMapper recordMapper;

    public MyScheduleService(ScheduleMapper scheduleMapper, RegistrationMapper registrationMapper,
                             PatientMapper patientMapper, EmployeeMapper employeeMapper,
                             DepartmentMapper departmentMapper, ChargeMapper chargeMapper,
                             MedicalRecordMapper recordMapper) {
        this.scheduleMapper = scheduleMapper; this.registrationMapper = registrationMapper;
        this.patientMapper = patientMapper; this.employeeMapper = employeeMapper;
        this.departmentMapper = departmentMapper; this.chargeMapper = chargeMapper;
        this.recordMapper = recordMapper;
    }

    public List<ScheduleDaySummaryVO> summary(LocalDate startDate, LocalDate endDate,
                                               Long requestedDoctorId, LoginUser user) {
        LocalDate start = startDate == null ? LocalDate.now().with(java.time.DayOfWeek.MONDAY) : startDate;
        LocalDate end = endDate == null ? start.plusDays(6) : endDate;
        if (end.isBefore(start) || end.isAfter(start.plusDays(62))) {
            throw new BizException(ErrorCode.PARAM_ERROR, "日期范围不合法");
        }
        Long doctorId = resolveDoctor(requestedDoctorId, user);
        List<Schedule> schedules = schedules(doctorId, start, end);
        Map<LocalDate, List<Schedule>> byDate = schedules.stream()
                .collect(Collectors.groupingBy(Schedule::getWorkDate));
        Map<Long, LocalDate> dateBySchedule = schedules.stream()
                .collect(Collectors.toMap(Schedule::getId, Schedule::getWorkDate));
        Map<LocalDate, List<Registration>> regsByDate = registrationMapper.selectList(
                        Wrappers.<Registration>lambdaQuery()
                                .in(!schedules.isEmpty(), Registration::getScheduleId,
                                        schedules.stream().map(Schedule::getId).toList()))
                .stream().filter(r -> dateBySchedule.containsKey(r.getScheduleId()))
                .collect(Collectors.groupingBy(r -> dateBySchedule.get(r.getScheduleId())));
        List<ScheduleDaySummaryVO> result = new ArrayList<>();
        for (LocalDate date = start; !date.isAfter(end); date = date.plusDays(1)) {
            List<Schedule> daySchedules = byDate.getOrDefault(date, List.of());
            List<Registration> regs = regsByDate.getOrDefault(date, List.of());
            result.add(new ScheduleDaySummaryVO(date, regs.size(),
                    regs.stream().filter(r -> Objects.equals(r.getVisitStatus(), 1)).count(),
                    regs.stream().filter(r -> Objects.equals(r.getVisitStatus(), 4)).count(),
                    daySchedules.stream().mapToInt(s -> s.getRemainNum() == null ? 0 : s.getRemainNum()).sum(),
                    !daySchedules.isEmpty()));
        }
        return result;
    }

    public ScheduleDayVO day(LocalDate date, Long requestedDoctorId, LoginUser user) {
        LocalDate day = date == null ? LocalDate.now() : date;
        Long doctorId = resolveDoctor(requestedDoctorId, user);
        Long actorDoctorId = actorDoctorId(user);
        List<Schedule> schedules = schedules(doctorId, day, day);
        if (schedules.isEmpty()) {
            LocalDate next = nextScheduleDate(doctorId, day);
            return new ScheduleDayVO(day, 0, 0, 0, 0, false, next, List.of());
        }
        Map<Long, Schedule> scheduleMap = schedules.stream().collect(Collectors.toMap(Schedule::getId, Function.identity()));
        List<Registration> regs = registrationMapper.selectList(Wrappers.<Registration>lambdaQuery()
                        .in(Registration::getScheduleId, scheduleMap.keySet())
                        .orderByAsc(Registration::getRegTime).orderByAsc(Registration::getId));
        Map<Long, Patient> patients = regs.isEmpty() ? Map.of() : patientMapper.selectBatchIds(
                        regs.stream().map(Registration::getPatientId).distinct().toList())
                .stream().collect(Collectors.toMap(Patient::getId, Function.identity()));
        Map<Long, Department> depts = regs.isEmpty() ? Map.of() : departmentMapper.selectBatchIds(
                        regs.stream().map(Registration::getDeptId).distinct().toList())
                .stream().collect(Collectors.toMap(Department::getId, Function.identity()));
        Set<Long> paidRegIds = regs.isEmpty() ? Set.of() : chargeMapper.selectList(
                        Wrappers.<Charge>lambdaQuery().in(Charge::getRegId,
                                regs.stream().map(Registration::getId).toList()).eq(Charge::getPayStatus, 2))
                .stream().map(Charge::getRegId).collect(Collectors.toSet());
        Map<Long, SchedulePatientVO> details = new LinkedHashMap<>();
        for (Registration reg : regs) {
            Patient patient = patients.get(reg.getPatientId());
            Schedule schedule = scheduleMap.get(reg.getScheduleId());
            long historyCount = registrationMapper.selectCount(Wrappers.<Registration>lambdaQuery()
                    .eq(Registration::getPatientId, reg.getPatientId())
                    .eq(Registration::getVisitStatus, 4).ne(Registration::getId, reg.getId()));
            MedicalRecord last = recordMapper.selectOne(Wrappers.<MedicalRecord>lambdaQuery()
                    .eq(MedicalRecord::getPatientId, reg.getPatientId())
                    .isNotNull(MedicalRecord::getDiagnosis)
                    .orderByDesc(MedicalRecord::getCreateTime).last("LIMIT 1"));
            Integer age = patient == null || patient.getBirthday() == null ? null
                    : Period.between(patient.getBirthday(), day).getYears();
            Department dept = depts.get(reg.getDeptId());
            details.put(reg.getId(), new SchedulePatientVO(reg.getId(), reg.getRegNo(), reg.getPatientId(),
                    patient == null ? null : patient.getName(), patient == null ? null : patient.getGender(),
                    age, patient == null ? null : patient.getAllergyHistory(), reg.getSource(),
                    VisitStatuses.canonical(reg.getVisitStatus()), schedule == null ? null : schedule.getTimeSlot(),
                    dept == null ? null : dept.getDeptName(), reg.getRegFee(),
                    paidRegIds.contains(reg.getId()), historyCount,
                    last == null ? null : last.getDiagnosis(), reg.getRegTime(),
                    actorDoctorId != null && actorDoctorId.equals(reg.getDoctorId())));
        }
        Map<String, List<SchedulePatientVO>> grouped = regs.stream()
                .collect(Collectors.groupingBy(r -> Optional.ofNullable(scheduleMap.get(r.getScheduleId()))
                                .map(Schedule::getTimeSlot).orElse("时段待确认"),
                        TreeMap::new, Collectors.mapping(r -> details.get(r.getId()), Collectors.toList())));
        List<ScheduleGroupVO> groups = grouped.entrySet().stream()
                .map(e -> new ScheduleGroupVO(e.getKey(), e.getValue())).toList();
        return new ScheduleDayVO(day, regs.size(),
                regs.stream().filter(r -> Objects.equals(r.getVisitStatus(), 1)).count(),
                regs.stream().filter(r -> Objects.equals(r.getVisitStatus(), 4)).count(),
                schedules.stream().mapToInt(s -> s.getRemainNum() == null ? 0 : s.getRemainNum()).sum(),
                true, null, groups);
    }

    public List<Employee> doctors(LoginUser user) {
        if (!"admin".equals(user.getRoleCode())) throw new BizException(ErrorCode.FORBIDDEN, "仅管理员可查看医生列表");
        return employeeMapper.selectList(Wrappers.<Employee>lambdaQuery()
                .eq(Employee::getEmpType, 1).eq(Employee::getStatus, 1).orderByAsc(Employee::getId));
    }

    private Long resolveDoctor(Long requestedDoctorId, LoginUser user) {
        if ("admin".equals(user.getRoleCode())) return requestedDoctorId;
        Employee employee = employeeMapper.selectOne(Wrappers.<Employee>lambdaQuery()
                .eq(Employee::getUserId, user.getId()).eq(Employee::getEmpType, 1).last("LIMIT 1"));
        if (employee == null) throw new BizException(ErrorCode.FORBIDDEN, "当前账号未关联医生档案");
        return employee.getId();
    }

    private Long actorDoctorId(LoginUser user) {
        if (user == null) {
            return null;
        }
        Employee employee = employeeMapper.selectOne(Wrappers.<Employee>lambdaQuery()
                .eq(Employee::getUserId, user.getId())
                .eq(Employee::getEmpType, 1)
                .last("LIMIT 1"));
        return employee == null ? null : employee.getId();
    }

    private List<Schedule> schedules(Long doctorId, LocalDate start, LocalDate end) {
        var wrapper = Wrappers.<Schedule>lambdaQuery().ge(Schedule::getWorkDate, start)
                .le(Schedule::getWorkDate, end).orderByAsc(Schedule::getWorkDate)
                .orderByAsc(Schedule::getTimeSlot);
        if (doctorId != null) wrapper.eq(Schedule::getDoctorId, doctorId);
        return scheduleMapper.selectList(wrapper);
    }

    private LocalDate nextScheduleDate(Long doctorId, LocalDate after) {
        var wrapper = Wrappers.<Schedule>lambdaQuery().gt(Schedule::getWorkDate, after)
                .orderByAsc(Schedule::getWorkDate).last("LIMIT 1");
        if (doctorId != null) wrapper.eq(Schedule::getDoctorId, doctorId);
        Schedule next = scheduleMapper.selectOne(wrapper);
        return next == null ? null : next.getWorkDate();
    }
}
