package com.clinic;

import com.clinic.common.TraceIdFilter;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TraceIdFilterTest {

    private final TraceIdFilter filter = new TraceIdFilter();

    @AfterEach
    void clearMdc() {
        MDC.clear();
    }

    @Test
    void generatesTraceIdExposesHeaderAndCleansMdcAfterRequest() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/test");
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicReference<String> duringRequest = new AtomicReference<>();

        filter.doFilter(request, response, (req, res) ->
                duringRequest.set(MDC.get(TraceIdFilter.MDC_KEY)));

        assertTrue(response.getHeader(TraceIdFilter.HEADER).matches("ERR-[0-9]{14}-[A-F0-9]{6}"));
        assertTrue(duringRequest.get().matches("ERR-[0-9]{14}-[A-F0-9]{6}"));
        assertNull(MDC.get(TraceIdFilter.MDC_KEY));
    }

    @Test
    void reusesSafeClientTraceIdAndRejectsUnsafeValues() throws Exception {
        MockHttpServletRequest safeRequest = new MockHttpServletRequest("GET", "/api/test");
        safeRequest.addHeader(TraceIdFilter.HEADER, "CLIENT-REQ-123456");
        MockHttpServletResponse safeResponse = new MockHttpServletResponse();
        filter.doFilter(safeRequest, safeResponse, (req, res) -> { });

        MockHttpServletRequest unsafeRequest = new MockHttpServletRequest("GET", "/api/test");
        unsafeRequest.addHeader(TraceIdFilter.HEADER, "<script>alert(1)</script>");
        MockHttpServletResponse unsafeResponse = new MockHttpServletResponse();
        filter.doFilter(unsafeRequest, unsafeResponse, (req, res) -> { });

        assertTrue("CLIENT-REQ-123456".equals(safeResponse.getHeader(TraceIdFilter.HEADER)));
        assertTrue(unsafeResponse.getHeader(TraceIdFilter.HEADER).matches("ERR-[0-9]{14}-[A-F0-9]{6}"));
    }
}
