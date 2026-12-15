package com.clinic.module.exam.service;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class ExamResultRulesTest {
    @Test void marksNumericResultsByReferenceRange() {
        assertEquals(0, ExamResultRules.inferAbnormal("3.5-9.5", "6.2"));
        assertEquals(1, ExamResultRules.inferAbnormal("3.5-9.5", "11.0"));
        assertEquals(2, ExamResultRules.inferAbnormal("3.5-9.5", "2.8"));
        assertEquals(3, ExamResultRules.inferAbnormal("未见异常", "文字结论"));
    }
}
