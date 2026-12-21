package com.fertilizer.backend.portal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import javax.sql.DataSource;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/** Cổng khách chế độ nhân viên: phân quyền, dữ liệu đúng theo customerId, ghi nhật ký xem. Mỗi test tự hoàn tác. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class StaffPortalApiTest {

    @Autowired MockMvc mvc;
    @Autowired DataSource dataSource;
    JdbcClient jdbc;
    long a;
    long b;
    long convA;
    String tag;

    private long customer(String name, long debt) {
        return jdbc.sql("INSERT INTO customer(display_name, debt_vnd) VALUES (:n, :d) RETURNING id")
                .param("n", name).param("d", debt).query(Long.class).single();
    }

    private void order(long customer, long total, String status) {
        jdbc.sql("INSERT INTO sales_order(customer_id, status, total_vnd) VALUES (:c, :s, :t)")
                .param("c", customer).param("s", status).param("t", total).update();
    }

    @BeforeEach
    void seed() {
        jdbc = JdbcClient.create(dataSource);
        tag = Long.toString(System.nanoTime());
        a = customer("Đại lý Thử Nghiệm " + tag, 12_000_000);
        b = customer("Cửa hàng Khác " + tag, 99_000_000);
        order(a, 1_111_000, "DANG_GIAO");
        order(b, 2_222_000, "MOI");
        order(b, 3_333_000, "DA_GIAO");
        jdbc.sql("INSERT INTO customer_link(customer_id, page_id, sender_id) VALUES (:c, 'page-t', :s)")
                .param("c", a).param("s", "psid-" + tag).update();
        convA = jdbc.sql("INSERT INTO conversation(page_id, sender_id) VALUES ('page-t', :s) RETURNING id")
                .param("s", "psid-" + tag).query(Long.class).single();
    }

    @Test
    void anonymousIsBlocked() throws Exception {
        mvc.perform(get("/api/portal/customers")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/portal/customers/" + a)).andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(username = "khach-la", roles = "USER")
    void roleBelowStaffIsForbidden() throws Exception {
        mvc.perform(get("/api/portal/customers")).andExpect(status().isForbidden());
        mvc.perform(get("/api/portal/customers/" + a)).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "nv-portal", roles = "STAFF")
    void staffCanSearchCustomersByNameWithoutAccents() throws Exception {
        mvc.perform(get("/api/portal/customers").param("q", "dai ly thu nghiem " + tag))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$", hasSize(1)))
            .andExpect(jsonPath("$[0].id").value(a))
            .andExpect(jsonPath("$[0].name").value("Đại lý Thử Nghiệm " + tag))
            .andExpect(jsonPath("$[0].debtVnd").doesNotExist());
    }

    @Test
    @WithMockUser(username = "nv-portal", roles = "STAFF")
    void viewShowsOnlyThatCustomersData() throws Exception {
        mvc.perform(get("/api/portal/customers/" + a))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.customer.id").value(a))
            .andExpect(jsonPath("$.debtVnd").value(12_000_000))
            .andExpect(jsonPath("$.creditLimitVnd").value(nullValue()))
            .andExpect(jsonPath("$.orders", hasSize(1)))
            .andExpect(jsonPath("$.orders[0].totalVnd").value(1_111_000))
            .andExpect(jsonPath("$.conversationId").value(convA))
            .andExpect(content().string(not(containsString("psid-"))));

        mvc.perform(get("/api/portal/customers/" + b))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.debtVnd").value(99_000_000))
            .andExpect(jsonPath("$.orders", hasSize(2)))
            .andExpect(jsonPath("$.orders[*].totalVnd", not(org.hamcrest.Matchers.hasItem(1_111_000))))
            .andExpect(jsonPath("$.conversationId").value(nullValue()));
    }

    @Test
    @WithMockUser(username = "nv-portal", roles = "STAFF")
    void unknownCustomerIs404() throws Exception {
        mvc.perform(get("/api/portal/customers/999999999")).andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser(username = "nv-portal", roles = "STAFF")
    void eachViewIsAudited() throws Exception {
        mvc.perform(get("/api/portal/customers/" + a)).andExpect(status().isOk());
        var rows = jdbc.sql("SELECT actor, detail FROM audit_log WHERE action = 'PORTAL_VIEWED' AND subject = :s")
                .param("s", "customer:" + a)
                .query((rs, i) -> new String[] {rs.getString("actor"), rs.getString("detail")}).list();
        assertThat(rows).hasSize(1);
        assertThat(rows.get(0)[0]).isEqualTo("nv-portal");
        assertThat(rows.get(0)[1]).isNull();
    }

    @Test
    @WithMockUser(username = "nv-portal", roles = "MANAGER")
    void portalIsReadOnly() throws Exception {
        mvc.perform(post("/api/portal/customers/" + a).with(csrf())).andExpect(status().isForbidden());
    }
}
