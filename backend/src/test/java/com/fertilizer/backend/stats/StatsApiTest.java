package com.fertilizer.backend.stats;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.sql.DataSource;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/** FE-07: /api/stats: phân quyền, trường riêng của quản lý, và số liệu cập nhật đúng sau khi tạo/hủy đơn. Mỗi test tự hoàn tác. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class StatsApiTest {

    @Autowired MockMvc mvc;
    @Autowired DataSource dataSource;

    private long idOf(String json) {
        Matcher m = Pattern.compile("\"id\":(\\d+)").matcher(json);
        if (!m.find()) throw new IllegalStateException(json);
        return Long.parseLong(m.group(1));
    }

    private String stats() throws Exception {
        return mvc.perform(get("/api/stats")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    private int count(String json, String path) {
        return ((Number) JsonPath.read(json, path)).intValue();
    }

    private long product(String name, int stock) throws Exception {
        String r = mvc.perform(post("/api/products").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"" + name + "\",\"unit\":\"bao\",\"priceVnd\":500000,\"stockQty\":" + stock + "}"))
            .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return idOf(r);
    }

    private long customer() throws Exception {
        String r = mvc.perform(post("/api/customers").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"displayName\":\"Dai ly thu\"}"))
            .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return idOf(r);
    }

    @Test
    void anonymousGets401() throws Exception {
        mvc.perform(get("/api/stats")).andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(roles = "STAFF")
    void staffSeesOrdersAndLowStockButNoManagerFields() throws Exception {
        mvc.perform(get("/api/stats"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.ordersByStatus.MOI").isNumber())
            .andExpect(jsonPath("$.ordersByStatus.DANG_GIAO").isNumber())
            .andExpect(jsonPath("$.ordersByStatus.DA_GIAO").isNumber())
            .andExpect(jsonPath("$.ordersByStatus.HUY").isNumber())
            .andExpect(jsonPath("$.lowStock").isArray())
            .andExpect(jsonPath("$.openHandoffs").isNumber())
            .andExpect(jsonPath("$.pendingApprovals").doesNotExist())
            .andExpect(jsonPath("$.pendingAccounts").doesNotExist());
    }

    @Test
    @WithMockUser(roles = "MANAGER")
    void managerSeesEverythingAndCountsAreAccurate() throws Exception {
        JdbcClient jdbc = JdbcClient.create(dataSource);
        String before = stats();
        int handoffs = count(before, "$.openHandoffs");
        int approvals = count(before, "$.pendingApprovals");
        int accounts = count(before, "$.pendingAccounts");

        String suffix = String.valueOf(System.nanoTime());
        jdbc.sql("INSERT INTO conversation(page_id, sender_id, status, handoff_reason, handoff_at) VALUES (:p, :s, 'NGUOI', 'KHAC', now())")
                .param("p", "stats-page-" + suffix).param("s", "stats-sender-" + suffix).update();
        jdbc.sql("INSERT INTO approval_request(kind) VALUES ('GIAM_GIA')").update();
        mvc.perform(post("/api/auth/register").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"stats" + suffix.substring(Math.max(0, suffix.length() - 12))
                        + "\",\"password\":\"MatKhau12345\",\"fullName\":\"Nguoi thu\"}"))
            .andExpect(status().isCreated());

        String after = stats();
        org.junit.jupiter.api.Assertions.assertEquals(handoffs + 1, count(after, "$.openHandoffs"));
        org.junit.jupiter.api.Assertions.assertEquals(approvals + 1, count(after, "$.pendingApprovals"));
        org.junit.jupiter.api.Assertions.assertEquals(accounts + 1, count(after, "$.pendingAccounts"));
    }

    @Test
    @WithMockUser(roles = "MANAGER")
    void lowStockListsOnlyProductsAtOrBelowThreshold() throws Exception {
        String suffix = String.valueOf(System.nanoTime());
        String low = "Thap " + suffix;
        String edge = "Bien " + suffix;
        String high = "Cao " + suffix;
        product(low, 2);
        product(edge, 5);
        product(high, 6);
        String json = stats();
        org.junit.jupiter.api.Assertions.assertEquals(1,
                ((java.util.List<?>) JsonPath.read(json, "$.lowStock[?(@.name=='" + low + "')]")).size());
        org.junit.jupiter.api.Assertions.assertEquals(1,
                ((java.util.List<?>) JsonPath.read(json, "$.lowStock[?(@.name=='" + edge + "')]")).size());
        org.junit.jupiter.api.Assertions.assertEquals(0,
                ((java.util.List<?>) JsonPath.read(json, "$.lowStock[?(@.name=='" + high + "')]")).size());
    }

    @Test
    @WithMockUser(roles = "MANAGER")
    void createAndCancelOrderUpdatesStatusCountsAndLowStock() throws Exception {
        String name = "NPK stats " + System.nanoTime();
        long p = product(name, 6);
        long c = customer();
        String filter = "$.lowStock[?(@.name=='" + name + "')]";

        String start = stats();
        int moi = count(start, "$.ordersByStatus.MOI");
        int huy = count(start, "$.ordersByStatus.HUY");
        org.junit.jupiter.api.Assertions.assertEquals(0, ((java.util.List<?>) JsonPath.read(start, filter)).size());

        String r = mvc.perform(post("/api/orders").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"customerId\":" + c + ",\"items\":[{\"productId\":" + p + ",\"qty\":3}]}"))
            .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        long order = idOf(r);

        String created = stats();
        org.junit.jupiter.api.Assertions.assertEquals(moi + 1, count(created, "$.ordersByStatus.MOI"));
        org.junit.jupiter.api.Assertions.assertEquals(huy, count(created, "$.ordersByStatus.HUY"));
        org.junit.jupiter.api.Assertions.assertEquals(1, ((java.util.List<?>) JsonPath.read(created, filter)).size());
        java.util.List<?> stocks = JsonPath.read(created, filter + ".stockQty");
        org.junit.jupiter.api.Assertions.assertEquals(3, ((Number) stocks.get(0)).intValue());

        mvc.perform(post("/api/orders/" + order + "/status").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"HUY\"}")).andExpect(status().isOk());

        String cancelled = stats();
        org.junit.jupiter.api.Assertions.assertEquals(moi, count(cancelled, "$.ordersByStatus.MOI"));
        org.junit.jupiter.api.Assertions.assertEquals(huy + 1, count(cancelled, "$.ordersByStatus.HUY"));
        org.junit.jupiter.api.Assertions.assertEquals(0, ((java.util.List<?>) JsonPath.read(cancelled, filter)).size());
    }
}
