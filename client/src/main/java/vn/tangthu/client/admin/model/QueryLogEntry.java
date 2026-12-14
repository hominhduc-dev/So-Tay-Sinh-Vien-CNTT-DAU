package vn.tangthu.client.admin.model;

import java.time.Instant;

public record QueryLogEntry(Instant time, String action, String operation, String tables,
                            String outcome, double durationMs) {}
