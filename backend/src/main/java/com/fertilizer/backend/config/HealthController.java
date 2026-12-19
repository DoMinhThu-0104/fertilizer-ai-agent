package com.fertilizer.backend.config;

import java.util.Map;

import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** DEP-01: endpoint kiểm tra tình trạng sống nhẹ, công khai, không trả thông tin nội bộ. */
@RestController
public class HealthController {

    @GetMapping(path = SecurityConfig.HEALTH_PATH, produces = MediaType.APPLICATION_JSON_VALUE)
    public Map<String, String> health() {
        return Map.of("status", "UP");
    }
}
