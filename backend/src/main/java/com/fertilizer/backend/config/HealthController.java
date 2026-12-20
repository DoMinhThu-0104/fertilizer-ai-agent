package com.fertilizer.backend.config;

import java.util.Map;

import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * DEP-01: endpoint kiểm tra tình trạng sống nhẹ, công khai, không trả thông tin nội bộ.
 * - /api/health: trạng thái ứng dụng (giữ nguyên hợp đồng {"status":"UP"}).
 * - /api/health/live: liveness probe không chạm DB để Render không đánh thức Neon vô ích.
 */
@RestController
public class HealthController {

    @GetMapping(path = SecurityConfig.HEALTH_PATH, produces = MediaType.APPLICATION_JSON_VALUE)
    public Map<String, String> health() {
        return Map.of("status", "UP");
    }

    @GetMapping(path = SecurityConfig.HEALTH_LIVE_PATH, produces = MediaType.APPLICATION_JSON_VALUE)
    public Map<String, String> live() {
        return Map.of("status", "UP");
    }
}
