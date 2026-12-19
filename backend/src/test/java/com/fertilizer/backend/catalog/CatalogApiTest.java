package com.fertilizer.backend.catalog;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/** DATA-01: API sản phẩm, khách, đơn hàng: phân quyền, kiểm tra dữ liệu, trừ và hoàn tồn kho. Mỗi test tự hoàn tác. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class CatalogApiTest {

    @Autowired MockMvc mvc;

    private long idOf(String json) {
        Matcher m = Pattern.compile("\"id\":(\\d+)").matcher(json);
        if (!m.find()) throw new IllegalStateException(json);
        return Long.parseLong(m.group(1));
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
        for (String p : new String[] {"/api/products", "/api/customers", "/api/orders"}) {
            mvc.perform(get(p)).andExpect(status().isUnauthorized());
        }
    }

    @Test
    @WithMockUser(roles = "STAFF")
    void staffCannotCreateProduct() throws Exception {
        mvc.perform(post("/api/products").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"X\",\"unit\":\"bao\",\"priceVnd\":1,\"stockQty\":1}"))
            .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "MANAGER")
    void invalidProductIsRejected() throws Exception {
        mvc.perform(post("/api/products").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"\",\"unit\":\"bao\",\"priceVnd\":-5,\"stockQty\":1}"))
            .andExpect(status().isBadRequest());
    }

    @Test
    @WithMockUser(roles = "MANAGER")
    void orderReducesStockAndCancelRestoresIt() throws Exception {
        String name = "NPK thu " + System.nanoTime();
        long p = product(name, 10);
        long c = customer();
        String r = mvc.perform(post("/api/orders").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"customerId\":" + c + ",\"items\":[{\"productId\":" + p + ",\"qty\":3}]}"))
            .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        long order = idOf(r);
        mvc.perform(get("/api/products").param("q", name)).andExpect(content().string(containsString("\"stockQty\":7")));
        mvc.perform(post("/api/orders/" + order + "/status").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"HUY\"}")).andExpect(status().isOk());
        mvc.perform(get("/api/products").param("q", name)).andExpect(content().string(containsString("\"stockQty\":10")));
    }

    @Test
    @WithMockUser(roles = "MANAGER")
    void orderOverStockIsConflict() throws Exception {
        long p = product("NPK het " + System.nanoTime(), 2);
        long c = customer();
        mvc.perform(post("/api/orders").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"customerId\":" + c + ",\"items\":[{\"productId\":" + p + ",\"qty\":5}]}"))
            .andExpect(status().isConflict());
    }

    @Test
    @WithMockUser(roles = "MANAGER")
    void deliveredOrderCannotBeCancelled() throws Exception {
        long p = product("NPK giao " + System.nanoTime(), 5);
        long c = customer();
        String r = mvc.perform(post("/api/orders").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"customerId\":" + c + ",\"items\":[{\"productId\":" + p + ",\"qty\":1}]}"))
            .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        long o = idOf(r);
        for (String s : new String[] {"DANG_GIAO", "DA_GIAO"}) {
            mvc.perform(post("/api/orders/" + o + "/status").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"status\":\"" + s + "\"}")).andExpect(status().isOk());
        }
        mvc.perform(post("/api/orders/" + o + "/status").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"HUY\"}")).andExpect(status().isConflict());
    }
}
