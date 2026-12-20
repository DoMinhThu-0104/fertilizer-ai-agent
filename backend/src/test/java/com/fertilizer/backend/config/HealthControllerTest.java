package com.fertilizer.backend.config;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;

/** DEP-01: GET /api/health công khai trả đúng {"status":"UP"}, các API khác vẫn yêu cầu đăng nhập (401). */
@SpringBootTest
@AutoConfigureMockMvc
class HealthControllerTest {

    @Autowired MockMvc mvc;

    @Test
    void healthIsPublicAndReturnsOnlyStatusUp() throws Exception {
        mvc.perform(get("/api/health"))
            .andExpect(status().isOk())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
            .andExpect(content().json("{\"status\":\"UP\"}", JsonCompareMode.STRICT));
    }

    @Test
    void liveHealthIsPublicAndReturnsOnlyStatusUp() throws Exception {
        mvc.perform(get("/api/health/live"))
            .andExpect(status().isOk())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
            .andExpect(content().json("{\"status\":\"UP\"}", JsonCompareMode.STRICT));
    }

    @Test
    void otherApisStillRequireAuthentication() throws Exception {
        for (String path : new String[] {
            "/api/products",
            "/api/customers",
            "/api/orders",
            "/api/handoffs",
            "/api/audit",
            "/api/auth/me",
            "/api/auth/pending"
        }) {
            mvc.perform(get(path)).andExpect(status().isUnauthorized());
        }
    }
}
