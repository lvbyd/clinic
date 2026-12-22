package com.clinic;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.hamcrest.Matchers.matchesPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class NotFoundIntegrationTest {
    @Autowired MockMvc mvc;

    @Test
    @WithMockUser(username="not-found-test", authorities="basic:view")
    void unknownApiReturnsExplicitNotFoundInsteadOfServerError() throws Exception {
        mvc.perform(get("/api/path-that-does-not-exist"))
                .andExpect(status().isNotFound())
                .andExpect(header().string("X-Trace-Id", matchesPattern("ERR-[0-9]{14}-[A-F0-9]{6}")))
                .andExpect(jsonPath("$.code").value(404))
                .andExpect(jsonPath("$.msg").value("接口不存在，请检查请求地址和方法"));
    }

    @Test
    void containerErrorFallbackUsesUnifiedSafeResponse() throws Exception {
        mvc.perform(get("/error"))
                .andExpect(status().isInternalServerError())
                .andExpect(header().string("X-Trace-Id", matchesPattern("ERR-[0-9]{14}-[A-F0-9]{6}")))
                .andExpect(jsonPath("$.code").value(500))
                .andExpect(jsonPath("$.msg").value("服务器暂时开小差，请稍后重试"));
    }
}
