package com.clinic.module.clinic.support;

/**
 * 就诊阶段常量。旧版 3（已开方）和 8（待检查）只作为兼容输入，
 * 统一映射到 2（接诊中）；单据状态不再推进就诊阶段。
 */
public final class VisitStatuses {
    public static final int WAITING = 1;
    public static final int IN_PROGRESS = 2;
    public static final int COMPLETED = 4;
    public static final int CANCELLED = 5;
    public static final int REFUNDED = 6;
    public static final int EXPIRED = 7;
    public static final int PAYMENT_TIMED_OUT = 9;

    private VisitStatuses() {
    }

    public static boolean isInProgress(Integer status) {
        return status != null && (status == 2 || status == 3 || status == 8);
    }

    public static Integer canonical(Integer status) {
        return status != null && (status == 3 || status == 8) ? IN_PROGRESS : status;
    }
}
