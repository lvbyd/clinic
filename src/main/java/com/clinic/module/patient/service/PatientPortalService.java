package com.clinic.module.patient.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.clinic.common.BizException;
import com.clinic.common.ErrorCode;
import com.clinic.module.basic.entity.Department;
import com.clinic.module.basic.entity.Employee;
import com.clinic.module.basic.entity.Patient;
import com.clinic.module.basic.mapper.DepartmentMapper;
import com.clinic.module.basic.mapper.EmployeeMapper;
import com.clinic.module.basic.mapper.PatientMapper;
import com.clinic.module.charge.dto.CollectDTO;
import com.clinic.module.charge.entity.Charge;
import com.clinic.module.charge.mapper.ChargeMapper;
import com.clinic.module.charge.service.ChargeService;
import com.clinic.module.clinic.entity.Prescription;
import com.clinic.module.clinic.entity.PrescriptionItem;
import com.clinic.module.clinic.mapper.PrescriptionItemMapper;
import com.clinic.module.clinic.mapper.PrescriptionMapper;
import com.clinic.module.patient.dto.PatientChargeVO;
import com.clinic.module.patient.dto.PatientPrescriptionVO;
import com.clinic.module.patient.dto.PatientProfileDTO;
import com.clinic.module.patient.dto.PatientProfileVO;
import com.clinic.module.patient.dto.PatientRegistrationVO;
import com.clinic.module.patient.dto.PortalPayDTO;
import com.clinic.module.patient.dto.PortalPrescriptionItemVO;
import com.clinic.module.patient.dto.PortalSummaryVO;
import com.clinic.module.registration.dto.DeptOptionVO;
import com.clinic.module.registration.dto.RegistrationDTO;
import com.clinic.module.registration.dto.RegistrationVO;
import com.clinic.module.registration.entity.Registration;
import com.clinic.module.registration.mapper.RegistrationMapper;
import com.clinic.module.registration.service.RegistrationService;
import com.clinic.module.schedule.dto.DoctorScheduleVO;
import com.clinic.module.schedule.entity.Schedule;
import com.clinic.module.schedule.mapper.ScheduleMapper;
import com.clinic.module.schedule.service.ScheduleService;
import com.clinic.security.LoginUser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class PatientPortalService {

    private final PatientMapper patientMapper;
    private final RegistrationMapper registrationMapper;
    private final PrescriptionMapper presMapper;
    private final PrescriptionItemMapper itemMapper;
    private final ChargeMapper chargeMapper;
    private final DepartmentMapper departmentMapper;
    private final EmployeeMapper employeeMapper;
    private final ScheduleMapper scheduleMapper;
    private final ScheduleService scheduleService;
    private final RegistrationService registrationService;
    private final ChargeService chargeService;

    public PatientPortalService(PatientMapper patientMapper, RegistrationMapper registrationMapper,
                                PrescriptionMapper presMapper, PrescriptionItemMapper itemMapper,
                                ChargeMapper chargeMapper, DepartmentMapper departmentMapper,
                                EmployeeMapper employeeMapper, ScheduleMapper scheduleMapper,
                                ScheduleService scheduleService, RegistrationService registrationService,
                                ChargeService chargeService) {
        this.patientMapper = patientMapper;
        this.registrationMapper = registrationMapper;
        this.presMapper = presMapper;
        this.itemMapper = itemMapper;
        this.chargeMapper = chargeMapper;
        this.departmentMapper = departmentMapper;
        this.employeeMapper = employeeMapper;
        this.scheduleMapper = scheduleMapper;
        this.scheduleService = scheduleService;
        this.registrationService = registrationService;
        this.chargeService = chargeService;
    }

    public PatientProfileVO profile(LoginUser user) {
        Patient patient = currentPatient(user);
        return new PatientProfileVO(patient.getId(), patient.getName(), patient.getGender(),
                patient.getBirthday(), patient.getIdCard(), patient.getPhone(), patient.getAddress(),
                patient.getAllergyHistory(), user.getUsername());
    }

    @Transactional
    public void updateProfile(PatientProfileDTO dto, LoginUser user) {
        Patient patient = currentPatient(user);
        if (StringUtils.hasText(dto.phone())) {
            patient.setPhone(dto.phone());
        }
        patient.setAddress(dto.address());
        patient.setAllergyHistory(dto.allergyHistory());
        patientMapper.updateById(patient);
    }

    public PortalSummaryVO summary(LoginUser user) {
        Patient patient = currentPatient(user);
        long waiting = registrationMapper.selectCount(Wrappers.<Registration>lambdaQuery()
                .eq(Registration::getPatientId, patient.getId())
                .in(Registration::getVisitStatus, 1, 2));
        long completed = registrationMapper.selectCount(Wrappers.<Registration>lambdaQuery()
                .eq(Registration::getPatientId, patient.getId())
                .eq(Registration::getVisitStatus, 4));
        List<Prescription> pending = presMapper.selectList(Wrappers.<Prescription>lambdaQuery()
                .eq(Prescription::getPatientId, patient.getId())
                .eq(Prescription::getStatus, 1));
        BigDecimal amount = BigDecimal.ZERO;
        if (!pending.isEmpty()) {
            Map<Long, Registration> regs = registrationsOf(pending);
            for (Prescription pres : pending) {
                amount = amount.add(presAmountOf(pres, regs.get(pres.getRegId())));
            }
        }
        return new PortalSummaryVO(waiting, pending.size(), amount, completed);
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

    public List<DoctorScheduleVO> schedules(Long deptId, LocalDate date) {
        return scheduleService.available(deptId, date == null ? LocalDate.now() : date);
    }

    @Transactional
    public RegistrationVO createRegistration(Long scheduleId, LoginUser user) {
        Patient patient = currentPatient(user);
        return registrationService.create(new RegistrationDTO(patient.getId(), scheduleId, 2), user.getId());
    }

    public IPage<PatientRegistrationVO> registrations(long page, long size, Integer visitStatus,
                                                      LoginUser user) {
        Patient patient = currentPatient(user);
        var wrapper = Wrappers.<Registration>lambdaQuery()
                .eq(Registration::getPatientId, patient.getId());
        if (visitStatus != null) {
            wrapper.eq(Registration::getVisitStatus, visitStatus);
        }
        wrapper.orderByDesc(Registration::getId);

        IPage<Registration> result = registrationMapper.selectPage(new Page<>(page, size), wrapper);
        List<Registration> records = result.getRecords();
        if (records.isEmpty()) {
            return result.convert(r -> toRegistrationVO(r, null, null, null));
        }
        Map<Long, Employee> doctors = employeeMapper.selectBatchIds(
                        records.stream().map(Registration::getDoctorId).distinct().toList())
                .stream().collect(Collectors.toMap(Employee::getId, Function.identity()));
        Map<Long, Department> depts = departmentMapper.selectBatchIds(
                        records.stream().map(Registration::getDeptId).distinct().toList())
                .stream().collect(Collectors.toMap(Department::getId, Function.identity()));
        Map<Long, Schedule> schedules = scheduleMapper.selectBatchIds(
                        records.stream().map(Registration::getScheduleId).distinct().toList())
                .stream().collect(Collectors.toMap(Schedule::getId, Function.identity()));
        return result.convert(r -> toRegistrationVO(r, doctors.get(r.getDoctorId()),
                depts.get(r.getDeptId()), schedules.get(r.getScheduleId())));
    }

    @Transactional
    public void cancel(Long regId, String reason, LoginUser user) {
        Patient patient = currentPatient(user);
        Registration reg = registrationMapper.selectById(regId);
        if (reg == null || !patient.getId().equals(reg.getPatientId())) {
            throw new BizException(ErrorCode.FORBIDDEN, "该挂号不属于当前账号");
        }
        if (reg.getVisitStatus() != 1) {
            throw new BizException(ErrorCode.BIZ_ERROR, "只有待接诊的挂号可以退号");
        }
        registrationService.cancel(regId,
                StringUtils.hasText(reason) ? reason : "患者自助退号", user.getId());
    }

    public IPage<PatientPrescriptionVO> prescriptions(long page, long size, Integer status,
                                                      LoginUser user) {
        Patient patient = currentPatient(user);
        var wrapper = Wrappers.<Prescription>lambdaQuery()
                .eq(Prescription::getPatientId, patient.getId());
        if (status != null) {
            wrapper.eq(Prescription::getStatus, status);
        }
        wrapper.orderByDesc(Prescription::getId);

        IPage<Prescription> result = presMapper.selectPage(new Page<>(page, size), wrapper);
        Map<Long, PatientPrescriptionVO> mapped = toPrescriptionVOs(result.getRecords()).stream()
                .collect(Collectors.toMap(PatientPrescriptionVO::presId, Function.identity()));
        return result.convert(p -> mapped.get(p.getId()));
    }

    public List<PatientPrescriptionVO> pendingCharges(LoginUser user) {
        Patient patient = currentPatient(user);
        List<Prescription> list = presMapper.selectList(Wrappers.<Prescription>lambdaQuery()
                .eq(Prescription::getPatientId, patient.getId())
                .eq(Prescription::getStatus, 1)
                .orderByDesc(Prescription::getId));
        return toPrescriptionVOs(list);
    }

    @Transactional
    public Long pay(PortalPayDTO dto, LoginUser user) {
        Patient patient = currentPatient(user);
        Prescription pres = presMapper.selectById(dto.presId());
        if (pres == null || !patient.getId().equals(pres.getPatientId())) {
            throw new BizException(ErrorCode.FORBIDDEN, "处方不存在或不属于当前账号");
        }
        return chargeService.collectSelf(new CollectDTO(dto.presId(), dto.payType()), user);
    }

    public IPage<PatientChargeVO> charges(long page, long size, LoginUser user) {
        Patient patient = currentPatient(user);
        return chargeMapper.selectPage(new Page<>(page, size), Wrappers.<Charge>lambdaQuery()
                        .eq(Charge::getPatientId, patient.getId())
                        .orderByDesc(Charge::getId))
                .convert(c -> new PatientChargeVO(c.getId(), c.getChargeNo(), c.getAmount(),
                        c.getPayType(), c.getChannel(), c.getPayStatus(), c.getPayTime(),
                        c.getRefundTime(), c.getRefundReason()));
    }

    private Patient currentPatient(LoginUser user) {
        if (user == null || !"patient".equals(user.getRoleCode())) {
            throw new BizException(ErrorCode.FORBIDDEN, "仅患者账号可访问");
        }
        Patient patient = patientMapper.selectOne(Wrappers.<Patient>lambdaQuery()
                .eq(Patient::getUserId, user.getId())
                .last("LIMIT 1"));
        if (patient == null) {
            throw new BizException(ErrorCode.FORBIDDEN, "当前账号未关联患者档案");
        }
        return patient;
    }

    private Map<Long, Registration> registrationsOf(List<Prescription> list) {
        List<Long> ids = list.stream().map(Prescription::getRegId).distinct().toList();
        if (ids.isEmpty()) {
            return Collections.emptyMap();
        }
        return registrationMapper.selectBatchIds(ids).stream()
                .collect(Collectors.toMap(Registration::getId, Function.identity()));
    }

    private BigDecimal presAmountOf(Prescription pres, Registration reg) {
        BigDecimal presAmount = pres.getTotalAmount() == null ? BigDecimal.ZERO : pres.getTotalAmount();
        BigDecimal regFee = reg == null || reg.getRegFee() == null ? BigDecimal.ZERO : reg.getRegFee();
        return presAmount.add(regFee);
    }

    private List<PatientPrescriptionVO> toPrescriptionVOs(List<Prescription> list) {
        if (list.isEmpty()) {
            return List.of();
        }
        List<Long> presIds = list.stream().map(Prescription::getId).toList();
        Map<Long, List<PrescriptionItem>> items = itemMapper.selectList(
                        Wrappers.<PrescriptionItem>lambdaQuery().in(PrescriptionItem::getPresId, presIds))
                .stream().collect(Collectors.groupingBy(PrescriptionItem::getPresId,
                        LinkedHashMap::new, Collectors.toList()));
        Map<Long, Registration> regs = registrationsOf(list);
        List<PatientPrescriptionVO> result = new ArrayList<>();
        for (Prescription pres : list) {
            Registration reg = regs.get(pres.getRegId());
            BigDecimal presAmount = pres.getTotalAmount() == null
                    ? BigDecimal.ZERO : pres.getTotalAmount();
            BigDecimal regFee = reg == null || reg.getRegFee() == null
                    ? BigDecimal.ZERO : reg.getRegFee();
            List<PortalPrescriptionItemVO> itemVOs = items.getOrDefault(pres.getId(), List.of())
                    .stream()
                    .map(i -> new PortalPrescriptionItemVO(i.getMedicineName(), i.getSpec(),
                            i.getQuantity(), i.getUnitPrice(), i.getDosage(), i.getFrequency(),
                            i.getDays(), i.getSubtotal()))
                    .toList();
            result.add(new PatientPrescriptionVO(pres.getId(), pres.getPresNo(), pres.getRegId(),
                    pres.getDiagnosis(), pres.getAdvice(), regFee, presAmount,
                    regFee.add(presAmount), pres.getStatus(), pres.getCreateTime(), itemVOs));
        }
        return result;
    }

    private PatientRegistrationVO toRegistrationVO(Registration reg, Employee doctor,
                                                   Department dept, Schedule schedule) {
        return new PatientRegistrationVO(reg.getId(), reg.getRegNo(),
                dept == null ? null : dept.getDeptName(),
                doctor == null ? null : doctor.getName(),
                schedule == null ? null : schedule.getWorkDate(),
                schedule == null ? null : schedule.getTimeSlot(),
                reg.getRegFee(), reg.getVisitStatus(), reg.getRegTime());
    }
}
