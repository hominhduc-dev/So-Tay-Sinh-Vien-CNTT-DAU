package vn.tangthu.common.socket;

import java.util.Map;

/** Mô tả nhóm truy vấn/bảng ở mức nghiệp vụ, không lưu SQL hay dữ liệu người dùng. */
final class QueryOperationCatalog {
    record Description(String operation, String tables) {}

    private static final Map<String, Description> ACTIONS = Map.ofEntries(
            Map.entry("auth.login", d("Đọc tài khoản và xác thực", "users")),
            Map.entry("auth.me", d("Đọc hồ sơ tài khoản", "users")),
            Map.entry("auth.profile", d("Cập nhật hồ sơ", "users")),
            Map.entry("auth.password", d("Đổi mật khẩu", "users")),
            Map.entry("topic.list", d("Liệt kê chủ đề", "topics, questions")),
            Map.entry("topic.questions", d("Đọc câu hỏi theo chủ đề", "questions")),
            Map.entry("topic.create", d("Tạo chủ đề", "topics")),
            Map.entry("topic.update", d("Cập nhật chủ đề", "topics")),
            Map.entry("topic.delete", d("Xóa chủ đề", "topics, questions")),
            Map.entry("question.listForEditor", d("Liệt kê câu hỏi soạn thảo", "questions")),
            Map.entry("question.create", d("Tạo câu hỏi và câu trả lời", "questions")),
            Map.entry("question.update", d("Cập nhật câu hỏi và câu trả lời", "questions")),
            Map.entry("question.delete", d("Xóa câu hỏi", "questions")),
            Map.entry("document.list", d("Tìm tài liệu", "documents")),
            Map.entry("document.get", d("Đọc thông tin tài liệu", "documents")),
            Map.entry("document.download", d("Đọc tài liệu nguồn", "documents")),
            Map.entry("document.upload", d("Lưu thông tin tài liệu", "documents")),
            Map.entry("document.rename", d("Đổi tên tài liệu", "documents")),
            Map.entry("document.delete", d("Gỡ tài liệu", "documents, questions")),
            Map.entry("chat.ask", d("Đọc câu trả lời và ghi hội thoại", "questions, documents, conversations, messages")),
            Map.entry("conversation.list", d("Liệt kê hội thoại", "conversations, messages")),
            Map.entry("conversation.get", d("Đọc nội dung hội thoại", "conversations, messages")),
            Map.entry("conversation.create", d("Tạo hội thoại", "conversations")),
            Map.entry("conversation.delete", d("Xóa hội thoại", "conversations, messages")),
            Map.entry("user.list", d("Tìm tài khoản", "users")),
            Map.entry("user.update", d("Cập nhật tài khoản", "users")),
            Map.entry("system.health", d("Kiểm tra kết nối cơ sở dữ liệu", "system"))
    );

    private QueryOperationCatalog() {}

    static Description forAction(String action) {
        return ACTIONS.getOrDefault(action, d("Không xác định thao tác CSDL", "—"));
    }

    private static Description d(String operation, String tables) {
        return new Description(operation, tables);
    }
}
