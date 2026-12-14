package vn.tangthu.client.admin.model;

import java.time.Instant;

public record SystemErrorEntry(Instant time, String clientIp, String category, String action, String code, String message) {}
