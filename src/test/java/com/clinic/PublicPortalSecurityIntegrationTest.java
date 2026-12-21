package com.clinic;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class PublicPortalSecurityIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;

    @Test
    void anonymousVisitorCanReadAllPublicPortalCatalogEndpoints() throws Exception {
        mvc.perform(get("/api/public/hospital"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.hospitalName").isNotEmpty())
                .andExpect(jsonPath("$.data.address").exists())
                .andExpect(jsonPath("$.data.phone").exists())
                .andExpect(jsonPath("$.data.serviceHours").isNotEmpty());

        mvc.perform(get("/api/public/departments"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.length()").value(20))
                .andExpect(jsonPath("$.data[0].id").isNumber())
                .andExpect(jsonPath("$.data[0].name").isNotEmpty())
                .andExpect(jsonPath("$.data[0].location").isNotEmpty())
                .andExpect(jsonPath("$.data[0].doctorCount").isNumber());

        mvc.perform(get("/api/public/doctors"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.length()").value(greaterThanOrEqualTo(29)))
                .andExpect(jsonPath("$.data[0].name").isNotEmpty())
                .andExpect(jsonPath("$.data[0].title").isNotEmpty())
                .andExpect(jsonPath("$.data[0].deptName").isNotEmpty())
                .andExpect(jsonPath("$.data[0].specialty").isNotEmpty())
                .andExpect(jsonPath("$.data[0].phone").doesNotExist())
                .andExpect(jsonPath("$.data[0].empNo").doesNotExist())
                .andExpect(jsonPath("$.data[0].userId").doesNotExist())
                .andExpect(jsonPath("$.data[0].status").doesNotExist());

        mvc.perform(get("/api/public/articles"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.length()").value(greaterThanOrEqualTo(15)))
                .andExpect(jsonPath("$.data[?(@.category=='就医服务')].length()").isNotEmpty())
                .andExpect(jsonPath("$.data[?(@.category=='门诊公告')].length()").isNotEmpty())
                .andExpect(jsonPath("$.data[?(@.category=='便民服务')].length()").isNotEmpty())
                .andExpect(jsonPath("$.data[?(@.category=='科普')].length()").isNotEmpty())
                .andExpect(jsonPath("$.data[0].title").value("门诊时间说明"))
                .andExpect(jsonPath("$.data[0].isTop").value(1))
                .andExpect(jsonPath("$.data[0].cover").value("cover-hours.webp"))
                .andExpect(jsonPath("$.data[0].title").isNotEmpty())
                .andExpect(jsonPath("$.data[0].summary").isNotEmpty())
                .andExpect(jsonPath("$.data[0].publishTime").isNotEmpty());

        mvc.perform(get("/api/public/articles").param("category", "全部"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.length()").value(greaterThanOrEqualTo(18)));

        for (String cat : new String[]{"就医服务", "门诊公告", "便民服务", "科普"}) {
            Integer expectedCount = jdbc.queryForObject("""
                    SELECT COUNT(*) FROM hospital_announcement
                    WHERE deleted=0 AND publish_status=2 AND category=?
                      AND (expire_time IS NULL OR expire_time>NOW())
                    """, Integer.class, cat);
            mvc.perform(get("/api/public/articles").param("category", cat))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(0))
                    .andExpect(jsonPath("$.data.length()").value(expectedCount))
                    .andExpect(jsonPath("$.data.length()").value(greaterThanOrEqualTo(3)))
                    .andExpect(jsonPath("$.data[*].category", everyItem(is(cat))));
        }

        Long serviceArticleId = jdbc.queryForObject("""
                SELECT id FROM hospital_announcement
                WHERE deleted=0 AND publish_status=2 AND category='就医服务'
                  AND (expire_time IS NULL OR expire_time>NOW())
                ORDER BY id LIMIT 1
                """, Long.class);
        mvc.perform(get("/api/public/articles/{id}", serviceArticleId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.category").value("就医服务"))
                .andExpect(jsonPath("$.data.cover").isNotEmpty())
                .andExpect(jsonPath("$.data.content").isNotEmpty())
                .andExpect(jsonPath("$.data.createBy").doesNotExist());

        Long articleId = jdbc.queryForObject("""
                SELECT id FROM hospital_announcement
                WHERE deleted=0 AND publish_status=2 AND category='科普'
                  AND (expire_time IS NULL OR expire_time>NOW())
                ORDER BY id LIMIT 1
                """, Long.class);
        mvc.perform(get("/api/public/articles/{id}", articleId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.id").value(articleId))
                .andExpect(jsonPath("$.data.title").isNotEmpty())
                .andExpect(jsonPath("$.data.cover").isNotEmpty())
                .andExpect(jsonPath("$.data.content").isNotEmpty())
                .andExpect(jsonPath("$.data.createBy").doesNotExist());
    }

    @Test
    void anonymousWriteToPublicOrAdminEndpointsIsRejected() throws Exception {
        mvc.perform(post("/api/public/departments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(401));

        mvc.perform(put("/api/public/articles/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(401));

        mvc.perform(put("/api/hospital/info")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(401));
    }

    @Test
    void anonymousPersonalDataEndpointIsRejected() throws Exception {
        mvc.perform(get("/api/patient/profile"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(401));

        mvc.perform(get("/api/patient/records"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(401));

        mvc.perform(get("/api/auth/me"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(401));
    }
}
