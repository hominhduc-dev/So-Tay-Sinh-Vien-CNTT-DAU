package vn.tangthu.admin.service;

import java.time.Instant;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedDeque;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.stereotype.Component;
import vn.tangthu.admin.dto.QueryLogEntry;

/** Nhật ký vận hành gần đây; giới hạn trong bộ nhớ để tránh ghi dữ liệu nhạy cảm vào DB/log. */
@Component
public class QueryAuditLog {
    private static final int CAPACITY = 500;
    private final ConcurrentLinkedDeque<QueryLogEntry> entries = new ConcurrentLinkedDeque<>();
    private final AtomicInteger size = new AtomicInteger();

    public void record(String action, String operation, String tables, String outcome, double durationMs) {
        entries.addFirst(new QueryLogEntry(Instant.now(), action, operation, tables, outcome, durationMs));
        if (size.incrementAndGet() > CAPACITY) {
            entries.pollLast();
            size.decrementAndGet();
        }
    }

    public List<QueryLogEntry> latest(int limit) {
        return entries.stream().limit(Math.max(1, Math.min(limit, 200))).toList();
    }
}
