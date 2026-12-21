package com.clinic.module.schedule.support;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 全天时段口径：每天 00:00-24:00 按 1 小时一个时段，共 24 个。
 * 时段文本统一为 HH:00-HH:00，结束时间允许 24:00。
 */
public final class ScheduleSlots {

    public static final int SLOT_COUNT = 24;

    private static final List<String> ALL_DAY_SLOTS = buildAllDaySlots();

    private ScheduleSlots() {
    }

    public static List<String> allDaySlots() {
        return ALL_DAY_SLOTS;
    }

    private static List<String> buildAllDaySlots() {
        List<String> slots = new ArrayList<>(SLOT_COUNT);
        for (int hour = 0; hour < SLOT_COUNT; hour++) {
            slots.add(String.format("%02d:00-%02d:00", hour, hour + 1));
        }
        return List.copyOf(slots);
    }

    /**
     * 时段结束时刻（分钟），24:00 记为 1440；非标准时段返回 -1。
     */
    public static int endMinutes(String timeSlot) {
        return boundaryMinutes(timeSlot, false);
    }

    /**
     * 时段开始时刻（分钟）；非标准时段返回 -1。
     */
    public static int startMinutes(String timeSlot) {
        return boundaryMinutes(timeSlot, true);
    }

    private static int boundaryMinutes(String timeSlot, boolean start) {
        if (timeSlot == null) {
            return -1;
        }
        String text = timeSlot.trim();
        int separator = text.indexOf('-');
        if (separator < 0) {
            return -1;
        }
        String part = (start ? text.substring(0, separator) : text.substring(separator + 1)).trim();
        int colon = part.indexOf(':');
        if (colon <= 0) {
            return -1;
        }
        try {
            int hour = Integer.parseInt(part.substring(0, colon));
            int minute = Integer.parseInt(part.substring(colon + 1));
            if (minute < 0 || minute > 59 || hour < 0 || hour > 24) {
                return -1;
            }
            if (hour == 24 && minute != 0) {
                return -1;
            }
            return hour * 60 + minute;
        } catch (NumberFormatException ex) {
            return -1;
        }
    }

    /**
     * 时段是否已经结束。过去日期一律视为已结束；非标准时段不由时间规则拦截。
     */
    public static boolean ended(String timeSlot, LocalDate workDate, LocalDateTime now) {
        if (workDate == null || now == null) {
            return false;
        }
        if (workDate.isBefore(now.toLocalDate())) {
            return true;
        }
        if (workDate.isAfter(now.toLocalDate())) {
            return false;
        }
        int end = endMinutes(timeSlot);
        if (end < 0) {
            return false;
        }
        return now.toLocalTime().getHour() * 60 + now.toLocalTime().getMinute() >= end;
    }

    /**
     * 时段是否已经开始（含当前小时）。
     */
    public static boolean started(String timeSlot, LocalDate workDate, LocalDateTime now) {
        if (workDate == null || now == null) {
            return false;
        }
        if (workDate.isBefore(now.toLocalDate())) {
            return true;
        }
        if (workDate.isAfter(now.toLocalDate())) {
            return false;
        }
        int start = startMinutes(timeSlot);
        if (start < 0) {
            return false;
        }
        return now.toLocalTime().getHour() * 60 + now.toLocalTime().getMinute() >= start;
    }
}
