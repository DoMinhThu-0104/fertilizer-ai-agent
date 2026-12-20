package com.fertilizer.backend.auth;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.fertilizer.backend.audit.AuditLog;

/**
 * Đăng ký, đăng nhập (phiên cookie + Bearer token SEC-04), đăng nhập Google (AUTH-01),
 * đăng xuất thu hồi token, thông tin người dùng, đổi mật khẩu và duyệt tài khoản.
 * Đăng ký, đăng nhập và Google là công khai; phần còn lại cần đăng nhập, duyệt tài khoản cần vai MANAGER.
 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    public record RegisterRequest(
            @NotBlank @Pattern(regexp = "^[A-Za-z0-9._-]{3,30}$", message = "3-30 ký tự: chữ, số, . _ -") String username,
            @NotBlank @Size(max = 72) String password,
            @NotBlank @Size(max = 100) String fullName) {}

    public record LoginRequest(@NotBlank @Size(max = 30) String username, @NotBlank @Size(max = 72) String password) {}

    public record GoogleLoginRequest(@NotBlank @Size(max = 4096) String idToken) {}

    public record ChangePasswordRequest(@NotBlank @Size(max = 72) String oldPassword, @NotBlank @Size(max = 72) String newPassword) {}

    private final AccountService accounts;
    private final AuthenticationManager authManager;
    private final AuditLog audit;
    private final ApiTokenService tokens;
    private final GoogleTokenVerifier google;
    private final HttpSessionSecurityContextRepository contextRepository = new HttpSessionSecurityContextRepository();

    public AuthController(
            AccountService accounts,
            AuthenticationManager authManager,
            AuditLog audit,
            ApiTokenService tokens,
            GoogleTokenVerifier google) {
        this.accounts = accounts;
        this.authManager = authManager;
        this.audit = audit;
        this.tokens = tokens;
        this.google = google;
    }

    @PostMapping("/register")
    public ResponseEntity<Map<String, Object>> register(@Valid @RequestBody RegisterRequest r) {
        if (!AccountService.strongPassword(r.password())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Mật khẩu cần ít nhất 10 ký tự, gồm chữ và số");
        }
        long id = accounts.register(r.username(), r.password(), r.fullName());
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(Map.of("id", id, "status", "PENDING", "message", "Đã đăng ký. Chờ quản lý duyệt trước khi đăng nhập."));
    }

    @PostMapping("/login")
    public Map<String, Object> login(@Valid @RequestBody LoginRequest r, HttpServletRequest request, HttpServletResponse response) {
        String username = AccountService.normalize(r.username());
        Authentication result;
        try {
            result = authManager.authenticate(UsernamePasswordAuthenticationToken.unauthenticated(username, r.password()));
        } catch (LockedException e) {
            throw new ResponseStatusException(HttpStatus.LOCKED, "Tài khoản tạm khóa do nhập sai nhiều lần. Thử lại sau "
                    + AccountService.LOCK_MINUTES + " phút.");
        } catch (DisabledException e) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Tài khoản chưa được kích hoạt");
        } catch (AuthenticationException e) {
            accounts.recordFailure(username);
            audit.record(username, "LOGIN_FAILED", "user:" + username, null);
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Sai tên đăng nhập hoặc mật khẩu");
        }
        accounts.recordSuccess(username);
        request.getSession(true);
        request.changeSessionId();
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(result);
        SecurityContextHolder.setContext(context);
        contextRepository.saveContext(context, request, response);
        ApiTokenService.IssuedToken issued = tokens.issue(username);
        audit.record(username, "LOGIN", "user:" + username, null);
        return withToken(describe(result), issued);
    }

    @PostMapping("/google")
    public ResponseEntity<Map<String, Object>> googleLogin(@Valid @RequestBody GoogleLoginRequest r) {
        if (!google.isConfigured()) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .body(Map.of("error", "Đăng nhập Google chưa được cấu hình trên máy chủ."));
        }
        Optional<GoogleTokenVerifier.GoogleIdentity> verified = google.verify(r.idToken());
        if (verified.isEmpty()) {
            audit.record("google", "LOGIN_GOOGLE_FAILED", "google", null);
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("error", "Xác thực Google không hợp lệ hoặc đã hết hạn."));
        }
        AccountService.Account account = accounts.findOrCreateGooglePending(verified.get());
        if ("PENDING".equals(account.status())) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of(
                    "status", "PENDING",
                    "error", "Tài khoản Google đã được ghi nhận. Chờ quản lý duyệt trước khi đăng nhập."));
        }
        if (!"ACTIVE".equals(account.status())) {
            audit.record(account.username(), "LOGIN_GOOGLE_BLOCKED", "user:" + account.id(), null);
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of(
                    "status", account.status(),
                    "error", "Tài khoản đã bị vô hiệu hóa."));
        }
        if (account.lockedUntil() != null && account.lockedUntil().isAfter(OffsetDateTime.now())) {
            return ResponseEntity.status(HttpStatus.LOCKED).body(Map.of(
                    "error", "Tài khoản tạm khóa. Vui lòng thử lại sau " + AccountService.LOCK_MINUTES + " phút."));
        }
        accounts.recordSuccess(account.username());
        List<String> roles = "MANAGER".equals(account.role()) ? List.of("MANAGER", "STAFF") : List.of("STAFF");
        ApiTokenService.IssuedToken issued = tokens.issue(account.username());
        audit.record(account.username(), "LOGIN_GOOGLE", "user:" + account.id(), null);
        return ResponseEntity.ok(withToken(Map.of("username", account.username(), "roles", roles), issued));
    }

    @PostMapping("/logout")
    public Map<String, Object> logout(HttpServletRequest request, Authentication authentication) {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header != null && header.startsWith("Bearer ")) {
            tokens.revoke(header.substring("Bearer ".length()).trim());
        }
        var session = request.getSession(false);
        if (session != null) {
            session.invalidate();
        }
        if (authentication != null) {
            audit.record(authentication.getName(), "LOGOUT", "user:" + authentication.getName(), null);
        }
        return Map.of("ok", true);
    }

    @GetMapping("/me")
    public Map<String, Object> me(Authentication authentication) {
        return describe(authentication);
    }

    @PostMapping("/password")
    public Map<String, String> changePassword(@Valid @RequestBody ChangePasswordRequest r, Authentication authentication) {
        if (!AccountService.strongPassword(r.newPassword())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Mật khẩu mới cần ít nhất 10 ký tự, gồm chữ và số");
        }
        if (!accounts.changePassword(authentication.getName(), r.oldPassword(), r.newPassword())) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Mật khẩu hiện tại không đúng");
        }
        return Map.of("status", "OK");
    }

    @GetMapping("/pending")
    public List<AccountService.Summary> pending() {
        return accounts.listByStatus("PENDING");
    }

    @PostMapping("/users/{id}/approve")
    public Map<String, String> approve(@PathVariable long id, Authentication authentication) {
        return decide(id, true, authentication);
    }

    @PostMapping("/users/{id}/reject")
    public Map<String, String> reject(@PathVariable long id, Authentication authentication) {
        return decide(id, false, authentication);
    }

    private Map<String, String> decide(long id, boolean approve, Authentication authentication) {
        if (!accounts.decide(id, approve, authentication.getName())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Tài khoản không tồn tại hoặc đã được quyết định");
        }
        return Map.of("status", approve ? "ACTIVE" : "DISABLED");
    }

    private static Map<String, Object> describe(Authentication a) {
        List<String> roles = a.getAuthorities().stream().map(GrantedAuthority::getAuthority)
                .map(s -> s.startsWith("ROLE_") ? s.substring(5) : s).sorted().toList();
        return Map.of("username", a.getName(), "roles", roles);
    }

    private static Map<String, Object> withToken(Map<String, Object> userInfo, ApiTokenService.IssuedToken issued) {
        return Map.of(
                "username", userInfo.get("username"),
                "roles", userInfo.get("roles"),
                "token", issued.token(),
                "expiresAt", issued.expiresAt().toString());
    }
}
