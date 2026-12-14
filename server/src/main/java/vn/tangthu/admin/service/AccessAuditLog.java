package vn.tangthu.admin.service;

import java.time.Instant;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedDeque;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.stereotype.Component;
import vn.tangthu.admin.dto.AccessLogEntry;

@Component
public class AccessAuditLog {
    private static final int CAPACITY = 1000;
    private final ConcurrentLinkedDeque<AccessLogEntry> entries = new ConcurrentLinkedDeque<>();
    private final AtomicInteger size = new AtomicInteger();

    public void record(String clientIp, String account, String role, String action, String result, String detail) {
        entries.addFirst(new AccessLogEntry(Instant.now(), clientIp, account, role, action, result, detail));
        if (size.incrementAndGet() > CAPACITY) {
            entries.pollLast();
            size.decrementAndGet();
        }
    }

    public List<AccessLogEntry> latest(int limit) {
        return entries.stream().limit(Math.max(1, Math.min(limit, 500))).toList();
    }
}
