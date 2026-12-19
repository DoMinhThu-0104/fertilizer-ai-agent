package com.fertilizer.backend.auth;

import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/** Tạo sẵn tài khoản admin (MANAGER) và staff (STAFF) nếu chưa có. Mật khẩu lấy từ cấu hình; nếu trống thì ngẫu nhiên và KHÔNG ghi ra nhật ký. */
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
            // Không ghi mật khẩu ra nhật ký: tài khoản được tạo với mật khẩu ngẫu nhiên không ai biết.
            // Đặt APP_ADMIN_PASSWORD / APP_STAFF_PASSWORD (hoặc dùng đăng ký + duyệt) để đăng nhập được.
            password = UUID.randomUUID().toString();
            log.warn("Chưa cấu hình mật khẩu cho '{}'; tài khoản được tạo với mật khẩu ngẫu nhiên không ghi ra nhật ký. "
                    + "Hãy đặt biến môi trường mật khẩu trước khi chạy lần đầu trên CSDL mới.", username);
        }
        accounts.ensureActive(username, password, fullName, role);
    }
}
