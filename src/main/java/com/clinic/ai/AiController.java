package com.clinic.ai;

import com.clinic.common.BizException;
import com.clinic.common.ErrorCode;
import com.clinic.common.Result;
import com.clinic.module.patient.service.PatientAccessService;
import com.clinic.security.LoginUser;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.Map;

@RestController
@RequestMapping("/api/ai")
public class AiController {
    private final AiService service;
    private final PatientAccessService patientAccessService;
    private final ThreadPoolTaskExecutor aiExecutor;

    public AiController(AiService service, PatientAccessService patientAccessService,
                        @Qualifier("aiExecutor") ThreadPoolTaskExecutor aiExecutor) {
        this.service = service;
        this.patientAccessService = patientAccessService;
        this.aiExecutor = aiExecutor;
    }

    @GetMapping("/health")
    public Result<Map<String, Object>> health() {
        return Result.ok(service.health());
    }

    @PostMapping(value = "/chat")
    @PreAuthorize("hasAuthority('patient:self')")
    public SseEmitter chat(@Valid @RequestBody AiChatDTO dto,
                           @RequestParam(required = false) Long patientId,
                           @AuthenticationPrincipal LoginUser user) {
        service.requireConfigured();
        Long resolvedPatientId = patientAccessService.resolve(user, patientId);
        service.acquireRateLimit(user);
        SseEmitter emitter = new SseEmitter(0L);
        try {
            aiExecutor.execute(() -> service.streamChat(dto, user, resolvedPatientId, emitter));
        } catch (RuntimeException exception) {
            emitter.completeWithError(exception);
            throw new BizException(ErrorCode.BIZ_ERROR, "AI 助手当前繁忙，请稍后再试");
        }
        return emitter;
    }

    @GetMapping("/conversations")
    @PreAuthorize("hasAuthority('patient:self')")
    public Result<Map<String, Object>> conversations(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) Long patientId,
            @AuthenticationPrincipal LoginUser user) {
        Long resolvedPatientId = patientAccessService.resolve(user, patientId);
        return Result.ok(service.conversations(user, resolvedPatientId, page, size));
    }

    @GetMapping("/conversations/{id}/messages")
    @PreAuthorize("hasAuthority('patient:self')")
    public Result<Map<String, Object>> messages(@PathVariable Long id,
                                                @RequestParam(required = false) Long patientId,
                                                @AuthenticationPrincipal LoginUser user) {
        Long resolvedPatientId = patientAccessService.resolve(user, patientId);
        return Result.ok(service.messages(user, resolvedPatientId, id));
    }

    @DeleteMapping("/conversations/{id}")
    @PreAuthorize("hasAuthority('patient:self')")
    public Result<Void> delete(@PathVariable Long id,
                               @RequestParam(required = false) Long patientId,
                               @AuthenticationPrincipal LoginUser user) {
        Long resolvedPatientId = patientAccessService.resolve(user, patientId);
        service.deleteConversation(user, resolvedPatientId, id);
        return Result.ok();
    }
}
