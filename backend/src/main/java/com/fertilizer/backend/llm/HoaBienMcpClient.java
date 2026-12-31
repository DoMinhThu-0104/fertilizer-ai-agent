package com.fertilizer.backend.llm;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import tools.jackson.databind.json.JsonMapper;

/**
 * Gọi trợ lý HoaBien qua giao thức MCP, kiểu streamable HTTP.
 * HoaBien là mô hình do nhóm tự train trên Colab (XGBoost và Transformer nhỏ), không dùng mô hình có sẵn.
 * Trình tự: initialize, gửi notifications/initialized, rồi tools/call. Máy chủ có thể trả JSON thường
 * hoặc luồng sự kiện SSE, lớp này đọc được cả hai. Phiên MCP hết hạn thì tự mở lại một lần.
 */
@Component
public class HoaBienMcpClient {

    private static final Logger log = LoggerFactory.getLogger(HoaBienMcpClient.class);
    static final String PROTOCOL = "2025-06-18";

    private final HttpClient http;
    private final URI url;
    private final Duration timeout;
    private final String key;
    private final JsonMapper mapper;
    private final AtomicLong nextId = new AtomicLong(1);
    private volatile String session;

    @Autowired
    public HoaBienMcpClient(@Value("${hoabien.mcp-url:http://127.0.0.1:8002/mcp}") String url,
                            @Value("${hoabien.timeout-seconds:30}") int timeoutSeconds,
                            @Value("${hoabien.key:}") String key,
                            JsonMapper mapper) {
        this.key = key == null ? "" : key.strip();
        this.url = URI.create(url);
        this.timeout = Duration.ofSeconds(timeoutSeconds);
        this.mapper = mapper;
        this.http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    }

    HoaBienMcpClient(String url, int timeoutSeconds, JsonMapper mapper) {
        this(url, timeoutSeconds, "", mapper);
    }

    /** Gọi công cụ tu_van của HoaBien. Kết quả gồm tra_loi, loai, tinh_huong, do_tin, nguon, có thể có phieu_ho_tro. */
    public Map<String, Object> tuVan(String cauHoi, String phien) {
        Map<String, Object> args = new LinkedHashMap<>();
        args.put("cau_hoi", cauHoi);
        args.put("phien", phien);
        return callTool("tu_van", args);
    }

    /** Tên các công cụ HoaBien đang mở, dùng để kiểm tra kết nối. */
    @SuppressWarnings("unchecked")
    public List<String> toolNames() {
        Map<String, Object> result = request("tools/list", Map.of());
        List<Map<String, Object>> tools = (List<Map<String, Object>>) result.getOrDefault("tools", List.of());
        return tools.stream().map(t -> String.valueOf(t.get("name"))).toList();
    }

    @SuppressWarnings("unchecked")
    public Map<String, Object> callTool(String name, Map<String, Object> args) {
        Map<String, Object> result = request("tools/call", Map.of("name", name, "arguments", args));
        if (Boolean.TRUE.equals(result.get("isError"))) {
            throw new LlmException("HoaBien báo lỗi khi chạy công cụ " + name);
        }
        Object structured = result.get("structuredContent");
        if (structured instanceof Map<?, ?> m && !m.isEmpty()) {
            Object inner = m.get("result");
            return (Map<String, Object>) (inner instanceof Map<?, ?> ? inner : m);
        }
        List<Map<String, Object>> content = (List<Map<String, Object>>) result.getOrDefault("content", List.of());
        for (Map<String, Object> part : content) {
            if ("text".equals(part.get("type"))) {
                return mapper.readValue(String.valueOf(part.get("text")), Map.class);
            }
        }
        throw new LlmException("HoaBien không trả nội dung cho công cụ " + name);
    }

    private Map<String, Object> request(String method, Map<String, Object> params) {
        ensureSession();
        try {
            return send(method, params);
        } catch (SessionExpired e) {
            log.info("Phiên MCP với HoaBien hết hạn, mở lại");
            session = null;
            ensureSession();
            return send(method, params);
        }
    }

    private synchronized void ensureSession() {
        if (session != null) {
            return;
        }
        Map<String, Object> params = Map.of(
                "protocolVersion", PROTOCOL,
                "capabilities", Map.of(),
                "clientInfo", Map.of("name", "fertilizer-backend", "version", "1.0"));
        HttpResponse<String> res = post(message(nextId.getAndIncrement(), "initialize", params), null);
        if (res.statusCode() != 200) {
            throw new LlmException("Không mở được phiên MCP với HoaBien, mã " + res.statusCode());
        }
        readResult(res.body());
        String id = res.headers().firstValue("mcp-session-id").orElse("");
        Map<String, Object> note = new LinkedHashMap<>();
        note.put("jsonrpc", "2.0");
        note.put("method", "notifications/initialized");
        post(note, id);
        session = id;
    }

    private Map<String, Object> send(String method, Map<String, Object> params) {
        HttpResponse<String> res = post(message(nextId.getAndIncrement(), method, params), session);
        if (res.statusCode() == 404 || (res.statusCode() == 400 && res.body().contains("ession"))) {
            throw new SessionExpired();
        }
        if (res.statusCode() != 200) {
            throw new LlmException("HoaBien trả mã " + res.statusCode() + " cho " + method);
        }
        return readResult(res.body());
    }

    private HttpResponse<String> post(Map<String, Object> body, String sessionId) {
        HttpRequest.Builder b = HttpRequest.newBuilder(url)
                .timeout(timeout)
                .header("Content-Type", "application/json")
                .header("Accept", "application/json, text/event-stream")
                .header("MCP-Protocol-Version", PROTOCOL)
                .POST(HttpRequest.BodyPublishers.ofString(mapper.writeValueAsString(body), StandardCharsets.UTF_8));
        if (!key.isEmpty()) { // HoaBien chạy trên mạng thì đòi khóa, chạy trên máy thì không cần
            b.header("Authorization", "Bearer " + key);
        }
        if (sessionId != null && !sessionId.isBlank()) {
            b.header("Mcp-Session-Id", sessionId);
        }
        try {
            return http.send(b.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new LlmException("Không kết nối được HoaBien ở " + url, e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new LlmException("Bị ngắt khi gọi HoaBien", e);
        }
    }

    private static Map<String, Object> message(long id, String method, Map<String, Object> params) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("jsonrpc", "2.0");
        m.put("id", id);
        m.put("method", method);
        m.put("params", params);
        return m;
    }

    /** Lấy phần result của thông điệp JSON-RPC, từ JSON thường hoặc từ dòng data: của luồng SSE. */
    @SuppressWarnings("unchecked")
    Map<String, Object> readResult(String body) {
        String json = body.strip();
        if (!json.startsWith("{")) {
            StringBuilder last = new StringBuilder();
            for (String line : body.split("\\r?\\n")) {
                if (line.startsWith("data:")) {
                    last.setLength(0);
                    last.append(line.substring(5).strip());
                }
            }
            json = last.toString();
        }
        if (json.isEmpty()) {
            throw new LlmException("HoaBien trả về rỗng");
        }
        Map<String, Object> msg = mapper.readValue(json, Map.class);
        if (msg.get("error") instanceof Map<?, ?> err) {
            throw new LlmException("HoaBien báo lỗi: " + err.get("message"));
        }
        Object result = msg.get("result");
        return result instanceof Map<?, ?> ? (Map<String, Object>) result : Map.of();
    }

    private static final class SessionExpired extends RuntimeException {
        SessionExpired() {
            super(null, null, false, false);
        }
    }
}
