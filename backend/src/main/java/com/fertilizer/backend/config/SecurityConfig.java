package com.fertilizer.backend.config;

import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;

/**
 * Đăng nhập theo phiên (POST /api/login, cookie JSESSIONID) và Basic cho máy chủ proxy của web.
 * Phiên dùng cookie nên bắt buộc CSRF; yêu cầu mang tiêu đề Authorization (Basic) không dùng cookie nên miễn CSRF.
 * Vai: STAFF (xem, cấp mã liên kết), MANAGER (thêm quyền duyệt).
 */
@Configuration
@EnableWebSecurity
public class SecurityConfig {

    static final String WEBHOOK_PATH = "/webhooks/facebook";
    private static final Logger log = LoggerFactory.getLogger(SecurityConfig.class);

    @Bean
    PasswordEncoder passwordEncoder() {
        return PasswordEncoderFactories.createDelegatingPasswordEncoder();
    }

    @Bean
    UserDetailsService users(PasswordEncoder encoder,
                             @Value("${app.manager.password:}") String managerPassword,
                             @Value("${app.staff.password:}") String staffPassword) {
        return new InMemoryUserDetailsManager(
                User.withUsername("admin").password(encoder.encode(secret("admin", managerPassword))).roles("MANAGER", "STAFF").build(),
                User.withUsername("staff").password(encoder.encode(secret("staff", staffPassword))).roles("STAFF").build());
    }

    private static String secret(String user, String configured) {
        if (configured != null && !configured.isBlank()) {
            return configured;
        }
        String generated = UUID.randomUUID().toString();
        log.warn("Chưa cấu hình mật khẩu cho '{}'; dùng mật khẩu ngẫu nhiên cho lần chạy này: {}", user, generated);
        return generated;
    }

    @Bean
    SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
            .csrf(csrf -> csrf
                .csrfTokenRepository(CookieCsrfTokenRepository.withHttpOnlyFalse())
                .ignoringRequestMatchers(request -> request.getRequestURI().equals(WEBHOOK_PATH)
                        || request.getRequestURI().equals("/api/login")
                        || request.getHeader("Authorization") != null))
            .authorizeHttpRequests(auth -> auth
                .requestMatchers(WEBHOOK_PATH).permitAll()
                .requestMatchers("/api/approvals/*/decide").hasRole("MANAGER")
                .requestMatchers("/api/customers/*/link-code").hasAnyRole("STAFF", "MANAGER")
                .anyRequest().authenticated())
            .formLogin(f -> f.loginProcessingUrl("/api/login")
                .successHandler((req, res, a) -> res.setStatus(HttpStatus.OK.value()))
                .failureHandler((req, res, e) -> res.setStatus(HttpStatus.UNAUTHORIZED.value())))
            .logout(l -> l.logoutUrl("/api/logout")
                .logoutSuccessHandler((req, res, a) -> res.setStatus(HttpStatus.OK.value())))
            .exceptionHandling(e -> e.authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)))
            .httpBasic(Customizer.withDefaults());
        return http.build();
    }
}
