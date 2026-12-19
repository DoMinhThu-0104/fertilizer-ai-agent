package com.fertilizer.backend.approval;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

/** SEC-03: bảng phân quyền theo vai trò cho các API chính (401 chưa đăng nhập, 403 sai vai, 200 đúng vai). */
@SpringBootTest
@AutoConfigureMockMvc
class SecurityEndpointsTest {

    @Autowired MockMvc mvc;

    @Test
    void anonymousGets401OnProtectedApis() throws Exception {
        for (String path : new String[] {"/api/audit", "/api/handoffs", "/api/auth/me", "/api/auth/pending"}) {
            mvc.perform(get(path)).andExpect(status().isUnauthorized());
        }
    }

    @Test
    void anonymousChatIsRejected() throws Exception {
        mvc.perform(post("/api/chat").with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("{\"message\":\"xin chào\"}"))
            .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(roles = "STAFF")
    void staffCannotReadAuditLog() throws Exception {
        mvc.perform(get("/api/audit")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "STAFF")
    void staffCannotListPendingAccounts() throws Exception {
        mvc.perform(get("/api/auth/pending")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "STAFF")
    void staffCannotApproveAccounts() throws Exception {
        mvc.perform(post("/api/auth/users/1/approve").with(csrf())).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "MANAGER")
    void managerCanReadAuditLog() throws Exception {
        mvc.perform(get("/api/audit")).andExpect(status().isOk());
    }

    @Test
    void registerRejectsWeakPassword() throws Exception {
        mvc.perform(post("/api/auth/register").with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"nguoi.thu\",\"password\":\"abc\",\"fullName\":\"Người thử\"}"))
            .andExpect(status().isBadRequest());
    }
}
