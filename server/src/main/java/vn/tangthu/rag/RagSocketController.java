package vn.tangthu.rag;

import jakarta.annotation.PreDestroy;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import vn.tangthu.account.model.Role;
import vn.tangthu.common.exception.ApiException;
import vn.tangthu.common.socket.SocketController;
import vn.tangthu.common.socket.SocketRequest;
import vn.tangthu.rag.RagTypes.IndexJob;

@Component
class RagSocketController implements SocketController {
    private static final Logger LOG = LoggerFactory.getLogger(RagSocketController.class);
    private final RagService rag;
    private final RagGapService gaps;
    private final boolean enabled;
    private record Entry(UUID actor, UUID document, IndexJob job) {}
    private final Map<UUID, Entry> jobs = new LinkedHashMap<>();
    private final ThreadPoolExecutor worker = new ThreadPoolExecutor(1, 1, 0, TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(4), work -> Thread.ofPlatform().daemon().name("rag-index").unstarted(work));

    RagSocketController(RagService rag, RagGapService gaps, @Value("${rag.enabled}") boolean enabled) {
        this.rag = rag;
        this.gaps = gaps;
        this.enabled = enabled;
    }

    @Override
    public void register(Routes routes) {
        routes.secured("rag.ask", Role.USER, r -> {
            ensureEnabled();
            String q = r.text("question");
            if (q == null || q.isBlank() || q.length() > 1000)
                throw ApiException.validation("Câu hỏi phải có từ 1 đến 1000 ký tự.");
            String question = q.strip();
            return rag.ask(question, embedding -> {
                if (r.me().role() != Role.USER) return;
                try {
                    gaps.record(r.me().id(), question, rag.modelKey(), embedding);
                } catch (RuntimeException error) {
                    // Tracking must not prevent the user from receiving the fail-closed answer.
                    LOG.warn("RAG gap tracking failed: {}", error.getClass().getSimpleName());
                }
            });
        });
        routes.secured("rag.gaps.report", Role.CONTENT_ADMIN, r -> {
            ensureEditor(r);
            return gaps.report();
        });
        routes.secured("rag.gaps.alertCount", Role.CONTENT_ADMIN, r -> {
            ensureEditor(r);
            return Map.of("count", gaps.earlyCount());
        });
        routes.secured("rag.gaps.configure", Role.CONTENT_ADMIN, r -> {
            ensureEditor(r);
            return gaps.configure(date(r.text("from")), date(r.text("until")), r.integer("alertStudents", 3));
        });
        routes.secured("rag.index", Role.CONTENT_ADMIN, r -> {
            ensureEditor(r);
            return queue(r.me().id(), r.uuid("documentId"));
        });
        routes.secured("rag.indexStatus", Role.CONTENT_ADMIN, r -> {
            ensureEditor(r);
            return status(r.me().id(), r.uuid("jobId"));
        });
    }

    private static LocalDate date(String value) {
        if (value == null || value.isBlank()) return null;
        try {
            return LocalDate.parse(value.strip());
        } catch (DateTimeParseException e) {
            throw ApiException.validation("Ngày phải theo dạng YYYY-MM-DD.");
        }
    }

    private void ensureEnabled() {
        if (!enabled) throw new ApiException("RAG_DISABLED", "RAG chưa được bật trên máy chủ.");
    }

    private void ensureEditor(SocketRequest request) {
        ensureEnabled();
        if (request.me().role() != Role.CONTENT_ADMIN)
            throw ApiException.forbidden("Chỉ giáo vụ khoa được thao tác nội dung RAG.");
    }

    private synchronized IndexJob queue(UUID actor, UUID document) {
        for (Entry entry : jobs.values()) {
            if (entry.document.equals(document)
                    && ("QUEUED".equals(entry.job.status()) || "RUNNING".equals(entry.job.status()))) {
                if (entry.actor.equals(actor)) return entry.job;
                throw ApiException.conflict("RAG_INDEX_BUSY", "Tài liệu đang được lập chỉ mục.");
            }
        }
        while (jobs.size() >= 64) {
            var completed = jobs.entrySet().stream()
                    .filter(e -> "DONE".equals(e.getValue().job.status()) || "FAILED".equals(e.getValue().job.status()))
                    .findFirst().orElseThrow();
            jobs.remove(completed.getKey());
        }
        UUID id = UUID.randomUUID();
        var job = new IndexJob(id, "QUEUED", 0, "Đang chờ lập chỉ mục.");
        jobs.put(id, new Entry(actor, document, job));
        try {
            worker.execute(() -> run(id, document));
        } catch (RejectedExecutionException e) {
            jobs.remove(id);
            throw ApiException.conflict("RAG_QUEUE_FULL", "Hàng chờ đã đầy. Hãy thử lại sau.");
        }
        return job;
    }

    private synchronized IndexJob status(UUID actor, UUID id) {
        var entry = jobs.get(id);
        if (entry == null || !entry.actor.equals(actor))
            throw ApiException.notFound("RAG_JOB_NOT_FOUND", "Không tìm thấy lượt lập chỉ mục.");
        return entry.job;
    }

    private synchronized void update(UUID id, String state, int count, String detail) {
        var e = jobs.get(id);
        if (e != null) jobs.put(id, new Entry(e.actor, e.document, new IndexJob(id, state, count, detail)));
    }

    private void run(UUID id, UUID document) {
        update(id, "RUNNING", 0, "Đang đọc PDF và tạo chỉ mục.");
        try {
            int chunks = rag.indexPdf(document);
            update(id, "DONE", chunks, "Đã lập chỉ mục " + chunks + " đoạn.");
        } catch (ApiException e) {
            update(id, "FAILED", 0, e.getMessage());
        } catch (Exception e) {
            LOG.warn("RAG indexing failed: job={} errorType={}", id, e.getClass().getSimpleName());
            update(id, "FAILED", 0, "Không thể lập chỉ mục PDF. Kiểm tra tệp và cấu hình máy chủ.");
        }
    }

    @PreDestroy
    void shutdown() { worker.shutdownNow(); }
}
