package com.clinic.module.patient.service;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class PatientExperienceJobs {
    private final PatientExperienceService service;

    public PatientExperienceJobs(PatientExperienceService service) {
        this.service = service;
    }

    @Scheduled(cron = "0 */5 * * * *", zone = "Asia/Shanghai")
    public void remindersAndMissedAppointments() {
        service.sendDueReminders();
        service.releaseMissedAppointments();
    }

    @Scheduled(cron = "0 0 8 * * *", zone = "Asia/Shanghai")
    public void visitReminders() {
        service.sendVisitReminders();
    }
}
