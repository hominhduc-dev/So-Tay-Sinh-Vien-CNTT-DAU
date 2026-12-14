package vn.tangthu.admin.service;

import java.time.Instant;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedDeque;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.stereotype.Component;
import vn.tangthu.admin.dto.SystemErrorEntry;

@Component
public class SystemErrorLog {
    private static final int CAPACITY = 300;
    private final ConcurrentLinkedDeque<SystemErrorEntry> entries = new ConcurrentLinkedDeque<>();
    private final AtomicInteger size = new AtomicInteger();

    public void record(String clientIp, String action, String code, String message) {
        entries.addFirst(new SystemErrorEntry(Instant.now(), clientIp, category(code), action, code, message));
        if (size.incrementAndGet() > CAPACITY) {
            entries.pollLast();
            size.decrementAndGet();
        }
    }

    public List<SystemErrorEntry> latest(int limit) {
        return entries.stream().limit(Math.max(1, Math.min(limit, 200))).toList();
    }

    private String category(String code) {
        if (code == null) return "Chức năng";
        if (code.startsWith("NETWORK_") || code.startsWith("FRAME_")) return "Mạng";
        if (code.startsWith("DATABASE_")) return "CSDL";
        if (code.startsWith("CLIENT_")) return "Client";
        return "Chức năng";
    }
}
