package com.clinic.module.registration.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 周期扫描只做一次轻量索引查询；未超时数据由 payment_deadline 索引过滤。
 */
@Component
public class RegistrationPaymentTimeoutJob {
    private static final Logger log = LoggerFactory.getLogger(RegistrationPaymentTimeoutJob.class);
    private final RegistrationLifecycleService lifecycleService;

    public RegistrationPaymentTimeoutJob(RegistrationLifecycleService lifecycleService) {
        this.lifecycleService = lifecycleService;
    }

    @Scheduled(fixedDelay = 15_000, initialDelay = 10_000)
    public void cancelTimedOutPayments() {
        try {
            lifecycleService.expirePaymentDue();
        } catch (RuntimeException exception) {
            log.error("未缴费挂号超时扫描失败，下一轮会重试", exception);
        }
    }
}
