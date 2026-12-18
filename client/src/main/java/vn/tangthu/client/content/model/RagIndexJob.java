package vn.tangthu.client.content.model;

import java.util.UUID;

public record RagIndexJob(UUID id, String status, int chunks, String message) {}
