# Changelog

Mọi thay đổi đáng chú ý của dự án **Hệ thống Ôn tập Kiến thức & Luyện thi Học kỳ** đều phải được ghi nhận tại file này.
Định dạng tuân theo chuẩn [Keep a Changelog 1.1.0](https://keepachangelog.com/en/1.1.0/) và đánh số phiên bản theo [Semantic Versioning (SemVer)](https://semver.org/).

---

## Quy ước cập nhật Changelog (Bắt buộc cho các thay đổi sau này)

1. **Vị trí ghi:** Mọi thay đổi mới chưa phát hành phải ghi vào mục `## [Unreleased]` ngay bên dưới, phân đúng nhóm:
   - `Added`: Tính năng mới, endpoint mới, bảng DB mới, tài liệu mới.
   - `Changed`: Thay đổi hành vi hiện có, cập nhật đặc tả, refactor kiến trúc.
   - `Deprecated`: Tính năng/API sắp loại bỏ.
   - `Removed`: Tính năng/API/tài liệu đã gỡ bỏ.
   - `Fixed`: Sửa lỗi (bug fix).
   - `Security`: Vá lỗi bảo mật, siết phân quyền RBAC/Ownership, kiểm tra upload.
2. **Định dạng mỗi dòng:**
   `- [<PHẠM_VI>] <Mô tả ngắn gọn, rõ tác động nghiệp vụ/kỹ thuật> (<Mã tham chiếu SRS/SPEC nếu có>).`
   - Các tag `<PHẠM_VI>` chuẩn: `[DOCS]`, `[BACKEND]`, `[FRONTEND]`, `[DB]`, `[AI]`, `[INFRA]`.
   - Ví dụ: `- [BACKEND] Cài đặt kiểm tra Ownership cho API giao đề lớp học (FR-CLS-02, SPEC §2.3).`
3. **Khi cắt phiên bản phát hành (Release):**
   - Đổi `## [Unreleased]` thành `## [X.Y.Z] - YYYY-MM-DD`, giữ lại một mục `## [Unreleased]` trống phía trên cho các thay đổi tiếp theo.
   - Không sửa nội dung các phiên bản cũ đã phát hành (trừ đính chính lỗi chính tả rõ ràng).

---

## [Unreleased]

### Added
- `[DB]` Thêm Flyway migration `V5__add_performance_indexes.sql` (tương thích ngược *Expand & Contract*): bổ sung 3 composite index (`idx_exams_pub_filter`, `idx_aa_attempt_status`, `idx_ai_jobs_status_created`) tối ưu lọc Kho đề chung, chấm điểm và hàng đợi AI.
- `[BACKEND]` Wave 3 (`v0.4.0`):
  - `PATCH /api/v1/exams/{id}` (sửa metadata đề), `POST /api/v1/exams/{id}/questions/reorder` (sắp xếp lại câu hỏi), `GET /api/v1/exams/{id}/matrix-check` (đối chiếu cấu trúc đề với `exam_templates`, FR-CUR-02).
  - Nâng cấp `GET /api/v1/exams/public` hỗ trợ lọc theo `semester`, `examType`, `chapterId` và tìm kiếm từ khóa `q`.
  - `PATCH /api/v1/classrooms/{id}` (đổi tên / lưu trữ lớp) và `DELETE /api/v1/classrooms/{id}/assignments/{assignmentId}` (chặn xóa khi đã có bài nộp).
  - `GET /api/v1/assignments/{assignmentId}/export-csv` (xuất bảng điểm CSV chuẩn UTF-8 BOM, bảo vệ bằng `OwnershipGuard`, FR-ANA-03).
  - Mở rộng `GET /api/v1/classrooms/{id}/analytics` với `mostMissedQuestions` (top 5 câu sai nhiều nhất) và `assignmentCompletionRates` (tỷ lệ hoàn thành theo bài giao).
  - `GET /api/v1/admin/ai-jobs` & `POST /api/v1/admin/ai-jobs/{jobId}/retry` (giám sát token, trạng thái, lý do lỗi và chạy lại job AI lỗi/fallback).
  - Bổ sung seed 2 đề Kho chung Học kỳ 2 (Toán Lớp 1 & Lớp 6) trong `DemoDataInitializer` và test suite **`ExamMatrixAndExportIntegrationTest`** — **13/13 Backend tests PASS trên MySQL `8.0.46`**.
- `[FRONTEND]` Wave 3 (`v0.4.0`):
  - Học sinh: thanh tìm kiếm `q` & lọc `Cả năm / HK1 / HK2` (`public_bank_screen.dart`), nút **Gắn cờ xem lại** & **Đồng bộ lại ngay** từ `DraftCache` (`exam_room_screen.dart`), **Auto-polling 3 giây** khi AI đang chấm tự luận (`attempt_result_screen.dart`).
  - Giáo viên: **Sửa câu hỏi**, **Lên/Xuống reorder**, banner **kiểm tra khớp ma trận đề** (`exam_builder_screen.dart`), danh sách bài giao trực tiếp + xóa bài giao + lưu trữ lớp (`teacher_classrooms_screen.dart`), nút **Xuất CSV bảng điểm** (`grading_review_screen.dart`), thẻ **Tỷ lệ hoàn thành**, **Chuyên đề yếu của lớp** & **Câu sai nhiều nhất** (`teacher_analytics_screen.dart`).
  - Admin: **Bảng giám sát AI Grading Jobs** + nút **Thử lại** (`admin_ai_quota_screen.dart`).
- `[DOCS]` Thêm cẩm nang triển khai VPS thực chiến [docs/VPS_DEPLOY_RUNBOOK.md](./docs/VPS_DEPLOY_RUNBOOK.md) (Hardening UFW/Fail2ban, Docker, `.env.prod`, Certbot SSL, cron backup/restore MySQL, GitHub Secrets, xử lý sự cố).
- `[BACKEND]` Bổ sung API bảo mật & hoàn thiện nghiệp vụ SRS: `POST /auth/change-password`, `POST /auth/logout`, `POST /admin/users` (FR-AUTH-02, FR-AUTH-03), `POST /exams/{id}/withdraw-review`, `POST /admin/exams/{id}/archive` (FR-REV-01, FR-REV-02), `GET /attempts/{id}/session` khôi phục phiên `IN_PROGRESS` (tự resume khi gọi `/attempts/start` trùng bài giao đang mở), và trả kèm `studentMediaUrls` / `promptMediaUrls` đã resolve public URL qua `ObjectStorageService`.
- `[BACKEND]` Bổ sung 2 test suite mới: `TopicMasteryServiceTest` (2 tests) và `SecurityAndEdgeCasesIntegrationTest` (IDOR giữa GV/HS, khóa user thu hồi JWT `401`, đổi mật khẩu/logout, `AFTER_DUE_DATE` ẩn đáp án, `OPEN` không ghi vi phạm, `CLOSED` quá hạn tự nộp `409 EXAM_ATTEMPT_EXPIRED`, rút duyệt/lưu trữ đề + `exam_review_logs`, từ chối file sai MIME/quá 5MB) — **12/12 tests PASS trên MySQL `8.0.46`**.
- `[FRONTEND]` Nâng cấp toàn diện UX cho cả 3 vai trò:
  - Học sinh: thêm `attempt_history_screen.dart` (tab `Lịch sử` + nút **"Làm tiếp"** phiên `IN_PROGRESS`), hiển thị ảnh minh họa câu hỏi & ảnh bài làm (phóng to `InteractiveViewer`), khôi phục nháp từ `DraftCache`.
  - Giáo viên: trình soạn đề `exam_builder_screen.dart` đầy đủ cấu hình chi tiết cả **6 dạng câu hỏi** (`SINGLE_CHOICE`, `TRUE_FALSE` 4 ý, `MATCHING`, `FILL_IN_BLANK` nhiều đáp án `|`, `SHORT_ANSWER`/`ESSAY` + `gradingRubric`), upload ảnh minh họa, xóa câu hỏi, rút duyệt, **Clone đề Kho chung về Kho lớp**; quản lý thành viên lớp (`teacher_classrooms_screen.dart` thêm/xóa HS, đổi mã lớp, chính sách công bố lời giải `AFTER_DUE_DATE`); phóng to ảnh bài làm/vẽ tay trong `grading_review_screen.dart`.
  - Admin & Auth: `admin_review_queue_screen.dart` kiểm tra từng câu hỏi + LaTeX + đáp án mẫu + lịch sử review + tab gỡ/lưu trữ; `admin_curriculum_screen.dart` xem cây Chương → Chuyên đề & thêm mới; `admin_users_screen.dart` lọc theo role/status & tạo tài khoản; `profile_screen.dart` đổi mật khẩu & gọi `/auth/logout`.
  - Tests: thêm `essay_and_draft_cache_test.dart` và test fallback LaTeX lỗi — **8/8 Flutter tests PASS** & build Web release thành công (`Wasm dry run succeeded`).
- `[DOCS]` Tạo [README.md](./README.md) hướng dẫn chạy local, kiểm thử, test iPhone thật, deploy VPS và danh sách tài khoản demo; cập nhật [docs/PROJECT_GRAPH.md](./docs/PROJECT_GRAPH.md), [docs/project-graph.html](./docs/project-graph.html) và [docs/DEV_LOG.md](./docs/DEV_LOG.md).
- `[DOCS]` Bổ sung kiến trúc CI/CD (GitHub Actions, GHCR, Android APK CI, iOS manual/release workflow) và đặc tả triển khai VPS Ubuntu (Docker Compose, Nginx + Certbot Auto-SSL, Healthcheck + Auto-Rollback, Backup MySQL định kỳ, Hardening VPS) trong [docs/SPEC.md](./docs/SPEC.md) (§8), [docs/PLAN.md](./docs/PLAN.md) (Phase 0, Phase 6, §4) và [AGENTS.md](./AGENTS.md) (§1, §4.3).
- `[DOCS]` Bổ sung hướng dẫn cấu hình kết nối & kiểm thử trên thiết bị thật (iOS/Android ↔ Local Backend qua IP LAN hoặc HTTPS Tunnel + Nginx local proxy, tách `MINIO_INTERNAL_ENDPOINT` và `MINIO_PUBLIC_ENDPOINT`) trong [docs/SPEC.md](./docs/SPEC.md) (§7.2, §7.4).
- `[DOCS]` Khởi tạo [docs/AI_DRIVEN_WORKFLOW.md](./docs/AI_DRIVEN_WORKFLOW.md) (quy trình AI-Driven + Ma trận truy vết `FR-*` ↔ Code ↔ Test) và [docs/DEV_LOG.md](./docs/DEV_LOG.md) (nhật ký thay đổi theo thời gian thực).
- `[INFRA]` Hoàn thiện Phase 0: `.gitignore`, `.env.example`, `infra/docker-compose.yml`, `infra/docker-compose.prod.yml`, Nginx dev/prod, script deploy/auto-rollback & backup MySQL, `backend/Dockerfile`, `frontend/Dockerfile`, và 4 GitHub Actions workflows (`ci-backend.yml`, `ci-frontend.yml`, `cd-vps.yml`, `release-ios.yml`) (SPEC §7.4, §8).
- `[BACKEND]` Triển khai hoàn chỉnh Spring Boot 3.4.3 (Java 21) Modular Monolith gồm 9 modules (`common`, `auth`, `curriculum`, `classroom`, `exam`, `attempt`, `grading`, `analytics`, `storage`), 4 Flyway migrations (20 bảng MySQL 8.0+ `utf8mb4_unicode_ci` + seed 12 lớp kích hoạt Toán Lớp 1 & 6), `DemoDataInitializer`, và pass 9/9 unit + integration tests trên MySQL `8.0.46` (FR-AUTH, FR-CUR, FR-CLS, FR-EXM, FR-REV, FR-ATT, FR-GRD, FR-ANA).
- `[AI]` Cài đặt cổng `AiGradingGateway` + `GeminiAiGradingGateway` (đối chiếu đáp án mẫu, hỗ trợ ảnh/LaTeX, fallback cục bộ khi chưa có `GEMINI_API_KEY`) và `AiGradingWorker` bất đồng bộ có kiểm tra quota, retry 3 lần, fallback `PENDING_MANUAL_REVIEW` và clamp điểm (SPEC §6.2).
- `[FRONTEND]` Hoàn thiện ứng dụng Flutter 3.50.2 (Web Responsive + Android + iOS) cho cả 3 role (`ADMIN`, `TEACHER`, `STUDENT`): theme thích ứng Lớp 1 / Lớp 6+, `MathTextRenderer` (`flutter_math_fork`), `CustomMathKeyboard` 3 tab (1–12), `HandwritingCanvasPad` xuất PNG, `EssayAnswerInput` 3 phương thức, `ExamProctorService` đa nền tảng (`package:web` + `WidgetsBindingObserver`), phòng thi Mở/Đóng, màn hình soạn đề 2 cột, chấm/ghi đè điểm AI, duyệt Kho chung & AI Quota. Pass 5/5 Flutter tests và build thành công `build/web` (SPEC §3).
- `[BACKEND]` Xác minh Live E2E Smoke Test 11/11 bước trên `MySQL 8.0.46` (`edu_review_dev`): Healthcheck UP, Admin overview, Grade 1 & 6 curriculum, `TOAN6A` CLOSED attempt (`answerLeaked=False`), proctor event, submit (`6.00`), AI worker (`9.20`), GV ghi đè `TEACHER_OVERRIDDEN` (`9.50/10.00`), và `student_topic_mastery` (`4 topics`).
- `[DOCS]` Bổ sung [docs/PROJECT_GRAPH.md](./docs/PROJECT_GRAPH.md) (4 sơ đồ Mermaid + thống kê mã nguồn & trạng thái Graphify MCP) và [docs/project-graph.html](./docs/project-graph.html) (bản đồ kiến trúc tương tác offline).

### Changed
- *(Chưa có thay đổi mới)*

### Deprecated
- *(Chưa có thay đổi mới)*

### Removed
- *(Chưa có thay đổi mới)*

### Fixed
- `[BACKEND]` Thêm `@Transactional(noRollbackFor = BusinessException.class)` cho `AttemptService.saveAnswer` để đảm bảo trạng thái `AUTO_SUBMITTED`/`GRADED` được commit bền vững khi trả về lỗi `409 EXAM_ATTEMPT_EXPIRED` cho request autosave quá hạn.

### Security
- *(Chưa có thay đổi mới)*

---

## [0.1.0] - 2026-12-16

### Added
- `[DOCS]` Khởi tạo bộ tài liệu nền tảng hoàn chỉnh bằng tiếng Việt cho dự án (chưa triển khai mã nguồn):
  - [AGENTS.md](./AGENTS.md): Quy ước bắt buộc, luật bất biến nghiệp vụ và quy trình làm việc cho AI Coding Agents.
  - [docs/SRS.md](./docs/SRS.md): Đặc tả yêu cầu phần mềm cho 3 vai trò (`ADMIN`, `TEACHER`, `STUDENT`), phạm vi MVP môn Toán Lớp 1 & Lớp 6 trên nền tảng mở rộng 12 lớp, mô hình Kho đề chung (Admin duyệt) kết hợp Kho đề lớp học (Giáo viên toàn quyền), chế độ làm bài Mở/Đóng, giám sát cơ bản và chấm điểm kết hợp (`AUTO_RULE`, `MANUAL`, `AI_ASSISTED` đối chiếu đáp án mẫu + Giáo viên ghi đè).
  - [docs/SPEC.md](./docs/SPEC.md): Đặc tả kỹ thuật cho kiến trúc Flutter 3.x (Web Responsive + Mobile) + Spring Boot 3.x Modular Monolith (Java 21) + MySQL 8.0+ (`InnoDB`, `utf8mb4_unicode_ci`) + Object Storage S3/MinIO + Spring AI (`AiGradingGateway` / Gemini Multimodal API); bao gồm ERD, schema các bảng, JSON payload, REST API contract, Custom Math Keyboard (LaTeX), Canvas vẽ tay, chụp ảnh bài làm và `ExamProctorService`.
  - [docs/PLAN.md](./docs/PLAN.md): Kế hoạch triển khai chi tiết từ Phase 0 đến Phase 6 hướng tới bản MVP `v1.0.0`, lộ trình mở rộng 12 lớp và bảng quản trị rủi ro.
  - [CHANGELOG.md](./CHANGELOG.md): Thiết lập chuẩn Keep a Changelog và quy ước ghi nhận thay đổi cho các giai đoạn sau.
