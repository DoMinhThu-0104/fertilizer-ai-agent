package com.fertilizer.backend.llm;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import tools.jackson.databind.json.JsonMapper;

/** Máy chủ MCP giả trả lời đúng kiểu của HoaBien: luồng SSE, có mã phiên. */
class HoaBienMcpClientTest {

    private final JsonMapper mapper = JsonMapper.builder().build();
    private HttpServer server;
    private final List<String> methods = new ArrayList<>();
    private final AtomicInteger sessions = new AtomicInteger();
    private volatile String liveSession;
    private volatile boolean expireOnce;
    private volatile String lastAuth;

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/mcp", this::handle);
        server.start();
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    private HoaBienMcpClient client() {
        return new HoaBienMcpClient("http://127.0.0.1:" + server.getAddress().getPort() + "/mcp", 5, mapper);
    }

    @Test
    void guiKhoaKhiCoCauHinh() {
        String url = "http://127.0.0.1:" + server.getAddress().getPort() + "/mcp";
        new HoaBienMcpClient(url, 5, " khoa-thu ", mapper).tuVan("giá bao nhiêu", "p");
        assertEquals("Bearer khoa-thu", lastAuth);
        client().tuVan("giá bao nhiêu", "p");
        assertEquals(null, lastAuth);
    }

    @SuppressWarnings("unchecked")
    private void handle(HttpExchange ex) throws IOException {
        Map<String, Object> msg = mapper.readValue(new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8), Map.class);
        String method = String.valueOf(msg.get("method"));
        methods.add(method);
        lastAuth = ex.getRequestHeaders().getFirst("Authorization");
        String sid = ex.getRequestHeaders().getFirst("Mcp-Session-Id");
        if ("initialize".equals(method)) {
            liveSession = "s" + sessions.incrementAndGet();
            ex.getResponseHeaders().add("mcp-session-id", liveSession);
            sse(ex, msg.get("id"), Map.of("protocolVersion", HoaBienMcpClient.PROTOCOL, "capabilities", Map.of()));
            return;
        }
        if ("notifications/initialized".equals(method)) {
            ex.sendResponseHeaders(202, -1);
            ex.close();
            return;
        }
        if (expireOnce || !liveSession.equals(sid)) {
            expireOnce = false;
            liveSession = "het-han";
            ex.sendResponseHeaders(404, -1);
            ex.close();
            return;
        }
        Map<String, Object> params = (Map<String, Object>) msg.get("params");
        Map<String, Object> args = (Map<String, Object>) params.get("arguments");
        String text = mapper.writeValueAsString(Map.of("tra_loi", "Phân gà viên nở Nhật giá 6.400.000đ một tấn ạ.",
                "tinh_huong", "gia_toi_thieu", "phien", args.get("phien")));
        sse(ex, msg.get("id"), Map.of("content", List.of(Map.of("type", "text", "text", text)), "isError", false));
    }

    private void sse(HttpExchange ex, Object id, Map<String, Object> result) throws IOException {
        String body = "event: message\ndata: " + mapper.writeValueAsString(Map.of("jsonrpc", "2.0", "id", id, "result", result)) + "\n\n";
        byte[] b = body.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().add("Content-Type", "text/event-stream");
        ex.sendResponseHeaders(200, b.length);
        ex.getResponseBody().write(b);
        ex.close();
    }

    @Test
    void callsTuVanAfterHandshake() {
        Map<String, Object> kq = client().tuVan("phân gà viên giá sao", "PAGE:khach1");
        assertEquals("Phân gà viên nở Nhật giá 6.400.000đ một tấn ạ.", kq.get("tra_loi"));
        assertEquals("PAGE:khach1", kq.get("phien"));
        assertEquals(List.of("initialize", "notifications/initialized", "tools/call"), methods);
    }

    @Test
    void reusesSessionForNextCall() {
        HoaBienMcpClient c = client();
        c.tuVan("câu 1", "p");
        c.tuVan("câu 2", "p");
        assertEquals(1, sessions.get());
    }

    @Test
    void reopensSessionWhenExpired() {
        HoaBienMcpClient c = client();
        c.tuVan("câu 1", "p");
        expireOnce = true;
        Map<String, Object> kq = c.tuVan("câu 2", "p");
        assertEquals("gia_toi_thieu", kq.get("tinh_huong"));
        assertEquals(2, sessions.get());
    }

    @Test
    void readsPlainJsonAndSse() {
        HoaBienMcpClient c = client();
        assertEquals(Map.of("a", 1), c.readResult("{\"jsonrpc\":\"2.0\",\"id\":1,\"result\":{\"a\":1}}"));
        assertEquals(Map.of("a", 2), c.readResult("event: message\r\ndata: {\"jsonrpc\":\"2.0\",\"id\":1,\"result\":{\"a\":2}}\r\n\r\n"));
    }

    @Test
    void errorMessageBecomesLlmException() {
        LlmException e = assertThrows(LlmException.class,
                () -> client().readResult("{\"jsonrpc\":\"2.0\",\"id\":1,\"error\":{\"code\":-32602,\"message\":\"sai tham số\"}}"));
        assertTrue(e.getMessage().contains("sai tham số"));
    }

    @Test
    void unreachableServerBecomesLlmException() {
        HoaBienMcpClient c = new HoaBienMcpClient("http://127.0.0.1:1/mcp", 2, mapper);
        assertThrows(LlmException.class, () -> c.tuVan("chào", "p"));
    }
}
