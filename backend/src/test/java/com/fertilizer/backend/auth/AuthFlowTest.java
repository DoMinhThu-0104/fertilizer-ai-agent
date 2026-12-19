package com.fertilizer.backend.auth;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
class AuthFlowTest {

    private static final String PASSWORD = "MatKhau12345";

    @Autowired MockMvc mvc;

    private static String newName() {
        return "u" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    }

    private static String json(String user, String password) {
        return "{\"username\":\"" + user + "\",\"password\":\"" + password + "\",\"fullName\":\"Người Thử\"}";
    }

    private long register(String name) throws Exception {
        MvcResult r = mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(json(name, PASSWORD)))
                .andExpect(status().isCreated()).andReturn();
        Matcher m = Pattern.compile("\"id\"\\s*:\\s*(\\d+)").matcher(r.getResponse().getContentAsString());
        if (!m.find()) {
            throw new AssertionError("không thấy id trong phản hồi đăng ký");
        }
        return Long.parseLong(m.group(1));
    }

    private void approve(long id) throws Exception {
        mvc.perform(post("/api/auth/users/" + id + "/approve").with(user("admin").roles("MANAGER", "STAFF")).with(csrf()))
                .andExpect(status().isOk());
    }

    @Test
    void weakPasswordIsRejected() throws Exception {
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(json(newName(), "abc")))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(json(newName(), "chiCoChuCaiThoi")))
                .andExpect(status().isBadRequest());
    }

    @Test
    void invalidUsernameIsRejected() throws Exception {
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(json("a b", PASSWORD)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void duplicateUsernameReturnsConflict() throws Exception {
        String name = newName();
        register(name);
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(json(name.toUpperCase(), PASSWORD)))
                .andExpect(status().isConflict());
    }

    @Test
    void pendingAccountCannotLoginUntilApproved() throws Exception {
        String name = newName();
        long id = register(name);
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(json(name, PASSWORD)))
                .andExpect(status().isForbidden());
        approve(id);
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(json(name, PASSWORD)))
                .andExpect(status().isOk()).andExpect(content().string(containsString("STAFF")));
    }

    @Test
    void sessionFromLoginAuthenticatesLaterRequests() throws Exception {
        String name = newName();
        approve(register(name));
        MvcResult r = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(json(name, PASSWORD)))
                .andExpect(status().isOk()).andReturn();
        MockHttpSession session = (MockHttpSession) r.getRequest().getSession(false);
        mvc.perform(get("/api/auth/me").session(session))
                .andExpect(status().isOk()).andExpect(content().string(containsString(name)));
    }

    @Test
    void wrongPasswordIsUnauthorizedThenAccountLocks() throws Exception {
        String name = newName();
        approve(register(name));
        for (int i = 0; i < AccountService.MAX_FAILURES; i++) {
            mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(json(name, "SaiMatKhau99")))
                    .andExpect(status().isUnauthorized());
        }
        // đã khóa: ngay cả mật khẩu đúng cũng bị từ chối
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(json(name, PASSWORD)))
                .andExpect(status().isLocked());
    }

    @Test
    void unknownUserIsUnauthorizedWithoutRevealingWhich() throws Exception {
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(json(newName(), PASSWORD)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void meRequiresLogin() throws Exception {
        mvc.perform(get("/api/auth/me")).andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(roles = "STAFF")
    void staffCannotSeePendingAccounts() throws Exception {
        mvc.perform(get("/api/auth/pending")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "MANAGER")
    void managerCanListPending() throws Exception {
        mvc.perform(get("/api/auth/pending")).andExpect(status().isOk());
    }

    @Test
    void approvingTwiceReturnsConflict() throws Exception {
        long id = register(newName());
        approve(id);
        mvc.perform(post("/api/auth/users/" + id + "/approve").with(user("admin").roles("MANAGER")).with(csrf()))
                .andExpect(status().isConflict());
    }

    @Test
    void passwordPolicy() {
        org.junit.jupiter.api.Assertions.assertTrue(AccountService.strongPassword("MatKhau12345"));
        org.junit.jupiter.api.Assertions.assertFalse(AccountService.strongPassword("ngan1"));
        org.junit.jupiter.api.Assertions.assertFalse(AccountService.strongPassword("khongcoso_nao"));
        org.junit.jupiter.api.Assertions.assertFalse(AccountService.strongPassword(null));
    }
}
