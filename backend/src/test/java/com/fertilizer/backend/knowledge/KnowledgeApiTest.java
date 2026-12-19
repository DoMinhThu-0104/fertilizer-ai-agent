package com.fertilizer.backend.knowledge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.sql.DataSource;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/** FE-08: API tri thức và cài đặt bot, công cụ tra_cuu_kien_thuc. Mỗi test tự hoàn tác; không gọi mạng hay mô hình. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class KnowledgeApiTest {

    @Autowired MockMvc mvc;
    @Autowired DataSource dataSource;
    @Autowired KnowledgeTool tool;
    @Autowired KnowledgeService service;

    private long idOf(String json) {
        Matcher m = Pattern.compile("\"id\":(\\d+)").matcher(json);
        if (!m.find()) throw new IllegalStateException(json);
        return Long.parseLong(m.group(1));
    }

    private String json(String title, String body) {
        return "{\"title\":\"" + title + "\",\"body\":\"" + body + "\"}";
    }

    private long create(String title, String body) throws Exception {
        String r = mvc.perform(post("/api/knowledge").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(json(title, body)))
            .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return idOf(r);
    }

    private int auditCount(String action, String subject) {
        return JdbcClient.create(dataSource).sql("SELECT count(*) FROM audit_log WHERE action = :a AND subject = :s")
                .param("a", action).param("s", subject).query(Integer.class).single();
    }

    @Test
    void anonymousGets401() throws Exception {
        mvc.perform(get("/api/knowledge")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/bot-settings")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/knowledge").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(json("a", "b")))
            .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/bot-settings").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"botEnabled\":true,\"maxDiscountPercent\":0}")).andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(roles = "STAFF")
    void staffCanReadButNotChange() throws Exception {
        mvc.perform(get("/api/knowledge")).andExpect(status().isOk()).andExpect(jsonPath("$").isArray());
        mvc.perform(get("/api/bot-settings")).andExpect(status().isOk())
            .andExpect(jsonPath("$.botEnabled").isBoolean()).andExpect(jsonPath("$.maxDiscountPercent").isNumber());
        mvc.perform(post("/api/knowledge").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(json("a", "b")))
            .andExpect(status().isForbidden());
        mvc.perform(post("/api/knowledge/1/update").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(json("a", "b")))
            .andExpect(status().isForbidden());
        mvc.perform(post("/api/knowledge/1/delete").with(csrf())).andExpect(status().isForbidden());
        mvc.perform(post("/api/bot-settings").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"botEnabled\":false,\"maxDiscountPercent\":5}")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "quanly", roles = "MANAGER")
    void managerCreatesUpdatesDeletesAndEachActionIsAudited() throws Exception {
        String title = "Bai " + System.nanoTime();
        long id = create(title, "Noi dung 1");
        assertEquals(1, auditCount("KNOWLEDGE_CREATED", "knowledge:" + id));
        mvc.perform(get("/api/knowledge")).andExpect(status().isOk())
            .andExpect(jsonPath("$[?(@.id==" + id + ")].title").value(title))
            .andExpect(jsonPath("$[?(@.id==" + id + ")].updatedBy").value("quanly"));

        mvc.perform(post("/api/knowledge/" + id + "/update").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content(json(title + " moi", "Noi dung 2"))).andExpect(status().isOk());
        assertEquals(1, auditCount("KNOWLEDGE_UPDATED", "knowledge:" + id));
        mvc.perform(get("/api/knowledge")).andExpect(jsonPath("$[?(@.id==" + id + ")].body").value("Noi dung 2"));

        mvc.perform(post("/api/knowledge/" + id + "/delete").with(csrf())).andExpect(status().isOk());
        assertEquals(1, auditCount("KNOWLEDGE_DELETED", "knowledge:" + id));
        mvc.perform(get("/api/knowledge")).andExpect(jsonPath("$[?(@.id==" + id + ")]").isEmpty());
        mvc.perform(post("/api/knowledge/" + id + "/delete").with(csrf())).andExpect(status().isNotFound());
        mvc.perform(post("/api/knowledge/" + id + "/update").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content(json("a", "b"))).andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser(roles = "MANAGER")
    void invalidInputIsRejectedWith400() throws Exception {
        String longTitle = "t".repeat(121);
        String longBody = "b".repeat(2001);
        for (String body : new String[] {
                json("", "noi dung"), json("   ", "noi dung"), json(longTitle, "noi dung"),
                json("tieu de", ""), json("tieu de", "  "), json("tieu de", longBody)}) {
            mvc.perform(post("/api/knowledge").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest());
            mvc.perform(post("/api/knowledge/1/update").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest());
        }
        // đúng biên: 120 và 2000 ký tự được chấp nhận
        create("t".repeat(120), "b".repeat(2000));
        for (String body : new String[] {
                "{\"botEnabled\":true,\"maxDiscountPercent\":101}", "{\"botEnabled\":true,\"maxDiscountPercent\":-1}",
                "{\"maxDiscountPercent\":5}", "{\"botEnabled\":true}"}) {
            mvc.perform(post("/api/bot-settings").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest());
        }
    }

    @Test
    @WithMockUser(username = "quanly", roles = "MANAGER")
    void managerChangesBotSettingsAndItIsAudited() throws Exception {
        int before = JdbcClient.create(dataSource).sql("SELECT count(*) FROM audit_log WHERE action = 'BOT_SETTING_CHANGED'")
                .query(Integer.class).single();
        mvc.perform(post("/api/bot-settings").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"botEnabled\":false,\"maxDiscountPercent\":7}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.botEnabled").value(false)).andExpect(jsonPath("$.maxDiscountPercent").value(7));
        mvc.perform(get("/api/bot-settings")).andExpect(jsonPath("$.botEnabled").value(false))
            .andExpect(jsonPath("$.maxDiscountPercent").value(7));
        int after = JdbcClient.create(dataSource).sql("SELECT count(*) FROM audit_log WHERE action = 'BOT_SETTING_CHANGED'")
                .query(Integer.class).single();
        assertEquals(before + 1, after);
    }

    @Test
    @WithMockUser(roles = "MANAGER")
    void toolReturnsAtMostThreeMatchingItemsAndTruncatesBody() throws Exception {
        String kw = "tukhoa" + System.nanoTime();
        for (int i = 0; i < 5; i++) {
            create("Bai " + i + " " + kw, "x".repeat(1500));
        }
        String otherTitle = "KhongLienQuan" + System.nanoTime();
        create(otherTitle, "noi dung khac han");

        List<KnowledgeService.Item> found = service.search(kw);
        assertEquals(3, found.size());
        assertTrue(found.stream().allMatch(i -> i.title().contains(kw)));
        assertTrue(found.stream().allMatch(i -> i.body().length() <= 600));

        String result = tool.execute(Map.of("tu_khoa", kw));
        assertEquals(3, result.split("\n---\n").length);
        assertFalse(result.contains(otherTitle));
        assertEquals("tra_cuu_kien_thuc", tool.name());
    }

    @Test
    @WithMockUser(roles = "MANAGER")
    void toolFindsByBodyAndReportsNoInformationWhenNothingMatches() throws Exception {
        String kw = "trongnoidung" + System.nanoTime();
        create("Tieu de bat ky", "Lieu dung " + kw + " cho lua");
        assertTrue(tool.execute(Map.of("tu_khoa", kw)).contains("Tieu de bat ky"));

        String none = tool.execute(Map.of("tu_khoa", "khongcoaihoi" + System.nanoTime()));
        assertTrue(none.contains("Chưa có thông tin"));
        assertTrue(tool.execute(Map.of("tu_khoa", "  ")).contains("Chưa có thông tin"));
        assertTrue(tool.execute(Map.of()).contains("Chưa có thông tin"));
        // ký tự đặc biệt của LIKE không được hiểu là ký tự đại diện
        assertTrue(tool.execute(Map.of("tu_khoa", "%%")).contains("Chưa có thông tin"));
    }
}
