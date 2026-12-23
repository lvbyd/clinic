package com.clinic.config;

import com.clinic.module.patient.support.PatientSelectionInterceptor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class PatientWebConfig implements WebMvcConfigurer {
    private final PatientSelectionInterceptor interceptor;

    public PatientWebConfig(PatientSelectionInterceptor interceptor) {
        this.interceptor = interceptor;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(interceptor).addPathPatterns(
                "/api/patient/**", "/api/exam/patient/**", "/api/record/archive/**");
    }
}
