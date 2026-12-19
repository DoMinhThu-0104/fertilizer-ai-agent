package com.fertilizer.backend.settings;

import javax.sql.DataSource;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

/** FE-08: cài đặt bot lưu trong bảng bot_setting (bot_enabled, max_discount_percent). */
@Service
public class BotSettingsService {

    public static final String BOT_ENABLED = "bot_enabled";
    public static final String MAX_DISCOUNT = "max_discount_percent";

    public record Settings(boolean botEnabled, int maxDiscountPercent) {}

    private final JdbcClient jdbc;

    public BotSettingsService(DataSource dataSource) {
        this.jdbc = JdbcClient.create(dataSource);
    }

    private String get(String key) {
        return jdbc.sql("SELECT value FROM bot_setting WHERE key = :k").param("k", key)
                .query(String.class).optional().orElse(null);
    }

    /** Thiếu dòng cài đặt thì coi là bật (mặc định của migration V20). */
    public boolean botEnabled() {
        String v = get(BOT_ENABLED);
        return v == null || Boolean.parseBoolean(v);
    }

    public int maxDiscountPercent() {
        String v = get(MAX_DISCOUNT);
        try {
            return v == null ? 0 : Integer.parseInt(v);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    public Settings current() {
        return new Settings(botEnabled(), maxDiscountPercent());
    }

    public Settings save(boolean enabled, int maxDiscountPercent) {
        put(BOT_ENABLED, String.valueOf(enabled));
        put(MAX_DISCOUNT, String.valueOf(maxDiscountPercent));
        return current();
    }

    private void put(String key, String value) {
        jdbc.sql("INSERT INTO bot_setting(key, value) VALUES (:k, :v) ON CONFLICT (key) DO UPDATE SET value = EXCLUDED.value")
                .param("k", key).param("v", value).update();
    }
}
