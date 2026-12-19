package com.fertilizer.backend.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.Customizer;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;

/**
 * Đăng nhập theo phiên (POST /api/auth/login hoặc form /api/login, cookie JSESSIONID) với tài khoản trong bảng app_user,
 * và Basic cho máy chủ proxy của web.
 * Phiên dùng cookie nên bắt buộc CSRF; yêu cầu mang tiêu đề Authorization (Basic) không dùng cookie nên miễn CSRF.
 * Vai: STAFF (xem, cấp mã liên kết), MANAGER (thêm quyền duyệt).
 */
@Configuration
@EnableWebSecurity
public class SecurityConfig {

    static final String WEBHOOK_PATH = "/webhooks/facebook";
    static final String HEALTH_PATH = "/api/health";

    @Bean
    PasswordEncoder passwordEncoder() {
        return PasswordEncoderFactories.createDelegatingPasswordEncoder();
    }

    @Bean
    AuthenticationManager authenticationManager(AuthenticationConfiguration configuration) throws Exception {
        return configuration.getAuthenticationManager();
    }

    @Bean
    SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
            .csrf(csrf -> csrf
                .csrfTokenRepository(CookieCsrfTokenRepository.withHttpOnlyFalse())
                .ignoringRequestMatchers(request -> request.getRequestURI().equals(WEBHOOK_PATH)
                        || request.getRequestURI().equals("/api/login")
                        || request.getRequestURI().equals("/api/auth/login")
                        || request.getRequestURI().equals("/api/auth/register")
                        || request.getHeader("Authorization") != null))
            .authorizeHttpRequests(auth -> auth
                .requestMatchers(WEBHOOK_PATH, HEALTH_PATH).permitAll()
                .requestMatchers("/api/auth/register", "/api/auth/login").permitAll()
                .requestMatchers("/api/auth/pending", "/api/auth/users/**").hasRole("MANAGER")
                .requestMatchers("/api/approvals/*/decide").hasRole("MANAGER")
                .requestMatchers("/api/audit/**").hasRole("MANAGER")
                .requestMatchers(HttpMethod.POST, "/api/products", "/api/products/*/update", "/api/customers/*/update").hasRole("MANAGER")
                .requestMatchers(HttpMethod.POST, "/api/knowledge", "/api/knowledge/*/update", "/api/knowledge/*/delete", "/api/bot-settings").hasRole("MANAGER")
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
