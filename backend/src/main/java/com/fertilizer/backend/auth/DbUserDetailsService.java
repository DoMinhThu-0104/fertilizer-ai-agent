package com.fertilizer.backend.auth;

import java.time.OffsetDateTime;

import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

/** Nạp tài khoản từ bảng app_user. MANAGER cũng có vai STAFF. Tài khoản chưa ACTIVE hoặc đang bị khóa sẽ bị từ chối khi xác thực. */
@Service
public class DbUserDetailsService implements UserDetailsService {

    private final AccountService accounts;

    public DbUserDetailsService(AccountService accounts) {
        this.accounts = accounts;
    }

    @Override
    public UserDetails loadUserByUsername(String username) {
        AccountService.Account a = accounts.find(username)
                .orElseThrow(() -> new UsernameNotFoundException("không có tài khoản"));
        boolean locked = a.lockedUntil() != null && a.lockedUntil().isAfter(OffsetDateTime.now());
        String[] roles = "MANAGER".equals(a.role()) ? new String[] {"MANAGER", "STAFF"} : new String[] {"STAFF"};
        return User.withUsername(a.username()).password(a.passwordHash()).roles(roles)
                .disabled(!"ACTIVE".equals(a.status())).accountLocked(locked).build();
    }
}
