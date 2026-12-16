package com.clinic.module.patient.support;

import com.clinic.module.patient.service.PatientAccessService;
import com.clinic.security.LoginUser;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

@Component
public class PatientSelectionInterceptor implements HandlerInterceptor {
    private final PatientAccessService accessService;

    public PatientSelectionInterceptor(PatientAccessService accessService) {
        this.accessService = accessService;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        PatientContext.clear();
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        Object principal = authentication == null ? null : authentication.getPrincipal();
        if (!(principal instanceof LoginUser user) || !"patient".equals(user.getRoleCode())) {
            return true;
        }
        String raw = request.getParameter("patientId");
        Long requested = null;
        if (raw != null && !raw.isBlank()) {
            try {
                requested = Long.valueOf(raw);
            } catch (NumberFormatException ex) {
                throw new IllegalArgumentException("patientId 格式不正确");
            }
        }
        PatientContext.set(accessService.resolve(user, requested));
        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response,
                                Object handler, Exception ex) {
        PatientContext.clear();
    }
}
