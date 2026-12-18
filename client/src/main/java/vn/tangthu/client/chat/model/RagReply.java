package vn.tangthu.client.chat.model;

import java.util.List;
import java.util.UUID;

public record RagReply(String status, String answer, List<Citation> citations) {
    public record Citation(UUID documentId, String title, int page, String excerpt) {}
}
