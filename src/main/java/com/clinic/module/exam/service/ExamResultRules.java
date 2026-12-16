package com.clinic.module.exam.service;
import java.util.ArrayList; import java.util.List; import java.util.regex.Matcher; import java.util.regex.Pattern;
public final class ExamResultRules {
    private ExamResultRules() {}
    public static int inferAbnormal(String range, String value) {
        try {
            if (range == null || value == null) return 3;
            // Numeric medical ranges use '-' as separator (for example 3.5-9.5).
            Matcher matcher = Pattern.compile("\\d+(?:\\.\\d+)?").matcher(range);
            List<Double> numbers = new ArrayList<>();
            while (matcher.find()) numbers.add(Double.parseDouble(matcher.group()));
            if (numbers.size() < 2) return 3;
            double actual = Double.parseDouble(value);
            if (actual < numbers.get(0)) return 2;
            if (actual > numbers.get(1)) return 1;
            return 0;
        } catch (Exception ignored) { return 3; }
    }
}
