# Kế hoạch Triển khai (PLAN) — Hệ thống Ôn tập Kiến thức & Luyện thi Học kỳ

- **Phiên bản tài liệu:** 1.0.0
- **Ngày cập nhật:** 2026-12-16
- **Trạng thái hiện tại:** Đã hoàn thiện MVP Phase 0–5 & kiểm thử Live E2E (nhánh `feat/ai-driven-mvp`) — sẵn sàng pilot & deploy VPS (Phase 6)
- **Tài liệu liên quan:** [SRS.md](./SRS.md) | [SPEC.md](./SPEC.md) | [AGENTS.md](../AGENTS.md) | [CHANGELOG.md](../CHANGELOG.md)

---

## 1. Lộ trình tổng thể (MVP Toán Lớp 1 & Lớp 6 → Mở rộng 12 lớp)

```mermaid
flowchart LR
    P0["Phase 0\nHạ tầng & Skeleton"] --> P1["Phase 1\nAuth RBAC & Chương trình 12 lớp"]
    P1 --> P2["Phase 2\nLớp học, Ngân hàng đề & Duyệt Kho chung"]
    P2 --> P3["Phase 3\nLàm bài Mở/Đóng, Công thức Toán & Giám sát"]
    P3 --> P4["Phase 4\nChấm tự động, AI Multimodal & GV ghi đè"]
    P4 --> P5["Phase 5\nLời giải, Điểm yếu Chuyên đề & Thống kê"]
    P5 --> P6["Phase 6\nKiểm thử E2E, Pilot Lớp 1-6 & Release v1.0.0"]
```

| Giai đoạn | Trọng tâm | Trạng thái | Phụ thuộc |
|---|---|---|---|
| **Phase 0** | Khởi tạo repo Flutter (Web+Mobile), Spring Boot 3, MySQL 8, MinIO, CI | Hoàn thành (Đã xác minh) | - |
| **Phase 1** | Auth JWT 3 role, Admin duyệt GV, Khung 12 lớp & Seed Toán Lớp 1, 6 | Hoàn thành (Đã xác minh) | Phase 0 |
| **Phase 2** | Lớp học, Soạn câu hỏi LaTeX/Ảnh, Kho lớp (GV) & Duyệt Kho chung (Admin) | Hoàn thành (Đã xác minh) | Phase 1 |
| **Phase 3** | Màn hình làm bài Mở/Đóng, Math Keyboard, Canvas, Ảnh chụp, Giám sát | Hoàn thành (Đã xác minh) | Phase 2 |
| **Phase 4** | Hybrid Grading (`AUTO_RULE` + AI Gemini qua `AiGradingGateway` + GV chấm/ghi đè) | Hoàn thành (Đã xác minh) | Phase 3 |
| **Phase 5** | Kết quả, Lời giải mẫu, Phân tích điểm yếu & Gợi ý ôn tập, Dashboard GV/Admin | Hoàn thành (Đã xác minh) | Phase 4 |
| **Phase 6** | Kiểm thử E2E, Bảo mật, Pilot thực tế Toán Lớp 1 & 6 → MVP `v1.0.0` | Đã pass E2E API; chờ deploy VPS & Pilot thật | Phase 5 |

---

## 2. Chi tiết từng Giai đoạn

### Phase 0: Khởi tạo Hạ tầng & Bộ khung Dự án
- **Mục tiêu:** Dựng bộ khung chạy thông suốt giữa Flutter (Web + Android/iOS), Spring Boot 3.x (Java 21), MySQL 8.0+ và MinIO local; chuẩn bị sẵn hạ tầng đóng gói Docker & CI/CD.
- **Đầu việc chính:**
  1. Thiết lập cấu trúc monorepo (`backend/`, `frontend/`, `infra/`).
  2. Cấu hình `docker-compose.yml` (dev) cho **MySQL 8.0+** (`utf8mb4_unicode_ci`), **MinIO** (S3 local) và **Nginx local reverse proxy** (gộp `/api/*` + `/storage/*` để test điện thoại thật qua IP LAN hoặc HTTPS Tunnel thuận tiện).
  3. Khởi tạo Spring Boot 3.x với Flyway, Spring Data JPA, Spring Security, Springdoc OpenAPI, `GlobalExceptionHandler` và tách cấu hình `MINIO_INTERNAL_ENDPOINT` / `MINIO_PUBLIC_ENDPOINT`.
  4. Khởi tạo Flutter 3.x (hỗ trợ Web + Mobile) với `go_router`, `flutter_riverpod`, `dio`, `flutter_math_fork`, `--dart-define=API_BASE_URL` và responsive layout shell (bật `NSAllowsLocalNetworking` chỉ cho iOS dev profile).
  5. Thiết lập `StorageModule` (Presigned Upload/Download URL), chuẩn bị `Dockerfile` multi-stage cho Backend & Flutter Web, `infra/docker-compose.prod.yml` (Nginx + Certbot), và các workflow CI GitHub Actions (`ci-backend.yml`, `ci-frontend.yml`).
- **Tiêu chí hoàn thành (DoD):**
  - Chạy `docker compose up`, backend khởi động kết nối MySQL/MinIO thành công, Flyway chạy migration `V1__init.sql` không lỗi.
  - Flutter build được cả target Web và Android/iOS; điện thoại thật gọi được API & upload thử ảnh lên MinIO qua cấu hình `SPEC §7.4`.
  - GitHub Actions CI (`ci-backend.yml`, `ci-frontend.yml`) chạy pass trên PR mẫu.

### Phase 1: Xác thực, Phân quyền 3 Role & Khung Chương trình 12 Lớp
- **Mục tiêu:** Hoàn thiện `FR-AUTH-*` và `FR-CUR-*`; sẵn sàng dữ liệu chương trình chuẩn cho **Toán Lớp 1** và **Toán Lớp 6**.
- **Đầu việc chính:**
  1. Migration tạo bảng `users`, `refresh_tokens`, `grades`, `subjects`, `grade_subjects`, `chapters`, `topics`, `exam_templates`.
  2. API & UI Đăng ký (HS kích hoạt ngay, GV chờ duyệt), Đăng nhập JWT, Refresh Token, Hồ sơ cá nhân (chọn khối mặc định).
  3. Màn hình Admin quản lý người dùng: duyệt/từ chối GV, khóa/mở tài khoản.
  4. Màn hình Admin quản lý khung chương trình 12 lớp & Ma trận đề chuẩn (`ExamTemplate`).
  5. **Seed Data chuẩn (CT GDPT 2018):**
     - Khởi tạo sẵn 12 Khối (`Lớp 1`..`Lớp 12`) và danh mục môn học cơ bản (`is_active = false` cho các khối/môn chưa mở).
     - Bật `ACTIVE` và nạp đầy đủ Chương + Chuyên đề cho **Toán Lớp 1** (Số đến 10/20/100, Cộng trừ không nhớ, Hình phẳng/khối đơn giản, Đo độ dài/thời gian...) và **Toán Lớp 6** (Số tự nhiên, Số nguyên, Phân số & Số thập phân, Hình học trực quan & Đoạn thẳng/Góc, Xác suất thực nghiệm...).
- **Tiêu chí hoàn thành (DoD):**
  - Test tích hợp xác nhận phân quyền chặt chẽ giữa `ROLE_ADMIN`, `ROLE_TEACHER`, `ROLE_STUDENT` (user `PENDING_APPROVAL` hoặc `LOCKED` bị chặn truy cập).
  - Cây chương trình Toán Lớp 1 và Lớp 6 hiển thị đầy đủ trên cả Web và Mobile.

### Phase 2: Lớp học, Ngân hàng Đề thi & Quy trình Duyệt Kho chung
- **Mục tiêu:** Hoàn thiện `FR-CLS-*`, `FR-EXM-*`, `FR-REV-*`.
- **Đầu việc chính:**
  1. Migration tạo bảng `classrooms`, `classroom_members`, `exams`, `exam_questions`, `exam_review_logs`, `classroom_assignments`.
  2. Module Lớp học: Giáo viên tạo lớp, sinh/đổi `join_code`, thêm/xóa học sinh; Học sinh nhập mã tham gia lớp.
  3. Trình soạn đề thi (ưu tiên giao diện Desktop 2 cột cho GV/Admin):
     - Hỗ trợ 6 dạng câu hỏi (`SINGLE_CHOICE`, `TRUE_FALSE`, `MATCHING`, `FILL_IN_BLANK`, `SHORT_ANSWER`, `ESSAY`).
     - Tích hợp soạn LaTeX + xem trước `flutter_math_fork` + upload ảnh minh họa qua Presigned URL.
     - Ràng buộc cứng: chọn `AI_ASSISTED` bắt buộc nhập `reference_answer` (và tùy chọn `grading_rubric`).
  4. Tách luồng xuất bản:
     - Đề `CLASS_BANK`: GV tự xuất bản ngay và giao bài (`ClassroomAssignment`, cài đặt `OPEN`/`CLOSED`, thời gian, hạn nộp, số lượt).
     - Đề `PUBLIC_BANK`: GV gửi duyệt (`PENDING_REVIEW`) → Admin duyệt (`PUBLISHED`) hoặc từ chối (`REJECTED` + lý do) có lưu `exam_review_logs`.
  5. Tính năng GV nhân bản đề từ Kho chung sang Kho lớp (`clone-to-class`).
- **Tiêu chí hoàn thành (DoD):**
  - GV tạo được đề đầy đủ cả 6 dạng câu hỏi có LaTeX & hình ảnh, giao ngay cho lớp mà không cần Admin duyệt.
  - Admin duyệt/từ chối được đề Kho chung; học sinh chỉ thấy đề Kho chung khi ở trạng thái `PUBLISHED`.

### Phase 3: Trải nghiệm Làm bài Học sinh (Mở / Đóng, Công thức Toán & Giám sát)
- **Mục tiêu:** Hoàn thiện `FR-ATT-*` trên cả Flutter Web và Mobile.
- **Đầu việc chính:**
  1. Migration tạo bảng `exam_attempts`, `attempt_answers`, `proctor_events`.
  2. API `start`, `autosave`, `proctor-events`, `submit` + Cơ chế **Snapshot câu hỏi** vào `attempt_answers` + Scheduler quét `server_deadline_at` tự động chuyển `AUTO_SUBMITTED`.
  3. Xây dựng **Math Input Suite** trên Flutter:
     - `CustomMathKeyboard` (3 tab ký hiệu từ Lớp 1 đến Lớp 12: phân số, số mũ, căn, logarit...) + preview realtime.
     - `HandwritingCanvasPad` (vẽ tay xuất PNG upload lên S3/MinIO).
     - Chọn/chụp ảnh bài làm trên giấy (`image_picker`, nén hợp lý trước khi upload).
  4. Xây dựng `ExamProctorService` đa nền tảng:
     - Kích hoạt **duy nhất ở Chế độ Đóng (`CLOSED`)**: Web bắt `visibilitychange`/`window.blur`, Mobile bắt `AppLifecycleState`. Hiển thị cảnh báo và ghi log về server.
     - Ở **Chế độ Mở (`OPEN`)**: Tắt hoàn toàn giám sát, học sinh chuyển tab/tra cứu tự do.
  5. Tối ưu UX 2 lứa tuổi MVP: giao diện chạm-chọn chữ lớn cho **Lớp 1**; giao diện điều hướng lưới câu hỏi + đồng hồ chuẩn thi cho **Lớp 6**.
  6. Đệm cục bộ (`local cache`) khi rớt mạng tạm thời và tự đồng bộ lại.
- **Tiêu chí hoàn thành (DoD):**
  - Làm bài Chế độ Đóng trên Web & Mobile: đồng hồ đồng bộ theo server, chuyển tab/thoát app ghi đúng `ProctorEvent`, hết giờ tự nộp bài kể cả khi client tắt trình duyệt.
  - Học sinh nộp được câu tự luận kết hợp gõ LaTeX + vẽ Canvas + ảnh chụp vở; payload trả về trong lúc làm bài **không rò rỉ đáp án**.

### Phase 4: Hệ thống Chấm điểm Kết hợp (Tự chấm + AI Multimodal + GV ghi đè)
- **Mục tiêu:** Hoàn thiện `FR-GRD-*` an toàn, chính xác, kiểm soát được chi phí AI.
- **Đầu việc chính:**
  1. Migration tạo bảng `ai_grading_jobs`, `ai_quota_configs`.
  2. Xây dựng `RuleBasedGrader` chấm tức thì cho `SINGLE_CHOICE`, `TRUE_FALSE` (hỗ trợ điểm thành phần theo số ý đúng), `MATCHING`, `FILL_IN_BLANK` (chuẩn hóa khoảng trắng, dấu thập phân `,` / `.`).
  3. Cài đặt `AiGradingGateway` (Spring AI → Gemini Multimodal API):
     - Prompt bắt buộc AI chỉ **so sánh bài làm (text/LaTeX/ảnh) với `reference_answer` & `grading_rubric`**, trả về JSON schema chuẩn.
     - Worker xử lý bất đồng bộ với retry (tối đa 3 lần), kiểm tra `ai_quota_configs`, fallback sang `PENDING_MANUAL_REVIEW` khi hết quota / lỗi / `ai_confidence < 0.50`.
  4. Màn hình Chấm bài Giáo viên (chia đôi màn hình trên Desktop): xem danh sách bài nộp lớp, xem log vi phạm giám sát, phóng to/xoay ảnh bài làm, xem nhận xét AI và **ghi đè điểm (`TEACHER_OVERRIDDEN`)**.
  5. Màn hình Admin cấu hình AI Quota (ngày/tháng) và theo dõi mức sử dụng.
- **Tiêu chí hoàn thành (DoD):**
  - Nộp bài có cả trắc nghiệm và tự luận `AI_ASSISTED`: trắc nghiệm có điểm ngay (< 1s), tự luận tự động cập nhật sau khi AI job chạy xong.
  - Mock test các tình huống AI timeout, ảnh mờ, hết quota đều fallback an toàn sang `PENDING_MANUAL_REVIEW` và giáo viên ghi đè điểm thành công.

### Phase 5: Kết quả, Lời giải mẫu & Phân tích Điểm yếu
- **Mục tiêu:** Hoàn thiện `FR-ANA-*`.
- **Đầu việc chính:**
  1. Migration tạo bảng `student_topic_mastery` + service cập nhật bất đồng bộ/sự kiện sau khi câu hỏi được chấm xong.
  2. Màn hình Kết quả chi tiết cho Học sinh: tổng điểm, đúng/sai từng câu, đáp án mẫu, lời giải chi tiết (hiển thị theo chính sách `IMMEDIATE` hoặc `AFTER_DUE_DATE`), nhận xét của AI/GV.
  3. Màn hình **Điểm yếu theo Chuyên đề** cho Học sinh: biểu đồ mức độ nắm vững từng chuyên đề Lớp 1 / Lớp 6, gắn cờ chuyên đề yếu (`< 60%`) và **gợi ý đề Kho chung phù hợp** để luyện lại.
  4. Dashboard Giáo viên (phổ điểm lớp, câu sai nhiều nhất, chuyên đề yếu của lớp) & Dashboard Admin (tổng quan hệ thống, hàng đợi duyệt đề, tiêu thụ AI).
- **Tiêu chí hoàn thành (DoD):**
  - Sau khi hoàn thành 2–3 bài tập, hệ thống tính đúng `mastery_percent` từng chuyên đề và gợi ý đúng đề ôn tập thuộc chuyên đề yếu.

### Phase 6: Kiểm thử Toàn diện, Deploy VPS & Phát hành MVP (`v1.0.0`)
- **Mục tiêu:** Đảm bảo chất lượng sản phẩm, vận hành ổn định trên VPS Ubuntu với CI/CD tự động và sẵn sàng sử dụng thực tế cho Lớp 1 và Lớp 6.
- **Đầu việc chính:**
  1. Kiểm thử E2E trên Web (Chrome, Edge) và Mobile (Android, iOS thiết bị thật) cho toàn bộ hành trình 3 role.
  2. Kiểm thử bảo mật (OWASP API Top 10: IDOR giữa các lớp/học sinh, rò rỉ đáp án khi đang thi, vượt quyền Teacher/Admin, kiểm tra file upload).
  3. Kiểm thử chịu tải cơ bản (nhiều học sinh cùng làm và tự động nộp bài Chế độ Đóng cùng lúc).
  4. Thiết lập VPS Ubuntu (`2 vCPU / 4 GB RAM` trở lên): cấu hình UFW (`22, 80, 443`), Fail2ban, Docker Engine, `.env.prod` (`chmod 600`), Nginx + Certbot cấp & tự gia hạn SSL Let's Encrypt, và cron backup MySQL hàng ngày.
  5. Hoàn thiện CD pipeline (`cd-vps.yml`) đẩy image lên GHCR → SSH deploy → kiểm tra `/actuator/health` & **diễn tập kịch bản Auto-Rollback** + khôi phục backup MySQL; hoàn thiện workflow đóng gói Android APK/AAB và `release-ios.yml` (hoặc Codemagic) cho bản iOS.
  6. Tạo bộ đề mẫu chất lượng cao cho Toán Lớp 1 (HK1, HK2) và Toán Lớp 6 (HK1, HK2) để nghiệm thu nội dung, cập nhật `CHANGELOG.md` phát hành `v1.0.0`.
- **Tiêu chí hoàn thành (DoD):**
  - 100% test tự động Backend & Frontend pass; không còn lỗi nghiêm trọng (Critical/High); chạy thử trọn vẹn quy trình thi học kỳ giả lập cho cả Toán Lớp 1 và Toán Lớp 6 trên môi trường VPS HTTPS thật.
  - Pipeline CD tự deploy thành công khi push `main`, tự động rollback khi giả lập healthcheck fail, và khôi phục thành công từ file dump MySQL.

---

## 3. Lộ trình mở rộng sau MVP (Post-MVP Roadmap)

1. **Mở rộng khối lớp (v1.1+):** Nạp khung chương trình & đề mẫu cho Tiểu học (Lớp 2–5), THCS (Lớp 7–9), THPT (Lớp 10–12) — chỉ cần cấu hình dữ liệu qua màn hình Admin mà không cần sửa kiến trúc CSDL.
2. **Mở rộng môn học (v1.2+):** Kích hoạt Tiếng Việt/Ngữ văn, Tiếng Anh (có thể bổ sung câu hỏi Audio Listening trên S3), Khoa học tự nhiên, Vật lý, Hóa học.
3. **Tối ưu AI Service (nếu lưu lượng lớn):** Tách implementation của `AiGradingGateway` sang microservice Python (Flask/FastAPI) chuyên tiền xử lý ảnh viết tay (cắt vùng bài làm, khử nghiêng, tăng tương phản) trước khi gửi model Multimodal.

---

## 4. Quản trị Rủi ro Kỹ thuật

| Rủi ro | Mức độ | Phương án giảm thiểu |
|---|---|---|
| **AI đọc sai chữ viết tay Toán hoặc chấm lệch thang điểm** | Cao | Ép buộc có `reference_answer`; prompt giới hạn chỉ đối chiếu; đặt ngưỡng `confidence < 0.50` chuyển GV chấm tay; luôn cho phép GV ghi đè điểm. |
| **Chi phí API AI tăng đột biến** | Trung bình | Bắt buộc cấu hình `ai_quota_configs` ở Admin; chỉ bật `AI_ASSISTED` ở câu tự luận/trả lời ngắn; trắc nghiệm/điền số dùng 100% `AUTO_RULE` miễn phí. |
| **Gõ công thức Toán trên Mobile bị chậm/khó** | Trung bình | Cung cấp song song 3 phương thức (Math Keyboard trực quan + Canvas vẽ tay + Chụp ảnh vở) để học sinh chọn cách tự nhiên nhất. |
| **Lệch hành vi giám sát giữa Flutter Web và Mobile** | Trung bình | Đóng gói sau `ExamProctorService`, test độc lập trên từng trình duyệt/OS, ghi log rõ nền tảng (`client_platform`) và chỉ dùng làm cảnh báo hỗ trợ GV. |
| **Sửa đề thi làm sai lệch kết quả bài đã nộp** | Cao | Snapshot toàn bộ đề & đáp án từng câu vào `attempt_answers.question_snapshot` ngay khi học sinh bắt đầu làm bài. |
| **Auto-Rollback container nhưng Flyway DB migration không tương thích ngược** | Cao | Tuân thủ nguyên tắc **Expand & Contract** trong mọi script Flyway: chỉ thêm cột/bảng mới tương thích ngược, tách bước xóa cột cũ sang release sau; luôn dump MySQL ngay trước bước deploy. |
| **VPS hết RAM (OOM) hoặc đầy ổ cứng do log/ảnh/backup** | Trung bình | Giới hạn `-Xmx` cho Spring Boot và `innodb_buffer_pool_size` cho MySQL; cấu hình xoay vòng log Docker (`max-size: 10m`); tự xóa backup local quá 14 ngày và đẩy bản sao lên S3/R2 off-site. |

---

## 5. Quy tắc duy trì tài liệu Kế hoạch
- Khi hoàn thành một Phase hoặc thay đổi thứ tự ưu tiên, cập nhật trạng thái ngay trong bảng Mục 1 của file này.
- Mọi thay đổi phạm vi hoặc quyết định kỹ thuật phát sinh phải đồng bộ lại [SRS.md](./SRS.md) và [SPEC.md](./SPEC.md), đồng thời ghi vào [CHANGELOG.md](../CHANGELOG.md).
