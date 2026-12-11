# Biểu đồ cộng tác UML (BCE) — Luồng hoạt động Client–Server qua TCP Socket

Tài liệu này mô tả chi tiết cách phân hệ **Client** (Java Swing) và phân hệ **Server** (Java `ServerSocket`, cổng TCP `9090`) phối hợp với nhau theo chuẩn **Biểu đồ cộng tác UML (Communication / Collaboration Diagram)** sử dụng bộ ký hiệu **BCE (Boundary – Control – Entity)**.

> Tệp nguồn chỉnh sửa trực tiếp bằng Draw.io / diagrams.net: [`diagrams/bieu-do-cong-tac-client-server.drawio`](diagrams/bieu-do-cong-tac-client-server.drawio)

---

## 1. Quy tắc ký hiệu BCE áp dụng trong dự án

- **Actor:** Tác nhân bên ngoài (`Người dùng`, `Sinh viên`).
- **Boundary** *(tròn có gạch dọc bên trái)*: Màn hình giao diện Swing phía Client (`MainFrame`, `LoginPanel`, `ChatPanel`, `SourcePanel`).
- **Control** *(tròn có mũi tên vòng ở đỉnh)*: Lớp điều phối, xử lý mạng TCP Socket và nghiệp vụ (`SocketClient`, `AuthController`, `ChatController`, `DocumentController`, `SocketServer`, `SocketDispatcher`, `*Service`).
- **Entity** *(tròn có gạch ngang ở đáy)*: Dữ liệu bền vững trong PostgreSQL và kho tệp trên ổ đĩa (`users`, `questions`, `conversations`, `messages`, `documents`, `storage/`).
- **Quy tắc kết nối chuẩn:** Chỉ nối `Actor ↔ Boundary`, `Boundary ↔ Control`, `Control ↔ Control` (hoặc tự gọi trên `Control`) và `Control ↔ Entity`. Đường liên kết (Link) không có mũi tên; các thông điệp (Message) là mũi tên đặt song song bên cạnh đường liên kết kèm số thứ tự phân cấp và điều kiện `[...]`.

### Ánh xạ đối tượng UML với mã nguồn thật

| Phân hệ | Vai trò BCE | Đối tượng trên sơ đồ | Lớp Java thực tế |
|---|---|---|---|
| Client | Boundary | `GiaoDienSwing : MainFrame` | `vn.tangthu.client.common.view.MainFrame` |
| Client | Boundary | `LoginPanel` | `vn.tangthu.client.account.view.LoginPanel` |
| Client | Boundary | `ChatPanel / SourcePanel` | `vn.tangthu.client.chat.view.ChatPanel`, `SourcePanel` |
| Client | Control | `SocketClient : Socket / FrameCodec` | `vn.tangthu.client.common.net.SocketClient`, `FrameCodec` |
| Client | Control | `AuthController` / `ChatController` / `DocumentController` | `vn.tangthu.client.*.controller.*Controller` |
| Server | Control | `SocketServer : ServerSocket / ClientConnection` | `vn.tangthu.common.socket.SocketServer`, `ClientConnection` |
| Server | Control | `SocketDispatcher` | `vn.tangthu.common.socket.SocketDispatcher` |
| Server | Control | `AuthService` / `ChatService` / `DocumentService` | `vn.tangthu.*.service.*Service` |
| Server | Entity | `CSDL_PostgreSQL` (`User`, `Question`, `Conversation`, `Document`) | `vn.tangthu.*.model.*`, `repository.*` |
| Server | Entity | `KhoTepPDF / FileStorage (storage/)` | `vn.tangthu.content.service.FileStorage` |

---

## 2. Sơ đồ 1 — Chu trình tổng quát Client–Server qua TCP Socket

![Chu trình Client–Server qua TCP Socket](images/uml-01-chu-trinh-tcp-socket.png)

**Thứ tự thông điệp:**
1. `1: thaoTác()` — Người dùng thao tác trên giao diện Swing.
2. `1.1: yêuCầuXửLý(SwingWorker)` — Giao diện đẩy tác vụ mạng sang luồng nền `SwingWorker` để không treo UI.
3. `1.2: kếtNốiTCP(ip, 9090)` — `SocketClient` mở kết nối TCP tới IP máy chủ và cổng `9090` (giữ kết nối lâu dài suốt phiên).
4. `1.3: accept() → tạo luồng ClientConnection` — `SocketServer` nhận kết nối và giao cho một luồng trong pool 64 luồng.
5. `2: gửiKhung([4B | JSON/base64])` — Client đóng khung `[4 byte độ dài][JSON UTF-8]` rồi đẩy xuống `Socket`.
6. `2.1: phânPhốiKhung(frame)` — `ClientConnection` đọc đủ khung rồi chuyển cho `SocketDispatcher`.
7. `2.2: xácThựcJWT_kiểmTraVai()` — `SocketDispatcher` xác minh token, đọc lại tài khoản và vai từ CSDL ở mọi yêu cầu.
8. `2.3 [dữ liệu]: truyVấnSQL()` → `2.4: trảBảnGhi()` — Xử lý dữ liệu trên PostgreSQL.
9. `2.5 [tệp]: đọcHoặcGhiTệp()` → `2.6: trảMảngByte()` — Đọc hoặc lưu tệp PDF/DOCX trong thư mục `storage/`.
10. `2.7: trảKhungPhảnHồi(bytes)` → `2.8: ghiKhungVềClient()` — Server đóng khung phản hồi gửi lại qua TCP socket.
11. `2.9: trảKếtQuảVềEDT()` → `3: hiểnThịKếtQuả()` — Client nhận khung, cập nhật giao diện trên luồng sự kiện EDT.

---

## 3. Sơ đồ 2 — UC01: Đăng nhập & Thiết lập kết nối TCP (Gói chuỗi)

![UC01 Đăng nhập](images/uml-02-uc01-dang-nhap.png)

**Điểm nhấn khi trình bày:**
- Client gửi gói tin **chuỗi JSON** với `action="auth.login"`, không dùng HTTP POST.
- Server kiểm tra mật khẩu băm `BCrypt`, trạng thái `is_active` và đơn vị `CNTT`; nếu sai hoặc bị khóa trả ngay lỗi `UNAUTHORIZED`; nếu hợp lệ ký `JWT` (chứa `userId`) và trả về thông tin người dùng để Client mở `MainFrame` đúng theo vai (`USER`, `CONTENT_ADMIN`, `SYSTEM_ADMIN`).

---

## 4. Sơ đồ 3 — UC05: Chọn câu hỏi & Nhận câu trả lời kèm nguồn (Gói chuỗi)

![UC05 Hỏi đáp](images/uml-03-uc05-hoi-dap-goi-chuoi.png)

**Điểm nhấn khi trình bày:**
- Sinh viên chọn nút câu hỏi có sẵn (không gõ tự do). Client gửi gói chuỗi `action="chat.ask"` kèm `token` và `questionId`.
- Server kiểm tra lại vai/trạng thái người dùng từ CSDL (nếu bị quản trị viên khóa thì từ chối ngay), đọc nội dung câu trả lời đã duyệt, lưu vào `conversations` / `messages`, rồi trả gói chuỗi JSON chứa `answer`, `documentId`, `title` và `page`.

---

## 5. Sơ đồ 4 — UC08: Tải tệp gốc PDF qua Socket & Hiển thị đúng trang trích dẫn (Gói tệp)

![UC08 Xem nguồn PDF](images/uml-04-uc08-xem-nguon-pdf-goi-tep.png)

**Điểm nhấn khi trình bày:**
- Khi sinh viên bấm vào liên kết `Nguồn: <tên tài liệu> — trang N`, Client gửi yêu cầu `action="document.download"`.
- Server tra metadata trong bảng `documents`, đọc mảng byte tệp PDF từ `storage/`, mã hóa `base64` vào khung phản hồi TCP gửi về Client.
- Client giải mã mảng byte và dùng thư viện **PDFBox** vẽ trực tiếp đúng trang được trích dẫn ở cột `SourcePanel` bên phải.
