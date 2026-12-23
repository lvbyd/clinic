package com.clinic.module.patient.controller;

import com.clinic.common.Result;
import com.clinic.module.patient.dto.NotificationUnreadSummaryVO;
import com.clinic.module.patient.service.PatientExperienceService;
import com.clinic.security.LoginUser;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/patient")
@PreAuthorize("hasAuthority('patient:self')")
public class PatientExperienceController {
    private final PatientExperienceService service;

    public PatientExperienceController(PatientExperienceService service) {
        this.service = service;
    }

    @GetMapping("/family")
    public Result<List<Map<String, Object>>> family(@AuthenticationPrincipal LoginUser user) {
        return Result.ok(service.family(user));
    }

    @PostMapping("/family")
    public Result<Long> addFamily(@RequestBody Map<String, Object> dto,
                                  @AuthenticationPrincipal LoginUser user) {
        return Result.ok(service.addFamily(dto, user));
    }

    @PutMapping("/family/{id}/default")
    public Result<Void> defaultFamily(@PathVariable Long id, @AuthenticationPrincipal LoginUser user) {
        service.defaultFamily(id, user);
        return Result.ok();
    }

    @PutMapping("/family/{id}/identity")
    public Result<Void> supplementIdentity(@PathVariable Long id, @RequestBody Map<String, String> dto,
                                           @AuthenticationPrincipal LoginUser user) {
        service.supplementIdentity(id, dto.get("idCard"), user);
        return Result.ok();
    }

    @DeleteMapping("/family/{id}")
    public Result<Void> removeFamily(@PathVariable Long id, @AuthenticationPrincipal LoginUser user) {
        service.removeFamily(id, user);
        return Result.ok();
    }

    @PostMapping("/registrations/{id}/checkin")
    public Result<Map<String, Object>> checkin(@PathVariable Long id,
                                                @AuthenticationPrincipal LoginUser user) {
        return Result.ok(service.checkin(id, user));
    }

    @GetMapping("/registrations/{id}/queue")
    public Result<Map<String, Object>> queue(@PathVariable Long id,
                                              @AuthenticationPrincipal LoginUser user) {
        return Result.ok(service.queue(id, user));
    }

    @GetMapping("/notifications")
    public Result<Map<String, Object>> notifications(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) Boolean unread,
            @RequestParam(required = false) String category,
            @AuthenticationPrincipal LoginUser user) {
        return Result.ok(service.notifications(user, page, size, unread, category));
    }

    @GetMapping("/notifications/summary")
    public Result<NotificationUnreadSummaryVO> notificationSummary(@AuthenticationPrincipal LoginUser user) {
        return Result.ok(service.notificationSummary(user));
    }

    @GetMapping("/notifications/unread-count")
    public Result<Long> unread(@AuthenticationPrincipal LoginUser user) {
        return Result.ok(service.unread(user));
    }

    @PutMapping("/notifications/{id}/read")
    public Result<NotificationUnreadSummaryVO> read(@PathVariable Long id,
                                                    @AuthenticationPrincipal LoginUser user) {
        return Result.ok(service.read(id, user));
    }

    @PutMapping("/notifications/read-all")
    public Result<NotificationUnreadSummaryVO> readAll(@AuthenticationPrincipal LoginUser user) {
        return Result.ok(service.readAll(user));
    }

    @GetMapping("/favorites")
    public Result<List<Map<String, Object>>> favorites(@AuthenticationPrincipal LoginUser user) {
        return Result.ok(service.favorites(user));
    }

    @PostMapping("/favorites/{doctorId}")
    public Result<Void> favorite(@PathVariable Long doctorId, @AuthenticationPrincipal LoginUser user) {
        service.favorite(doctorId, user);
        return Result.ok();
    }

    @DeleteMapping("/favorites/{doctorId}")
    public Result<Void> unfavorite(@PathVariable Long doctorId, @AuthenticationPrincipal LoginUser user) {
        service.unfavorite(doctorId, user);
        return Result.ok();
    }

    @GetMapping("/exam-orders/{id}/slots")
    public Result<List<Map<String, Object>>> slots(
            @PathVariable Long id,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @AuthenticationPrincipal LoginUser user) {
        return Result.ok(service.slots(id, date, user));
    }

    @PostMapping("/exam-orders/{id}/appoint")
    public Result<Void> appoint(@PathVariable Long id, @RequestBody Map<String, Object> dto,
                                @AuthenticationPrincipal LoginUser user) {
        service.appoint(id, dto, user, false);
        return Result.ok();
    }

    @PostMapping("/exam-orders/{id}/reschedule")
    public Result<Void> reschedule(@PathVariable Long id, @RequestBody Map<String, Object> dto,
                                   @AuthenticationPrincipal LoginUser user) {
        service.appoint(id, dto, user, true);
        return Result.ok();
    }

    @GetMapping("/charges/{id}/invoice")
    public Result<Map<String, Object>> invoice(@PathVariable Long id,
                                                @AuthenticationPrincipal LoginUser user) {
        return Result.ok(service.invoice(id, user));
    }

    @PostMapping("/evaluations")
    public Result<Long> evaluate(@RequestBody Map<String, Object> dto,
                                 @AuthenticationPrincipal LoginUser user) {
        return Result.ok(service.evaluate(dto, user));
    }

    @GetMapping("/triage/options")
    public Result<Map<String, Object>> triageOptions() {
        return Result.ok(service.triageOptions());
    }

    @PostMapping("/triage")
    public Result<Map<String, Object>> triage(@RequestBody Map<String, Object> dto) {
        return Result.ok(service.triage(dto));
    }

    @GetMapping("/self-exam/items")
    public Result<List<Map<String, Object>>> selfExamItems() {
        return Result.ok(service.selfExamItems());
    }

    @PostMapping("/self-exam/orders")
    public Result<Long> selfExamOrder(@RequestBody Map<String, Object> dto,
                                      @AuthenticationPrincipal LoginUser user) {
        return Result.ok(service.selfExamOrder(dto, user));
    }

    @GetMapping("/consultations/doctors")
    public Result<List<Map<String, Object>>> consultationDoctors(@AuthenticationPrincipal LoginUser user) {
        return Result.ok(service.consultationDoctors(user));
    }

    @PostMapping("/consultations")
    public Result<Long> startConsultation(@RequestBody Map<String, Object> dto,
                                          @AuthenticationPrincipal LoginUser user) {
        return Result.ok(service.startConsultation(dto, user));
    }

    @GetMapping("/consultations")
    public Result<List<Map<String, Object>>> consultations(@AuthenticationPrincipal LoginUser user) {
        return Result.ok(service.patientConsultations(user));
    }

    @GetMapping("/consultations/{id}/messages")
    public Result<Map<String, Object>> consultationMessages(@PathVariable Long id,
                                                             @AuthenticationPrincipal LoginUser user) {
        return Result.ok(service.consultationMessages(id, user, false));
    }

    @PostMapping("/consultations/{id}/messages")
    public Result<Void> consultationMessage(@PathVariable Long id, @RequestBody Map<String, Object> dto,
                                             @AuthenticationPrincipal LoginUser user) {
        service.patientMessage(id, dto, user);
        return Result.ok();
    }

    @GetMapping("/health-archive")
    public Result<List<Map<String, Object>>> archive(@AuthenticationPrincipal LoginUser user) {
        return Result.ok(service.archive(user));
    }

    @GetMapping("/health-records")
    public Result<List<Map<String, Object>>> healthRecords(@RequestParam(required = false) String type,
                                                            @AuthenticationPrincipal LoginUser user) {
        return Result.ok(service.healthRecords(user, type));
    }

    @PostMapping("/health-records")
    public Result<Long> addHealthRecord(@RequestBody Map<String, Object> dto,
                                        @AuthenticationPrincipal LoginUser user) {
        return Result.ok(service.addHealthRecord(dto, user));
    }

    @GetMapping("/medication-reminders")
    public Result<List<Map<String, Object>>> reminders(@AuthenticationPrincipal LoginUser user) {
        return Result.ok(service.reminders(user));
    }

    @PostMapping("/medication-reminders")
    public Result<Long> saveReminder(@RequestBody Map<String, Object> dto,
                                     @AuthenticationPrincipal LoginUser user) {
        return Result.ok(service.saveReminder(dto, user));
    }

    @GetMapping("/articles")
    public Result<List<Map<String, Object>>> articles() {
        return Result.ok(service.articles());
    }

    @GetMapping("/articles/{id}")
    public Result<Map<String, Object>> article(@PathVariable Long id) {
        return Result.ok(service.article(id));
    }

    @GetMapping("/exam-reports/{itemCode}/trend")
    public Result<Map<String, Object>> examTrend(@PathVariable String itemCode,
                                                 @AuthenticationPrincipal LoginUser user) {
        return Result.ok(service.examTrend(itemCode, user));
    }
}
