# AGENTS.md — Hướng dẫn Vận hành cho AI Coding Agents

Tài liệu này là quy ước bắt buộc dành cho mọi AI Agent (và lập trình viên) tham gia xây dựng, mở rộng và bảo trì **Hệ thống Ôn tập Kiến thức & Luyện thi Học kỳ**.

---

## 1. Bối cảnh Sản phẩm & Tech Stack đã chốt

- **Mục tiêu:** Ứng dụng hỗ trợ ôn tập kiến thức, làm bài tập và luyện thi trước các kỳ thi học kỳ (bám sát cấu trúc đề thi hiện hành) cho **3 vai trò duy nhất**: `ROLE_ADMIN`, `ROLE_TEACHER`, `ROLE_STUDENT`.
- **Phạm vi dữ liệu:** Thiết kế mở cho **12 lớp, nhiều môn học**; **MVP (Phase 1–6)** chỉ kích hoạt nội dung **môn Toán — Lớp 1 và Lớp 6**.
- **Ngôn ngữ giao diện & tài liệu:** Tiếng Việt (giữ thuật ngữ kỹ thuật chuẩn như API, JWT, RBAC, LaTeX, JSON, ERD).
- **Tech Stack cố định (không tự ý đổi sang công nghệ khác nếu chưa cập nhật `SPEC.md`):**
  - **Frontend:** Flutter 3.x (Dart 3.x) hỗ trợ cả **Web Responsive** và **Mobile (Android/iOS)**; `flutter_riverpod`, `go_router`, `dio`, `flutter_math_fork`.
  - **Backend:** Spring Boot 3.x (Java 21 LTS), Modular Monolith, Spring Security + JWT, Spring Data JPA, Flyway, Springdoc OpenAPI, Spring AI (cổng `AiGradingGateway` mặc định dùng Gemini Multimodal API).
  - **Database:** **MySQL 8.0+** (Engine `InnoDB`, charset `utf8mb4_unicode_ci`, dùng kiểu `JSON` chuẩn MySQL 8).
  - **Object Storage:** S3-compatible (MinIO ở local, AWS S3 / Cloudflare R2 ở production) qua Presigned URL.
  - **CI/CD & Triển khai:** **GitHub Actions + GHCR**, triển khai lên **VPS Ubuntu** bằng **Docker Compose + Nginx + Certbot (Let's Encrypt HTTPS)** có kiểm tra healthcheck & auto-rollback.

---

## 2. Nguồn chuẩn Tài liệu (Source of Truth) & Thứ tự Đọc

Trước khi thực hiện **bất kỳ** thay đổi nào, Agent bắt buộc phải đọc theo thứ tự ưu tiên sau:
1. **`AGENTS.md`** (file này): Luật bất biến, quy chuẩn code và quy trình bắt buộc.
2. **`docs/SRS.md`**: Yêu cầu nghiệp vụ (`FR-*`, `NFR-*`), ma trận phân quyền RBAC và xử lý trường hợp biên.
3. **`docs/SPEC.md`**: Kiến trúc, schema MySQL, contract REST API, luồng xử lý AI & giám sát.
4. **`docs/PLAN.md`**: Lộ trình Phase hiện tại và tiêu chí hoàn thành (DoD).
5. **`CHANGELOG.md`**: Lịch sử các thay đổi đã thực hiện gần nhất.

> Nếu phát hiện mâu thuẫn giữa code hiện tại và `SRS.md`/`SPEC.md`, **dừng lại và báo cáo hoặc cập nhật tài liệu trước khi sửa code hàng loạt**.

---

## 3. Các Luật Bất biến về Nghiệp vụ (Domain Invariants)

Agent **TUYỆT ĐỐI KHÔNG** được vi phạm các quy tắc sau:

1. **Đúng 3 Role:** Chỉ tồn tại `ADMIN`, `TEACHER`, `STUDENT`. Không tự ý thêm role Phụ huynh hay role trung gian khác.
2. **Ranh giới Kho đề chung vs Kho đề lớp học:**
   - Đề thuộc `PUBLIC_BANK` **bắt buộc** đi qua quy trình `PENDING_REVIEW` → Admin duyệt (`PUBLISHED`) hoặc từ chối (`REJECTED`) kèm lý do.
   - Đề thuộc `CLASS_BANK` thuộc **toàn quyền của Giáo viên** tạo ra lớp đó (`DRAFT` ↔ `PUBLISHED` và giao cho lớp không cần Admin duyệt).
3. **Bảo vệ quyền sở hữu tài nguyên (Ownership):** Mọi endpoint của Giáo viên và Học sinh phải kiểm tra quyền sở hữu ở Backend (`OwnershipGuard`), không chỉ ẩn nút trên Flutter UI.
4. **Luật cứng cho AI chấm bài (`AI_ASSISTED`):**
   - Chỉ áp dụng cho `SHORT_ANSWER` / `ESSAY` khi đã có `reference_answer` (đáp án mẫu) không rỗng.
   - AI chỉ được **đối chiếu** bài làm (văn bản/LaTeX/ảnh vẽ tay/ảnh chụp) với `reference_answer` và `grading_rubric` cho trước; không tự giải tự do.
   - Phải chạy bất đồng bộ qua `AiGradingGateway` + kiểm tra `ai_quota_configs`; khi lỗi/hết quota/`confidence < 0.50` phải fallback về `PENDING_MANUAL_REVIEW`.
   - Giáo viên **luôn** có quyền xem lại và ghi đè điểm (`TEACHER_OVERRIDDEN`).
5. **Hai chế độ làm bài `OPEN` vs `CLOSED`:**
   - `OPEN`: Cho phép chuyển tab, tra cứu tài liệu ngoài tự do; **tắt hoàn toàn** `ExamProctorService`.
   - `CLOSED`: Bắt buộc có `duration_minutes`; đồng hồ và hạn nộp tính 100% theo `server_deadline_at` của server (không tin thời gian client); hết giờ tự động chuyển `AUTO_SUBMITTED`; bật `ExamProctorService` ghi `proctor_events`.
6. **Toàn vẹn đề thi & Bảo mật khi đang thi:**
   - Tuyệt đối không trả `answer_key`, `reference_answer`, `grading_rubric`, `solution_explanation` trong API khi `ExamAttempt.status == 'IN_PROGRESS'`.
   - Luôn snapshot đề thi vào `attempt_answers.question_snapshot` khi bắt đầu làm bài để giáo viên sửa đề không làm sai lệch bài cũ.
7. **Sẵn sàng 12 lớp từ thiết kế:** Mọi bảng/API/Custom Math Keyboard phải tổng quát theo `grade_id` / `subject_id` / `topic_id`, không hardcode điều kiện `if (grade == 1 || grade == 6)` vào nghiệp vụ lõi (chỉ dùng cấu hình/theme thích ứng theo `education_stage` hoặc `level_number`).

---

## 4. Quy chuẩn Kỹ thuật

### 4.1. Backend (Spring Boot + MySQL 8)
- **Migration:** Mọi thay đổi schema CSDL **bắt buộc** đi qua file Flyway migration mới (`V{next}__mo_ta.sql`), không sửa file migration đã chạy, không dùng `spring.jpa.hibernate.ddl-auto=update` cho production.
- **Chuẩn MySQL:** Mọi bảng dùng `ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci`; cột thời gian dùng `DATETIME(3)` lưu theo UTC.
- **Phân tách tầng:** Controller chỉ nhận/validate DTO và ủy quyền cho Service; không viết business logic hoặc câu query phức tạp trong Controller.
- **Validation & Lỗi:** Dùng Jakarta Validation trên Request DTO và ném exception nghiệp vụ có `ErrorCode` rõ ràng qua `GlobalExceptionHandler`.
- **Kiểm thử bắt buộc:** Logic chấm điểm, tính giờ, phân quyền RBAC/Ownership và AI fallback phải có Unit Test / Integration Test (Testcontainers MySQL 8).

### 4.2. Frontend (Flutter Web + Mobile)
- **An toàn đa nền tảng:** Tuyệt đối không import `dart:io` trực tiếp ở tầng UI/shared logic (sẽ làm hỏng build Flutter Web). Dùng `Uint8List`, `XFile` và **conditional imports** (`dart.library.html` / `package:web`) cho các dịch vụ phụ thuộc nền tảng như `ExamProctorService`.
- **Toán học & Nhập liệu:** Mọi hiển thị công thức toán dùng widget chuẩn `MathTextRenderer` (`flutter_math_fork`). Luôn hỗ trợ đủ 3 phương thức nhập tự luận: `CustomMathKeyboard` (LaTeX), `HandwritingCanvasPad` (PNG) và `ImagePicker` (ảnh chụp vở).
- **Responsive:** Kiểm tra giao diện trên cả kích thước Desktop (Admin/GV) và Mobile (Học sinh Lớp 1 & Lớp 6) trước khi hoàn thành tính năng UI.

### 4.3. Hạ tầng, CI/CD & Vận hành VPS
- **Flyway tương thích ngược (Expand & Contract):** Vì CD trên VPS hỗ trợ tự động rollback container Backend về phiên bản trước nếu healthcheck fail, mọi migration mới không được xóa/đổi tên cột đang được bản cũ sử dụng trong cùng một đợt phát hành.
- **Tách Endpoint & Cấu hình kết nối:** Không hardcode `localhost` cho API URL hay MinIO endpoint; luôn cấu hình qua biến môi trường (`API_BASE_URL`, `MINIO_INTERNAL_ENDPOINT`, `MINIO_PUBLIC_ENDPOINT`) để hỗ trợ cả VPS production lẫn test trên thiết bị iOS/Android thật (`SPEC §7.4`).
- **Bảo mật VPS Production:** Không publish port `3306` (MySQL) và `9001` (MinIO Console) ra internet trong `docker-compose.prod.yml`; mọi cấu hình Nginx/Compose/Workflow phải quản lý trong Git (`infra/`, `.github/workflows/`), không sửa nóng trực tiếp trên VPS làm lệch mã nguồn.

---

## 5. Quy trình Làm việc Bắt buộc (Workflow)

Mỗi khi thực hiện một task code hoặc sửa đổi thiết kế, Agent phải đi đủ 4 bước:

1. **Bước 1 — Đối chiếu tài liệu:** Đọc phần liên quan trong `docs/SRS.md`, `docs/SPEC.md` và kiểm tra task thuộc Phase nào trong `docs/PLAN.md`.
2. **Bước 2 — Thực hiện & Kiểm thử:** Viết code sạch theo đúng ranh giới module; viết/cập nhật test cho hành vi mới hoặc lỗi vừa sửa.
3. **Bước 3 — Xác minh (Verification):** Chạy test suite và static analysis (`mvn test`, `flutter analyze`, `flutter test`) và xác nhận không có lỗi trước khi báo hoàn thành.
4. **Bước 4 — Đồng bộ Tài liệu & Changelog (BẮT BUỘC):**
   - Nếu thay đổi làm thay đổi yêu cầu, API, schema hoặc kế hoạch: cập nhật đồng bộ `docs/SRS.md`, `docs/SPEC.md`, `docs/PLAN.md`.
   - **Mọi thay đổi đáng kể** (tính năng, sửa lỗi, thay đổi schema, cập nhật tài liệu) **bắt buộc** phải ghi thêm 1 dòng tóm tắt vào mục `## [Unreleased]` trong `CHANGELOG.md` theo đúng quy ước tại đầu file `CHANGELOG.md`.

---

## 6. Những việc Bị cấm (Hard Guardrails)

- Không commit secret, API key (Gemini, S3, JWT secret) hoặc mật khẩu thật vào repository; chỉ dùng biến môi trường và file mẫu `.env.example`.
- Không tự ý bỏ qua kiểm tra `@PreAuthorize` / `OwnershipGuard` để "test cho nhanh".
- Không gửi file nhị phân (ảnh bài làm/đề thi) đi xuyên qua Spring Boot REST JSON; luôn upload trực tiếp lên S3/MinIO qua Presigned URL.
- Không sửa trực tiếp lịch sử các phiên bản đã phát hành trong `CHANGELOG.md` (chỉ thêm vào `[Unreleased]` hoặc cắt release mới theo SemVer).
