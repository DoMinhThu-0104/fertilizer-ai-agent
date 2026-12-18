package com.fertilizer.backend.approval;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class SecurityRolesTest {

    @Autowired MockMvc mvc;

    @Test
    @WithMockUser(roles = "STAFF")
    void staffCannotDecideApprovals() throws Exception {
        mvc.perform(post("/api/approvals/1/decide").with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("{\"approve\":true}"))
            .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "MANAGER")
    void unknownApprovalReturnsConflictForManager() throws Exception {
        mvc.perform(post("/api/approvals/999999/decide").with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("{\"approve\":true}"))
            .andExpect(status().isConflict());
    }

    @Test
    @WithMockUser(roles = "MANAGER")
    void postWithoutCsrfTokenIsRejectedForSessionUsers() throws Exception {
        mvc.perform(post("/api/approvals/1/decide")
                .contentType(MediaType.APPLICATION_JSON).content("{\"approve\":true}"))
            .andExpect(status().isForbidden());
    }
}
