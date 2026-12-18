# Sổ Tay Sinh Viên v2 · Hỏi đáp PDF có trích nguồn

Bản v2 giữ bộ câu hỏi được giáo vụ soạn và thêm ô **Hỏi AI**. RAG là tính năng thử nghiệm trên nhánh này,
không thay thế quy định chính thức. PDF và câu hỏi có thể ở trong máy nếu chạy với Ollama local.

## Chạy demo từ đầu

Cần Docker Compose, JDK 21 và Maven. Hãy thử với dữ liệu mẫu trước. Nếu đã có volume
PostgreSQL 16, sao lưu trước khi dùng image mới. Không xóa volume để khắc phục lỗi migration.

1. Tạo .env từ .env.example và cấu hình DB_PASSWORD, JWT_SECRET như README. Giữ profile demo chỉ
   khi chạy cục bộ với dữ liệu giả lập.
2. Chạy PostgreSQL và Ollama, tải 2 model rồi khởi động server:

       docker compose -f docker-compose.yml -f docker-compose.rag.yml up -d db ollama
       docker compose -f docker-compose.yml -f docker-compose.rag.yml exec ollama ollama pull bge-m3
       docker compose -f docker-compose.yml -f docker-compose.rag.yml exec ollama ollama pull qwen2.5:3b
       docker compose -f docker-compose.yml -f docker-compose.rag.yml up -d --build server

3. Chạy client:

       mvn -f client/pom.xml package
       java -jar client/target/tangthu-client.jar

4. Dùng tài khoản giáo vụ demo trong README. Mở **Tài liệu**, chọn **Sổ tay học vụ mẫu**
   rồi bấm **Lập chỉ mục AI**. Chờ báo số đoạn được lập chỉ mục.
5. Dùng tài khoản sinh viên demo. Ở mục **Hỏi đáp**, hỏi “Cần chuẩn bị gì cho buổi bảo vệ đồ án?”.
   Kết quả dự kiến trích **trang 2**. Bấm nguồn để mở PDF đúng trang. Thử hỏi học phí để kiểm tra
   trường hợp không có căn cứ.

Dịch vụ Ollama trong cấu hình bổ sung không mở cổng ra máy chủ. Chọn model khác qua
RAG_EMBEDDING_MODEL hoặc RAG_CHAT_MODEL. Đổi model embedding thì lập chỉ mục lại các PDF.
Nếu chạy Java ngoài Docker, bật RAG_ENABLED=true, dùng PostgreSQL 16 đã cài extension vector,
và trỏ RAG_OLLAMA_URL đến dịch vụ Ollama mà máy chủ truy cập được. Không mở cổng demo trên Internet.

## Luồng và ranh giới tin cậy

- Giáo vụ chọn PDF dùng chung qua action có xác thực. Tác vụ chạy nền theo hàng chờ có giới hạn.
  PDFBox tách từng trang; đoạn có phần gối và không vượt ranh giới trang. Bản chỉ mục cũ vẫn dùng
  được nếu phân tích hoặc tạo embedding cho lần cập nhật thất bại.
- Postgres/pgvector tìm tối đa 6 đoạn theo khoảng cách cosine rồi lọc theo ngưỡng cấu hình.
  Ngưỡng mặc định là điểm khởi đầu, không phải bằng chứng về chất lượng. Xóa tài liệu sẽ xóa chỉ mục theo FK.
- Ollama chỉ nhận câu hỏi và các đoạn tìm được, không nhận tài khoản. Ứng dụng đọc định dạng JSON,
  kiểm tra đoạn trích có thật trong đúng đoạn đã truy xuất, rồi gắn chính xác ID PDF và số trang từ DB.
  Thiếu bằng chứng hoặc định dạng không hợp lệ thì không trả lời theo suy đoán.
- Vai giáo vụ mới có quyền lập chỉ mục. Tài liệu trên nhánh này vẫn là kho dùng chung như bản gốc.
  **Không lập chỉ mục tài liệu riêng tư.** ACL theo từng tài liệu, OCR, web UI và lịch sử câu hỏi AI
  chưa có. Câu hỏi FAQ cũ và lịch sử của chúng giữ nguyên.
- Trích dẫn đúng không chứng minh mọi mệnh đề trong câu trả lời đều đúng. Khi đánh giá, đọc cả
  câu trả lời lẫn trang PDF và kiểm tra điều kiện, số liệu, phiên bản quy chế.

## Đánh giá

Chạy với PDF mẫu đã lập chỉ mục:

    python3 scripts/eval-rag.py --port 9090

Bộ mẫu có 12 câu diễn đạt lại trên 6 trang và 5 câu không có căn cứ. Runner đo số câu dẫn đến đúng
trang, số lần từ chối đúng, và độ trễ trung vị. Dùng --document-id nếu chỉ mục có nhiều PDF. Với
bộ mẫu này, lựa chọn model và cấu hình phải được ghi cùng kết quả, không coi kết quả máy giả lập
là chất lượng của model thật.

Kiểm thử Java tập trung: mvn -f server/pom.xml -Dtest=RagGroundingTest test.
