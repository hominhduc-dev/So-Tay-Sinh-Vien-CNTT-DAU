package vn.tangthu.account.service;

import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.stereotype.Component;

/** Đếm lần xác thực sai theo tài khoản trong vòng đời server. */
@Component
public class LoginAttemptTracker {
    private final ConcurrentHashMap<UUID, AtomicInteger> failures = new ConcurrentHashMap<>();

    public int failed(UUID userId) {
        return failures.computeIfAbsent(userId, ignored -> new AtomicInteger()).incrementAndGet();
    }

    public void reset(UUID userId) {
        failures.remove(userId);
    }
}
