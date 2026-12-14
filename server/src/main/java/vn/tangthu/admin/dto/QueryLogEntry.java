package vn.tangthu.admin.dto;

import java.time.Instant;

/** Một thao tác CSDL phát sinh từ action nghiệp vụ, không chứa SQL hay dữ liệu tham số. */
public record QueryLogEntry(Instant time, String action, String operation, String tables,
                            String outcome, double durationMs) {}
