package vn.tangthu.admin.service;

import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.tangthu.common.dto.PageResponse;
import vn.tangthu.account.dto.UserDto;
import vn.tangthu.common.exception.ApiException;
import vn.tangthu.account.model.Role;
import vn.tangthu.account.model.User;
import vn.tangthu.account.repository.UserRepository;
import vn.tangthu.account.service.LoginAttemptTracker;

/** M4 · Quản trị tài khoản: UC14, UC15, UC16. */
@Service
public class AdminService {
    private final UserRepository users;
    private final LoginAttemptTracker loginAttempts;

    public AdminService(UserRepository users, LoginAttemptTracker loginAttempts) {
        this.users = users;
        this.loginAttempts = loginAttempts;
    }

    /** UC14 */
    @Transactional(readOnly = true)
    public PageResponse<UserDto> search(String q, Pageable pageable) {
        String k = q == null ? "" : q.trim();
        Page<User> page = k.isEmpty()
                ? users.findAll(pageable)
                : users.findByCodeContainingIgnoreCaseOrEmailContainingIgnoreCaseOrFullNameContainingIgnoreCase(
                        k, k, k, pageable);
        return PageResponse.of(page, UserDto::of);
    }

    /** UC15 (active) và UC16 (role). BR04: không thao tác lên chính mình. */
    @Transactional
    public UserDto update(UUID actorId, UUID targetId, Boolean active, Role role) {
        if (active == null && role == null) {
            throw ApiException.validation("Cần ít nhất một trường: active hoặc role.");
        }
        if (actorId.equals(targetId)) {
            throw ApiException.badRequest("SELF_MODIFICATION", "Không được tự khóa hay tự đổi vai của chính mình.");
        }
        User u = users.findById(targetId)
                .orElseThrow(() -> ApiException.notFound("USER_NOT_FOUND", "Không tìm thấy tài khoản."));
        if (active != null) {
            u.setActive(active);
            if (active) loginAttempts.reset(u.getId());
        }
        if (role != null) {
            u.assignRole(role);
        }
        return UserDto.of(u);
    }
}
