package com.clinic;

import com.clinic.common.GlobalExceptionHandler;
import com.clinic.common.Result;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.access.AccessDeniedException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void forbiddenAndNotFoundResponsesUseSafeUserFacingMessages() {
        Result<Void> forbidden = handler.handleAccessDenied(
                new AccessDeniedException("internal permission rule"));
        assertEquals(403, forbidden.code());
        assertEquals("无权限访问", forbidden.msg());
        assertFalse(forbidden.msg().contains("internal"));

        Result<Void> notFound = handler.handleNotFound(
                new RuntimeException("No static resource /secret/internal/path"));
        assertEquals(404, notFound.code());
        assertEquals("接口不存在，请检查请求地址和方法", notFound.msg());
    }

    @Test
    void unexpectedAndDatabaseErrorsNeverExposeTechnicalDetails() {
        Result<Void> unexpected = handler.handleOther(
                new RuntimeException("java.sql.SQLException: SELECT secret FROM patient"));
        Result<Void> integrity = handler.handleIntegrity(
                new DataIntegrityViolationException("Duplicate entry for constraint uk_secret"));

        for (Result<Void> result : java.util.List.of(unexpected, integrity)) {
            assertEquals(500, result.code());
            assertEquals("服务器暂时开小差，请稍后重试", result.msg());
            assertFalse(result.msg().contains("SQL"));
            assertFalse(result.msg().contains("constraint"));
            assertFalse(result.msg().contains("Exception"));
        }
    }
}
