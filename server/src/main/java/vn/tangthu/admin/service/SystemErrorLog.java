package vn.tangthu.admin.service;

import java.time.Instant;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedDeque;
import java.util.concurrent.atomic.AtomicInteger;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import vn.tangthu.admin.dto.SystemErrorEntry;

/**
 * Nhật ký lỗi hệ thống, nguồn của tab "Giám sát lỗi" ở màn hình quản trị.
 *
 * <p>Mỗi lỗi được giữ trong bộ nhớ (300 bản ghi gần nhất) cho tab đó, đồng thời ghi một dòng WARN
 * qua logger {@value #LOGGER_NAME}. logback-spring.xml chép mọi dòng WARN/ERROR sang tệp
 * {@code system-errors.log}, để lệnh {@code scripts/server-check-error} theo dõi lỗi ở một
 * terminal riêng.
 */
@Component
public class SystemErrorLog {
    public static final String LOGGER_NAME = "tangthu.system-error";
    private static final Logger log = LoggerFactory.getLogger(LOGGER_NAME);
    private static final int CAPACITY = 300;
    private final ConcurrentLinkedDeque<SystemErrorEntry> entries = new ConcurrentLinkedDeque<>();
    private final AtomicInteger size = new AtomicInteger();

    public void record(String clientIp, String action, String code, String message) {
        SystemErrorEntry entry = new SystemErrorEntry(Instant.now(), clientIp, category(code), action, code, message);
        entries.addFirst(entry);
        if (size.incrementAndGet() > CAPACITY) {
            entries.pollLast();
            size.decrementAndGet();
        }
        // Cùng các cột với tab Giám sát lỗi: Loại | IP client | Thao tác | Mã lỗi | Nội dung
        log.warn("[LỖI HT ] {} | {} | {} | {} | {}", entry.category(), entry.clientIp(), entry.action(),
                entry.code(), entry.message());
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
