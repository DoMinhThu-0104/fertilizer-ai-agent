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
import org.springframework.security.web.authentication.www.BasicAuthenticationFilter;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;

import com.fertilizer.backend.auth.ApiTokenService;
import com.fertilizer.backend.auth.BearerTokenFilter;

/**
 * Đăng nhập theo phiên (POST /api/auth/login hoặc form /api/login, cookie JSESSIONID),
 * Bearer token do backend cấp cho proxy của web (SEC-04), và Google ID token (AUTH-01).
 * Phiên dùng cookie nên bắt buộc CSRF; yêu cầu mang tiêu đề Authorization (Bearer/Basic) miễn CSRF.
 * Vai: STAFF (xem, cấp mã liên kết, trả lời khách), MANAGER (thêm quyền duyệt, quản trị).
 */
@Configuration
@EnableWebSecurity
public class SecurityConfig {

    static final String WEBHOOK_PATH = "/webhooks/facebook";
    static final String HEALTH_PATH = "/api/health";
    static final String HEALTH_LIVE_PATH = "/api/health/live";

    @Bean
    PasswordEncoder passwordEncoder() {
        return PasswordEncoderFactories.createDelegatingPasswordEncoder();
    }

    @Bean
    AuthenticationManager authenticationManager(AuthenticationConfiguration configuration) throws Exception {
        return configuration.getAuthenticationManager();
    }

    @Bean
    SecurityFilterChain filterChain(HttpSecurity http, ApiTokenService tokenService) throws Exception {
        http
            .csrf(csrf -> csrf
                .csrfTokenRepository(CookieCsrfTokenRepository.withHttpOnlyFalse())
                .ignoringRequestMatchers(request -> request.getRequestURI().equals(WEBHOOK_PATH)
                        || request.getRequestURI().equals("/api/login")
                        || request.getRequestURI().equals("/api/auth/login")
                        || request.getRequestURI().equals("/api/auth/register")
                        || request.getRequestURI().equals("/api/auth/google")
                        || request.getHeader("Authorization") != null))
            .authorizeHttpRequests(auth -> auth
                .requestMatchers(WEBHOOK_PATH, HEALTH_PATH, HEALTH_LIVE_PATH).permitAll()
                .requestMatchers("/api/auth/register", "/api/auth/login", "/api/auth/google").permitAll()
                .requestMatchers("/api/auth/pending", "/api/auth/users/**").hasRole("MANAGER")
                .requestMatchers("/api/approvals/*/decide").hasRole("MANAGER")
                .requestMatchers("/api/audit/**").hasRole("MANAGER")
                .requestMatchers(HttpMethod.POST, "/api/products", "/api/products/*/update", "/api/customers/*/update").hasRole("MANAGER")
                .requestMatchers(HttpMethod.POST, "/api/knowledge", "/api/knowledge/*/update", "/api/knowledge/*/delete", "/api/bot-settings").hasRole("MANAGER")
                .requestMatchers("/api/customers/*/link-code").hasAnyRole("STAFF", "MANAGER")
                .requestMatchers(HttpMethod.GET, "/api/portal/customers", "/api/portal/customers/*")
                    .hasAnyRole("STAFF", "MANAGER", "ADMIN")
                .requestMatchers("/api/portal/**").denyAll()
                .requestMatchers(HttpMethod.POST, "/api/handoffs/*/reply").hasAnyRole("STAFF", "MANAGER")
                .requestMatchers(HttpMethod.POST, "/api/conversations/*/takeover", "/api/conversations/*/retry")
                    .hasAnyRole("STAFF", "MANAGER")
                .anyRequest().authenticated())
            .addFilterBefore(new BearerTokenFilter(tokenService), BasicAuthenticationFilter.class)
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
