package com.fertilizer.backend.auth;

import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/** Tạo sẵn tài khoản admin (MANAGER) và staff (STAFF) nếu chưa có. Mật khẩu lấy từ cấu hình; nếu trống thì ngẫu nhiên và ghi ra nhật ký một lần. */
@Component
public class BootstrapAccounts implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(BootstrapAccounts.class);

    private final AccountService accounts;
    private final String managerPassword;
    private final String staffPassword;

    public BootstrapAccounts(AccountService accounts,
                             @Value("${app.manager.password:}") String managerPassword,
                             @Value("${app.staff.password:}") String staffPassword) {
        this.accounts = accounts;
        this.managerPassword = managerPassword;
        this.staffPassword = staffPassword;
    }

    @Override
    public void run(ApplicationArguments args) {
        seed("admin", "Quản lý", "MANAGER", managerPassword);
        seed("staff", "Nhân viên", "STAFF", staffPassword);
    }

    private void seed(String username, String fullName, String role, String configured) {
        if (accounts.find(username).isPresent()) {
            return;
        }
        String password = configured;
        if (password == null || password.isBlank()) {
            password = UUID.randomUUID().toString();
            log.warn("Chưa cấu hình mật khẩu cho '{}'; mật khẩu ngẫu nhiên cho tài khoản mới tạo: {}", username, password);
        }
        accounts.ensureActive(username, password, fullName, role);
    }
}
