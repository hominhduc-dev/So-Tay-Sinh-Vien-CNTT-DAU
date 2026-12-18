package vn.tangthu.rag;

import java.util.List;
import java.util.UUID;

public final class RagTypes {
    private RagTypes() {}
    record Passage(int page, String text) {}
    record Match(UUID documentId, String title, int page, String text) {}
    public record Citation(UUID documentId, String title, int page, String excerpt) {}
    public record Reply(String status, String answer, List<Citation> citations) {}
    public record IndexJob(UUID id, String status, int chunks, String message) {}
}
