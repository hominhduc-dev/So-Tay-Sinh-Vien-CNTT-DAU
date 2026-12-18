package vn.tangthu.client.content.controller;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import vn.tangthu.client.common.net.SocketClient;

public class RagGapController {
    private final SocketClient client;

    public RagGapController(SocketClient client) { this.client = client; }

    public record Settings(LocalDate from, LocalDate until, int alertStudents) {}
    public record Gap(UUID id, String topic, long students, long attempts, boolean graduation) {}
    public record Report(LocalDate weekFrom, LocalDate weekUntil, Settings settings, boolean seasonActive,
                         List<Gap> early, List<Gap> weekly) {}
    private record AlertCount(int count) {}

    public Report report() {
        return client.call("rag.gaps.report", null, Report.class);
    }

    public int alertCount() {
        return client.call("rag.gaps.alertCount", null, AlertCount.class).count();
    }

    public Settings configure(String from, String until, int threshold) {
        return client.call("rag.gaps.configure", SocketClient.params("from", from, "until", until,
                "alertStudents", threshold), Settings.class);
    }
}
