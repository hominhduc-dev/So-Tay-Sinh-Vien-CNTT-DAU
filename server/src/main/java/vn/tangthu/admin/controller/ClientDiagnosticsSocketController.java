package vn.tangthu.admin.controller;

import java.util.Map;
import org.slf4j.MDC;
import org.springframework.stereotype.Component;
import vn.tangthu.account.model.Role;
import vn.tangthu.admin.service.SystemErrorLog;
import vn.tangthu.common.exception.ApiException;
import vn.tangthu.common.socket.SocketController;

/** Nhận mã lỗi giao diện đã được giới hạn, không nhận nội dung tùy ý từ client. */
@Component
public class ClientDiagnosticsSocketController implements SocketController {
    private final SystemErrorLog errors;

    public ClientDiagnosticsSocketController(SystemErrorLog errors) {
        this.errors = errors;
    }

    @Override
    public void register(Routes routes) {
        routes.secured("client.reportValidation", Role.USER, request -> {
            String reason = request.text("reason");
            String message = switch (reason == null ? "" : reason) {
                case "question.content.required" -> "Không thể lưu câu hỏi: chưa nhập nội dung câu hỏi.";
                case "question.answer.required" -> "Không thể lưu câu hỏi: chưa nhập câu trả lời.";
                case "question.source.required" -> "Không thể lưu câu hỏi: chưa chọn tài liệu nguồn.";
                case "question.topic.required" -> "Không thể lưu câu hỏi: chưa chọn chủ đề.";
                default -> throw ApiException.validation("Mã lỗi client không hợp lệ.");
            };
            errors.record(MDC.get("clientIp") == null ? "-" : MDC.get("clientIp"),
                    "question.save", "CLIENT_VALIDATION", message);
            return Map.of("recorded", true);
        });
    }
}
