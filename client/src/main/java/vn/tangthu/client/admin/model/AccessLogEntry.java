package vn.tangthu.client.admin.model;

import java.time.Instant;

public record AccessLogEntry(Instant time, String clientIp, String account, String role,
                             String action, String result, String detail) {}
