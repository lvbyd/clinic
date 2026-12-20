package com.clinic.module.clinic.controller;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.clinic.common.Result;
import com.clinic.module.clinic.dto.ArrangeFollowUpDTO;
import com.clinic.module.clinic.dto.FollowUpOptionsVO;
import com.clinic.module.clinic.dto.FollowUpResultVO;
import com.clinic.module.clinic.dto.MedicineOptionVO;
import com.clinic.module.clinic.dto.PrescriptionDTO;
import com.clinic.module.clinic.dto.PrescriptionVO;
import com.clinic.module.clinic.dto.QueueVO;
import com.clinic.module.clinic.dto.ReportReminderVO;
import com.clinic.module.clinic.dto.VisitVO;
import com.clinic.module.clinic.service.ClinicService;
import com.clinic.module.clinic.service.ClinicQueueService;
import com.clinic.module.clinic.service.FollowUpService;
import com.clinic.module.clinic.service.MyScheduleService;
import com.clinic.module.clinic.service.ReportReminderService;
import com.clinic.module.clinic.dto.ScheduleDaySummaryVO;
import com.clinic.module.clinic.dto.ScheduleDayVO;
import com.clinic.security.LoginUser;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/clinic")
public class ClinicController {

    private final ClinicService service;
    private final MyScheduleService scheduleService;
    private final FollowUpService followUpService;
    private final ReportReminderService reportReminderService;
    private final ClinicQueueService queueService;

    public ClinicController(ClinicService service, MyScheduleService scheduleService,
                            FollowUpService followUpService, ReportReminderService reportReminderService,
                            ClinicQueueService queueService) {
        this.service = service;
        this.scheduleService = scheduleService;
        this.followUpService = followUpService;
        this.reportReminderService = reportReminderService;
        this.queueService = queueService;
    }

    @GetMapping("/queue")
    @PreAuthorize("hasAuthority('clinic:view')")
    public Result<IPage<QueueVO>> queue(@RequestParam(defaultValue = "1") long page,
                                        @RequestParam(defaultValue = "10") long size,
                                        @RequestParam(required = false) Integer visitStatus,
                                        @RequestParam(required = false) String keyword,
                                        @RequestParam(required = false) Long deptId,
                                        @RequestParam(required = false) String tab,
                                        @RequestParam(required = false)
                                        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                                        @AuthenticationPrincipal LoginUser user) {
        if (user != null && "doctor".equals(user.getRoleCode())) {
            return Result.ok(queueService.page(page, size, tab, keyword, deptId, user));
        }
        return Result.ok(service.queue(page, size, visitStatus, deptId, date, user));
    }

    @GetMapping("/queue-summary")
    @PreAuthorize("hasAuthority('clinic:view')")
    public Result<Map<String, Long>> queueSummary(@RequestParam(required = false) String keyword,
                                                  @RequestParam(required = false) Long deptId,
                                                  @AuthenticationPrincipal LoginUser user) {
        return Result.ok(queueService.summary(keyword, deptId, user));
    }

    @GetMapping("/visit/{regId}")
    @PreAuthorize("hasAuthority('clinic:view')")
    public Result<VisitVO> visit(@PathVariable Long regId, @AuthenticationPrincipal LoginUser user) {
        return Result.ok(service.visit(regId, user));
    }

    @PostMapping("/visit/{regId}/start")
    @PreAuthorize("hasAuthority('clinic:prescribe')")
    public Result<Void> start(@PathVariable Long regId, @AuthenticationPrincipal LoginUser user) {
        service.start(regId, user);
        return Result.ok();
    }

    @PostMapping("/visit/{regId}/supplement-start")
    @PreAuthorize("hasAuthority('clinic:prescribe')")
    public Result<Void> supplementStart(@PathVariable Long regId,
                                        @AuthenticationPrincipal LoginUser user) {
        service.supplementStart(regId, user);
        return Result.ok();
    }

    @GetMapping("/visit/{regId}/follow-up-options")
    @PreAuthorize("hasAuthority('clinic:prescribe')")
    public Result<FollowUpOptionsVO> followUpOptions(@PathVariable Long regId,
                                                     @AuthenticationPrincipal LoginUser user) {
        return Result.ok(followUpService.options(regId, user));
    }

    @PostMapping("/visit/{regId}/follow-up")
    @PreAuthorize("hasAuthority('clinic:prescribe')")
    public Result<FollowUpResultVO> arrangeFollowUp(@PathVariable Long regId,
                                                    @Valid @RequestBody ArrangeFollowUpDTO dto,
                                                    @AuthenticationPrincipal LoginUser user) {
        return Result.ok(followUpService.arrange(regId, dto, user));
    }

    @GetMapping("/report-reminders")
    @PreAuthorize("hasAuthority('clinic:view')")
    public Result<List<ReportReminderVO>> reportReminders(@AuthenticationPrincipal LoginUser user) {
        return Result.ok(reportReminderService.list(user));
    }

    @PostMapping("/prescription")
    @PreAuthorize("hasAuthority('clinic:prescribe')")
    public Result<Long> prescribe(@Valid @RequestBody PrescriptionDTO dto,
                                  @AuthenticationPrincipal LoginUser user) {
        return Result.ok(service.prescribe(dto, user));
    }

    @GetMapping("/prescription/page")
    @PreAuthorize("hasAuthority('clinic:view')")
    public Result<IPage<PrescriptionVO>> page(@RequestParam(defaultValue = "1") long page,
                                              @RequestParam(defaultValue = "10") long size,
                                              @RequestParam(required = false) Integer status,
                                              @RequestParam(required = false)
                                              @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                                              @AuthenticationPrincipal LoginUser user) {
        return Result.ok(service.page(page, size, status, date, user));
    }

    @GetMapping("/prescription/{id}")
    @PreAuthorize("hasAnyAuthority('clinic:view','record:view','patient:self')")
    public Result<PrescriptionVO> prescription(@PathVariable Long id,
                                               @AuthenticationPrincipal LoginUser user) {
        return Result.ok(service.prescription(id, user));
    }

    @GetMapping("/medicines")
    @PreAuthorize("hasAuthority('clinic:prescribe')")
    public Result<List<MedicineOptionVO>> medicines(@RequestParam(required = false) String keyword) {
        return Result.ok(service.medicines(keyword));
    }

    @GetMapping("/my-schedule/summary")
    @PreAuthorize("hasAuthority('clinic:view')")
    public Result<List<ScheduleDaySummaryVO>> scheduleSummary(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(required = false) Long doctorId,
            @AuthenticationPrincipal LoginUser user) {
        return Result.ok(scheduleService.summary(startDate, endDate, doctorId, user));
    }

    @GetMapping("/my-schedule/day")
    @PreAuthorize("hasAuthority('clinic:view')")
    public Result<ScheduleDayVO> scheduleDay(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(required = false) Long doctorId,
            @AuthenticationPrincipal LoginUser user) {
        return Result.ok(scheduleService.day(date, doctorId, user));
    }

    @GetMapping("/my-schedule/doctors")
    @PreAuthorize("hasAuthority('clinic:view')")
    public Result<List<com.clinic.module.basic.entity.Employee>> scheduleDoctors(
            @AuthenticationPrincipal LoginUser user) {
        return Result.ok(scheduleService.doctors(user));
    }
}
