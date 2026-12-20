package com.fertilizer.backend.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.sql.DataSource;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/** Kiểm thử SEC-04 (Bearer token, băm SHA-256, thu hồi) và xác thực claim Google (AUTH-01). */
@SpringBootTest
@AutoConfigureMockMvc
class ApiTokenAndGoogleAuthTest {

    private static final String PASSWORD = "MatKhau12345";

    @Autowired MockMvc mvc;
    @Autowired ApiTokenService tokens;
    @Autowired AccountService accounts;
    @Autowired DataSource dataSource;

    private static String randomUser() {
        return "tok" + UUID.randomUUID().toString().replace("-", "").substring(0, 10);
    }

    private String createActiveUser() throws Exception {
        String name = randomUser();
        MvcResult reg = mvc.perform(post("/api/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"" + name + "\",\"password\":\"" + PASSWORD + "\",\"fullName\":\"Người Kiểm Thử\"}"))
                .andExpect(status().isCreated()).andReturn();
        Matcher m = Pattern.compile("\"id\"\\s*:\\s*(\\d+)").matcher(reg.getResponse().getContentAsString());
        assertTrue(m.find());
        long id = Long.parseLong(m.group(1));
        mvc.perform(post("/api/auth/users/" + id + "/approve").with(user("admin").roles("MANAGER", "STAFF")).with(csrf()))
                .andExpect(status().isOk());
        return name;
    }

    @Test
    void loginIssuesBearerTokenStoredOnlyAsSha256AndLogoutRevokesIt() throws Exception {
        String name = createActiveUser();
        MvcResult login = mvc.perform(post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"" + name + "\",\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isString())
                .andExpect(jsonPath("$.expiresAt").isString())
                .andReturn();

        Matcher m = Pattern.compile("\"token\"\\s*:\\s*\"([^\"]+)\"").matcher(login.getResponse().getContentAsString());
        assertTrue(m.find());
        String rawToken = m.group(1);
        assertTrue(rawToken.length() >= 32);

        // DB chỉ lưu SHA-256 hex, không lưu token thô
        JdbcClient jdbc = JdbcClient.create(dataSource);
        int rawCount = jdbc.sql("SELECT COUNT(*) FROM api_token WHERE token_hash = :t")
                .param("t", rawToken).query(Integer.class).single();
        assertEquals(0, rawCount);
        int hashCount = jdbc.sql("SELECT COUNT(*) FROM api_token WHERE token_hash = :h")
                .param("h", ApiTokenService.sha256Hex(rawToken)).query(Integer.class).single();
        assertEquals(1, hashCount);

        // Bearer token gọi được /api/auth/me
        mvc.perform(get("/api/auth/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + rawToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value(name));

        // Đăng xuất thu hồi token
        mvc.perform(post("/api/auth/logout").header(HttpHeaders.AUTHORIZATION, "Bearer " + rawToken))
                .andExpect(status().isOk());
        mvc.perform(get("/api/auth/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + rawToken))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void expiredTokenAndPasswordChangeInvalidateAccess() throws Exception {
        String name = createActiveUser();
        ApiTokenService.IssuedToken expired = tokens.issue(name, Duration.ofSeconds(-10));
        assertTrue(tokens.verify(expired.token()).isEmpty());

        ApiTokenService.IssuedToken valid = tokens.issue(name);
        assertTrue(tokens.verify(valid.token()).isPresent());
        assertTrue(accounts.changePassword(name, PASSWORD, "MatKhauMoi999"));
        assertTrue(tokens.verify(valid.token()).isEmpty());
    }

    @Test
    void googleTokenClaimValidationChecksAudIssVerifiedAndExpiry() {
        String clientId = "12345.apps.googleusercontent.com";
        Instant now = Instant.ofEpochSecond(1_700_000_000L);

        var ok = HttpGoogleTokenVerifier.parseClaims(Map.of(
                "aud", clientId,
                "iss", "https://accounts.google.com",
                "sub", "sub-abc",
                "email", "Staff@Example.com",
                "name", "Nhân Viên A",
                "email_verified", "true",
                "exp", String.valueOf(now.getEpochSecond() + 300)), clientId, now);
        assertTrue(ok.isPresent());
        assertEquals("staff@example.com", ok.get().email());

        // Sai aud
        assertFalse(HttpGoogleTokenVerifier.parseClaims(Map.of(
                "aud", "khac.apps.googleusercontent.com",
                "iss", "https://accounts.google.com",
                "sub", "sub-abc",
                "email", "a@example.com",
                "email_verified", "true",
                "exp", String.valueOf(now.getEpochSecond() + 300)), clientId, now).isPresent());

        // Email chưa xác minh
        assertFalse(HttpGoogleTokenVerifier.parseClaims(Map.of(
                "aud", clientId,
                "iss", "https://accounts.google.com",
                "sub", "sub-abc",
                "email", "a@example.com",
                "email_verified", "false",
                "exp", String.valueOf(now.getEpochSecond() + 300)), clientId, now).isPresent());

        // Hết hạn
        assertFalse(HttpGoogleTokenVerifier.parseClaims(Map.of(
                "aud", clientId,
                "iss", "https://accounts.google.com",
                "sub", "sub-abc",
                "email", "a@example.com",
                "email_verified", "true",
                "exp", String.valueOf(now.getEpochSecond() - 1)), clientId, now).isPresent());

        assertNotEquals(ApiTokenService.sha256Hex("a"), ApiTokenService.sha256Hex("b"));
    }

    @Test
    void googleUserIsCreatedAsPendingStaffNeverManager() {
        String email = randomUser() + "@example.com";
        var id = new GoogleTokenVerifier.GoogleIdentity("gg-" + UUID.randomUUID(), email, "Google Tester", true);
        AccountService.Account created = accounts.findOrCreateGooglePending(id);
        assertEquals("STAFF", created.role());
        assertEquals("PENDING", created.status());
    }
}
