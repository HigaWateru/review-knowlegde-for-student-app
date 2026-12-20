# Hệ thống Ôn tập Kiến thức & Luyện thi Học kỳ

Ứng dụng hỗ trợ ôn tập kiến thức, làm bài tập và luyện thi học kỳ (bám sát Chương trình GDPT 2018) dành cho **3 vai trò duy nhất**: **Admin (`ADMIN`)**, **Giáo viên (`TEACHER`)** và **Học sinh (`STUDENT`)**.

- **Phạm vi MVP:** Môn **Toán — Lớp 1 và Lớp 6** *(kiến trúc CSDL, API và bàn phím công thức Toán thiết kế mở sẵn cho **12 lớp, nhiều môn học**)*.
- **Tech Stack:** **Flutter 3.x** (Web Responsive + Android + iOS) • **Spring Boot 3.4.3** (Java 21 LTS, Modular Monolith) • **MySQL 8.0+** (`InnoDB`, `utf8mb4_unicode_ci`, Flyway) • **S3/MinIO** (Presigned URL) • **Spring AI / Gemini Multimodal API** (`AiGradingGateway`) • **GitHub Actions + GHCR + Docker Compose + Nginx + Certbot**.
- **Nhánh phát triển hiện tại:** `feat/ai-driven-mvp`

---

## 1. Tính năng Nổi bật

- **Kho đề chung vs Kho đề lớp học:**
  - `PUBLIC_BANK` (Kho chung): Bắt buộc qua quy trình `DRAFT → PENDING_REVIEW → Admin duyệt (PUBLISHED) / Từ chối kèm lý do (REJECTED) / Gỡ lưu trữ (ARCHIVED)` và lưu vết `exam_review_logs`.
  - `CLASS_BANK` (Kho lớp): Giáo viên **toàn quyền** tạo, sửa, nhân bản từ Kho chung, xuất bản và giao bài cho lớp mà không cần Admin duyệt.
- **6 dạng câu hỏi & Chấm điểm kết hợp:**
  - Tự chấm tức thì (`AUTO_RULE`): Trắc nghiệm 1 đáp án, Đúng/Sai chùm ý (điểm thành phần), Nối cặp (Toán Lớp 1), Điền đáp án ngắn.
  - Tự luận & Trả lời ngắn (`MANUAL` / `AI_ASSISTED`): Khi bật `AI_ASSISTED` bắt buộc có `reference_answer`; AI **chỉ đối chiếu** bài làm với đáp án mẫu (chạy bất đồng bộ, kiểm tra quota, fallback `PENDING_MANUAL_REVIEW` nếu lỗi/hết quota/`confidence < 0.50`). Giáo viên luôn có quyền xem ảnh bài làm phóng to & ghi đè điểm (`TEACHER_OVERRIDDEN`).
- **2 chế độ làm bài `OPEN` vs `CLOSED`:**
  - `OPEN`: Học sinh chuyển tab/tra cứu tài liệu tự do; **tắt hoàn toàn** giám sát.
  - `CLOSED`: Đếm ngược theo `server_deadline_at` của server, hết giờ tự nộp (`AUTO_SUBMITTED`), bật `ExamProctorService` (Web `visibilitychange`/`blur`, Mobile `AppLifecycleState`) ghi log vi phạm gửi Giáo viên.
- **Bộ nhập Toán đa phương thức (`Math Input Suite`):**
  - `MathTextRenderer` (`flutter_math_fork` hỗ trợ LaTeX inline/block).
  - `CustomMathKeyboard` 3 tab từ Lớp 1 đến Lớp 12 (phân số, số mũ, căn, logarit, tập hợp, hình học).
  - `HandwritingCanvasPad` (vẽ tay xuất PNG) & `ImagePicker` (chụp/tải ảnh vở qua Presigned URL).
- **Phân tích điểm yếu & Gợi ý ôn tập:** Tổng hợp `student_topic_mastery`, tự động gắn cờ chuyên đề yếu (`< 60%` và `>= 3` câu) và gợi ý tối đa 3 đề `PUBLIC_BANK` `PUBLISHED` để luyện lại.

---

## 2. Bản đồ Tài liệu & Kiến trúc

| Tài liệu | Nội dung |
|---|---|
| [AGENTS.md](./AGENTS.md) | Luật bất biến nghiệp vụ, quy chuẩn kỹ thuật & workflow cho AI Coding Agents |
| [docs/SRS.md](./docs/SRS.md) | Đặc tả yêu cầu phần mềm (`FR-*`, `NFR-*`, RBAC, trường hợp biên) |
| [docs/SPEC.md](./docs/SPEC.md) | Đặc tả kỹ thuật (Kiến trúc, ERD 20 bảng MySQL 8, REST API, CI/CD VPS, test iPhone thật) |
| [docs/PLAN.md](./docs/PLAN.md) | Lộ trình triển khai Phase 0 → Phase 6 & Quản trị rủi ro |
| [docs/AI_DRIVEN_WORKFLOW.md](./docs/AI_DRIVEN_WORKFLOW.md) | Quy trình AI-Driven & Ma trận truy vết `FR-*` ↔ Code ↔ Test |
| [docs/DEV_LOG.md](./docs/DEV_LOG.md) | Nhật ký thay đổi chi tiết theo mốc thời gian & ngữ cảnh |
| [docs/PROJECT_GRAPH.md](./docs/PROJECT_GRAPH.md) | 4 sơ đồ Mermaid trực quan & thống kê mã nguồn / Graphify MCP |
| [docs/project-graph.html](./docs/project-graph.html) | **Bản đồ kiến trúc tương tác offline** (mở trực tiếp bằng trình duyệt) |
| [docs/VPS_DEPLOY_RUNBOOK.md](./docs/VPS_DEPLOY_RUNBOOK.md) | Cẩm nang triển khai VPS Ubuntu A–Z (UFW, Docker, Nginx, Certbot, Backup/Restore) |
| [CHANGELOG.md](./CHANGELOG.md) | Lịch sử thay đổi theo chuẩn Keep a Changelog 1.1.0 |

---

## 3. Chạy Local Nhanh

### Yêu cầu
- Java **21 LTS** (`mvnw.cmd` tự tải Apache Maven `3.9.9` nếu chưa có)
- **MySQL 8.0+** đang chạy trên `localhost:3306`
- **Flutter 3.x** (Dart 3.x)

### Backend (Spring Boot + MySQL 8)
```powershell
cd backend
.\mvnw.cmd spring-boot:run -Dspring-boot.run.profiles=dev
```
- Mặc định kết nối `edu_review_dev` (tự tạo database & chạy Flyway `V1`–`V4`).
- Swagger UI (dev): `http://localhost:8080/swagger-ui.html`
- Healthcheck: `http://localhost:8080/actuator/health`
- Biến môi trường AI thật: đặt `GEMINI_API_KEY` (nếu để trống, dev tự dùng bộ đối chiếu đáp án mẫu cục bộ).

### Frontend (Flutter Web / Mobile)
```powershell
cd frontend
flutter pub get
flutter run -d chrome --dart-define=API_BASE_URL=http://localhost:8080/api/v1
```

### Tài khoản Demo (tự seed ở profile `dev`)
| Vai trò | Tài khoản | Mật khẩu | Ghi chú |
|---|---|---|---|
| **Admin** | `admin` | `Admin@123` | Toàn quyền duyệt đề, user, khung 12 lớp & AI quota |
| **Giáo viên** | `teacher1` | `Teacher@123` | Lớp mẫu: `TOAN6A` (Lớp 6), `TOAN1A` (Lớp 1) |
| **GV chờ duyệt** | `teacher_pending` | `Teacher@123` | Dùng kiểm thử luồng Admin duyệt giáo viên |
| **HS Lớp 1** | `student1` | `Student@123` | Tự kích hoạt theme chữ to trực quan cho Lớp 1 |
| **HS Lớp 6** | `student6` | `Student@123` | Có sẵn bài kiểm tra Chế độ Đóng & Chế độ Mở |

---

## 4. Kiểm thử Tự động

```powershell
# Backend (Unit + Integration + Security/IDOR trên MySQL 8 thật)
cd backend
.\mvnw.cmd test -B

# Frontend (Static analysis + Unit/Widget tests + Web release build)
cd frontend
flutter analyze
flutter test
flutter build web --release
```

---

## 5. Kết nối iPhone/Android thật & Deploy VPS Production

- **Test điện thoại thật ↔ Local Backend:** Xem chi tiết [docs/SPEC.md §7.4](./docs/SPEC.md) (dùng chung Wi‑Fi với IP LAN + `NSAllowsLocalNetworking` dev, hoặc 1 HTTPS Tunnel `cloudflared`/`ngrok` qua `infra/docker-compose.yml` Nginx local proxy; luôn tách `MINIO_INTERNAL_ENDPOINT` và `MINIO_PUBLIC_ENDPOINT`).
- **Deploy VPS Ubuntu (Docker Compose + Nginx + Certbot Auto-SSL + Auto-Rollback):**
  1. Copy `.env.example` → `.env.prod` trên VPS (`chmod 600`) và điền mật khẩu mạnh + `GEMINI_API_KEY`.
  2. Cấu hình domain trong `infra/nginx/nginx.prod.conf` và cấp SSL lần đầu bằng Certbot.
  3. Cấu hình GitHub Secrets (`VPS_HOST`, `VPS_PORT`, `VPS_USER`, `VPS_SSH_KEY`, `GHCR_READ_TOKEN`).
  4. Push lên `main` → workflow `.github/workflows/cd-vps.yml` tự build Docker images đẩy lên GHCR, SSH vào VPS backup MySQL, deploy, kiểm tra `/actuator/health` 90 giây và **tự rollback nếu lỗi**.
