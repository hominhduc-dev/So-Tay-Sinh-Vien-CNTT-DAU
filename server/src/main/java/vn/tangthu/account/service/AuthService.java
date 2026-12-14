package vn.tangthu.account.service;

import java.util.UUID;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.tangthu.common.config.AppProperties;
import vn.tangthu.account.dto.UserDto;
import vn.tangthu.common.exception.ApiException;
import vn.tangthu.account.model.User;
import vn.tangthu.account.model.Role;
import vn.tangthu.account.repository.UserRepository;
import vn.tangthu.common.security.JwtService;

/** M1 · Tài khoản: UC01, UC03, UC04. UC02 (đăng xuất): client bỏ token và đóng kết nối TCP. */
@Service
public class AuthService {
    private static final String BAD_LOGIN = "Thông tin đăng nhập không đúng.";
    private static final String LOCKED_LOGIN = "Tài khoản đã bị khóa do đăng nhập sai quá 5 lần. Vui lòng liên hệ quản trị viên để mở khóa.";

    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final JwtService jwt;
    private final String department;
    private final LoginAttemptTracker attempts;
    private final AccountLockService accountLocks;

    public AuthService(UserRepository users, PasswordEncoder encoder, JwtService jwt, AppProperties props,
                       LoginAttemptTracker attempts, AccountLockService accountLocks) {
        this.users = users;
        this.encoder = encoder;
        this.jwt = jwt;
        this.department = props.department();
        this.attempts = attempts;
        this.accountLocks = accountLocks;
    }

    public record LoginResult(String token, UserDto user) {}

    /** UC01. Mọi lý do thất bại trả cùng một thông báo để không lộ tài khoản nào tồn tại. */
    @Transactional
    public LoginResult login(String login, String password) {
        User u = users.findByLogin(login.trim())
                .filter(x -> department.equalsIgnoreCase(x.getDepartment()))
                .orElseThrow(() -> ApiException.unauthorized(BAD_LOGIN));
        if (!u.isActive()) throw ApiException.unauthorized(LOCKED_LOGIN);
        if (!encoder.matches(password, u.getPasswordHash())) {
            if (u.getRole() == Role.SYSTEM_ADMIN) {
                throw ApiException.unauthorized(BAD_LOGIN);
            }
            if (attempts.failed(u.getId()) >= 5) {
                accountLocks.lock(u.getId());
                throw ApiException.unauthorized(LOCKED_LOGIN);
            }
            throw ApiException.unauthorized(BAD_LOGIN);
        }
        attempts.reset(u.getId());
        return new LoginResult(jwt.issue(u.getId()), UserDto.of(u));
    }

    /** UC03 */
    @Transactional(readOnly = true)
    public UserDto me(UUID userId) {
        return users.findById(userId).map(UserDto::of)
                .orElseThrow(() -> ApiException.unauthorized("Cần đăng nhập."));
    }

    /** UC04 */
    @Transactional
    public void changePassword(UUID userId, String current, String next) {
        User u = users.findById(userId).orElseThrow(() -> ApiException.unauthorized("Cần đăng nhập."));
        if (!encoder.matches(current, u.getPasswordHash())) {
            throw new ApiException("WRONG_PASSWORD", "Mật khẩu hiện tại không đúng.");
        }
        u.changePassword(encoder.encode(next));
    }
}
