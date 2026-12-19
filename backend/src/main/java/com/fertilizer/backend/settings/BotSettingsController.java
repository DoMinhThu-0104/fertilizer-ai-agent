package com.fertilizer.backend.settings;

import java.security.Principal;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.fertilizer.backend.audit.AuditLog;

/** FE-08: xem cài đặt bot (mọi người đã đăng nhập); đổi chỉ vai MANAGER (xem SecurityConfig), có ghi nhật ký. */
@RestController
@RequestMapping("/api/bot-settings")
public class BotSettingsController {

    public record Body(@NotNull Boolean botEnabled, @NotNull @Min(0) @Max(100) Integer maxDiscountPercent) {}

    private final BotSettingsService settings;
    private final AuditLog audit;

    public BotSettingsController(BotSettingsService settings, AuditLog audit) {
        this.settings = settings;
        this.audit = audit;
    }

    @GetMapping
    public BotSettingsService.Settings get() {
        return settings.current();
    }

    @PostMapping
    public BotSettingsService.Settings save(@RequestBody @Valid Body b, Principal who) {
        BotSettingsService.Settings saved = settings.save(b.botEnabled(), b.maxDiscountPercent());
        audit.record(who.getName(), "BOT_SETTING_CHANGED", "bot-settings",
                "bot_enabled=" + saved.botEnabled() + ", max_discount_percent=" + saved.maxDiscountPercent());
        return saved;
    }
}
