package com.fertilizer.backend.auth;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import tools.jackson.databind.json.JsonMapper;

/**
 * Xác thực Google ID token bằng endpoint tokeninfo chính thức của Google.
 * Không thêm thư viện ngoài để giữ ảnh Docker backend gọn nhẹ (512 MB RAM trên Render Free).
 * Luôn kiểm tra nghiêm ngặt: aud khớp GOOGLE_CLIENT_ID, iss hợp lệ, email_verified=true và chưa hết hạn.
 */
@Component
public class HttpGoogleTokenVerifier implements GoogleTokenVerifier {

    private static final Set<String> VALID_ISSUERS = Set.of("accounts.google.com", "https://accounts.google.com");
    private static final String TOKENINFO_URL = "https://oauth2.googleapis.com/tokeninfo?id_token=";

    private final String clientId;
    private final JsonMapper mapper;
    private final HttpClient http;

    public HttpGoogleTokenVerifier(
            @Value("${app.google.client-id:}") String clientId,
            JsonMapper mapper) {
        this.clientId = clientId == null ? "" : clientId.trim();
        this.mapper = mapper;
        this.http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(6)).build();
    }

    @Override
    public boolean isConfigured() {
        return !clientId.isEmpty();
    }

    @Override
    public Optional<GoogleIdentity> verify(String idToken) {
        if (!isConfigured() || idToken == null || idToken.isBlank() || idToken.length() > 4096) {
            return Optional.empty();
        }
        try {
            String encoded = URLEncoder.encode(idToken.trim(), StandardCharsets.UTF_8);
            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(TOKENINFO_URL + encoded))
                    .timeout(Duration.ofSeconds(8))
                    .GET()
                    .build();
            HttpResponse<String> res = http.send(req, HttpResponse.BodyHandlers.ofString());
            if (res.statusCode() != 200) {
                return Optional.empty();
            }
            Map<?, ?> claims = mapper.readValue(res.body(), Map.class);
            return parseClaims(claims, clientId, Instant.now());
        } catch (Exception e) {
            return Optional.empty();
        }
    }

    static Optional<GoogleIdentity> parseClaims(Map<?, ?> claims, String expectedClientId, Instant now) {
        if (claims == null || expectedClientId == null || expectedClientId.isBlank()) {
            return Optional.empty();
        }
        String aud = str(claims.get("aud"));
        String iss = str(claims.get("iss"));
        String sub = str(claims.get("sub"));
        String email = str(claims.get("email"));
        String name = str(claims.get("name"));
        boolean verified = "true".equalsIgnoreCase(str(claims.get("email_verified")))
                || Boolean.TRUE.equals(claims.get("email_verified"));
        long exp = parseLong(claims.get("exp"));

        if (!expectedClientId.equals(aud)
                || !VALID_ISSUERS.contains(iss)
                || !verified
                || sub.isEmpty()
                || email.isEmpty()
                || exp <= now.getEpochSecond()) {
            return Optional.empty();
        }
        String displayName = name.isEmpty() ? email.split("@")[0] : name;
        return Optional.of(new GoogleIdentity(sub, email.toLowerCase(), displayName, true));
    }

    private static String str(Object o) {
        return o == null ? "" : o.toString().trim();
    }

    private static long parseLong(Object o) {
        try {
            return o == null ? 0L : Long.parseLong(o.toString().trim());
        } catch (NumberFormatException e) {
            return 0L;
        }
    }
}
