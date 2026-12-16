package com.clinic.module.patient.support;

/**
 * 当前请求选中的就诊人。值由 PatientSelectionInterceptor 校验后写入，
 * 业务服务不得直接信任前端传入的 patientId。
 */
public final class PatientContext {
    private static final ThreadLocal<Long> PATIENT_ID = new ThreadLocal<>();

    private PatientContext() {
    }

    public static Long get() {
        return PATIENT_ID.get();
    }

    public static void set(Long patientId) {
        PATIENT_ID.set(patientId);
    }

    public static void clear() {
        PATIENT_ID.remove();
    }
}
