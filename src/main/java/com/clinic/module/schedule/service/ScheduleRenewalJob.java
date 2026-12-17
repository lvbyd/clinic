package com.clinic.module.schedule.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.Map;

@Component
public class ScheduleRenewalJob {
    private static final Logger log = LoggerFactory.getLogger(ScheduleRenewalJob.class);
    private final ScheduleService scheduleService;

    public ScheduleRenewalJob(ScheduleService scheduleService) {
        this.scheduleService = scheduleService;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void renewOnStartup() {
        renew();
    }

    @Scheduled(cron = "0 15 0 * * *", zone = "Asia/Shanghai")
    public void renewDaily() {
        renew();
    }

    private void renew() {
        try {
            Map<String, Object> result = scheduleService.renewFutureSchedules();
            log.info("schedule renewal finished: created={}, skipped={}, range={}..{}",
                    result.get("created"), result.get("skipped"),
                    result.get("startDate"), result.get("endDate"));
        } catch (RuntimeException ex) {
            // 排班续期失败不阻止系统启动，患者端和后台仍可使用已有号源。
            log.error("schedule renewal failed; existing schedules were not changed", ex);
        }
    }
}
