package vn.tangthu.account.service;

import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import vn.tangthu.account.repository.UserRepository;

@Service
public class AccountLockService {
    private final UserRepository users;

    public AccountLockService(UserRepository users) {
        this.users = users;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void lock(UUID userId) {
        users.findById(userId).ifPresent(user -> user.setActive(false));
    }
}
