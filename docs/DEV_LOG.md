# Nhật ký Phát triển theo Ngữ cảnh & Thời gian (DEV_LOG.md)

Tài liệu này ghi lại chi tiết **từng thay đổi, từng file đã tạo/sửa, lý do kỹ thuật, quyết định thiết kế và kết quả xác minh** theo đúng mốc thời gian thực trong quá trình phát triển **Hệ thống Ôn tập Kiến thức & Luyện thi Học kỳ** trên nhánh `feat/ai-driven-mvp`.

- **Tài liệu liên quan:** [AGENTS.md](../AGENTS.md) | [SRS.md](./SRS.md) | [SPEC.md](./SPEC.md) | [PLAN.md](./PLAN.md) | [AI_DRIVEN_WORKFLOW.md](./AI_DRIVEN_WORKFLOW.md) | [CHANGELOG.md](../CHANGELOG.md)

---

## [2026-12-21 03:50:53 +07:00] — Khởi động phiên AI-Driven & Nhánh `feat/ai-driven-mvp`

### Ngữ cảnh
- Người dùng cho phép triển khai tối đa toàn bộ dự án theo các phương án khuyến nghị, áp dụng quy trình AI-Driven, test trực tiếp trên MySQL local (`MySQL80`), ghi lại toàn bộ thay đổi theo thời gian & ngữ cảnh, đẩy code lên nhánh mới (không sửa `main`), và dùng Graphify vẽ sơ đồ dự án trực quan.

### Khảo sát môi trường thực tế
- **Git:** Nhánh ban đầu `main`, remote `origin = https://github.com/HigaWateru/review-knowlegde-for-student-app.git`. Đã tạo và chuyển sang nhánh `feat/ai-driven-mvp`.
- **Java:** OpenJDK Temurin `21.0.11+10` LTS. Không có global `mvn` → quyết định tạo Maven Wrapper (`backend/mvnw`, `backend/mvnw.cmd`, Maven `3.9.9`).
- **Flutter / Dart:** Flutter `3.50.2` (stable) / Dart `3.14.2`.
- **MySQL:** Dịch vụ Windows `MySQL80` đang `Running` trên `localhost:3306` (`root` / `123456`).
- **Docker:** CLI có sẵn nhưng Docker Desktop daemon đang tắt → vẫn xây dựng đầy đủ file Docker/Compose/Nginx/Certbot/CI-CD, đồng thời hỗ trợ `STORAGE_MODE=local` cho dev không Docker và test tích hợp trực tiếp trên `MySQL80`.
- **Graphify MCP:** Repo `HigaWateru/review-knowlegde-for-student-app` ở trạng thái `ready`.

### Các file khởi tạo ban đầu
- `.gitignore`: Chặn secrets (`.env`, `.env.prod`, keystore, key), `local-storage/`, `backups/`, `backend/target/`, `frontend/build/`, `.dart_tool/`, v.v.
- `.env.example`: Mẫu biến môi trường cho MySQL 8, JWT, CORS, `STORAGE_MODE` (`s3`/`local`), `MINIO_INTERNAL_ENDPOINT`/`MINIO_PUBLIC_ENDPOINT`, Gemini API, VPS SSL/GHCR.
- `docs/AI_DRIVEN_WORKFLOW.md`: Tài liệu quy trình AI-Driven & Ma trận truy vết `FR-*` ↔ Backend ↔ Frontend ↔ Test.
- `docs/DEV_LOG.md`: File nhật ký này.

---

## [2026-12-21 03:52:00 +07:00] — Hoàn thành Phase 0 (Hạ tầng Docker, Nginx, VPS Scripts, CI/CD)

### Ngữ cảnh
- Thiết lập toàn bộ hạ tầng dev/prod theo `docs/SPEC.md §7.4` & `§8` và `docs/PLAN.md` (Phase 0).

### Files đã tạo
- `infra/docker-compose.yml`: Stack dev gồm MySQL 8.0 (`utf8mb4_unicode_ci`), MinIO, `minio-init` tạo bucket, và `nginx-proxy` (port `8088` gộp `/api/*` + `/storage/*` cho test iPhone thật).
- `infra/docker-compose.prod.yml`: Stack production VPS Ubuntu (Nginx + Certbot Auto-Renew + Flutter Web + Spring Boot + MySQL 8 không publish `3306` + MinIO không publish `9001`), có healthcheck, giới hạn RAM JVM `-Xmx1280m` & `innodb-buffer-pool-size=1G`, xoay vòng log `max-size: 10m`.
- `infra/nginx/nginx.dev.conf`, `infra/nginx/nginx.prod.conf`: Cấu hình Reverse Proxy SSL TLSv1.2/1.3, chặn `/actuator/` public, proxy `/storage/` tắt buffering để Presigned URL mượt.
- `infra/scripts/deploy-vps.sh`: Script CD tự động backup MySQL trước khi nâng cấp, pull GHCR, lưu `PREVIOUS_TAG`, poll `/actuator/health` 90s và tự động rollback nếu lỗi.
- `infra/scripts/backup-mysql.sh`: Script cron backup MySQL `--single-transaction | gzip` với retention 14 ngày.
- `backend/Dockerfile`, `frontend/Dockerfile`: Multi-stage Dockerfiles tối ưu kích thước image, user non-root `spring`.
- `.github/workflows/ci-backend.yml`: CI Backend dùng service MySQL 8.0, `./mvnw verify`, verify Docker build.
- `.github/workflows/ci-frontend.yml`: CI Flutter Web + `flutter analyze` + `flutter test` + build & upload artifact Android APK.
- `.github/workflows/cd-vps.yml`: CD push GHCR + SSH deploy qua `deploy-vps.sh`.
- `.github/workflows/release-ios.yml`: Workflow thủ công / release tag tách riêng tiết kiệm quota macOS runner.

### Quyết định kỹ thuật
- Trong `infra/docker-compose.prod.yml`, cổng `8080` của `backend` chỉ bind `127.0.0.1:8080:8080` để script deploy probe `/actuator/health` cục bộ trên VPS mà không mở cổng ra internet.

---

## [2026-12-21 04:00:56 +07:00] — Hoàn thành Backend Spring Boot 3.4.3 + MySQL 8.0 + Flyway & Pass 9/9 Tests

### Ngữ cảnh
- Triển khai toàn bộ các module Backend theo `docs/SPEC.md §2, §4, §5, §6` và xác minh trực tiếp trên dịch vụ `MySQL80` (`edu_review_test`, MySQL `8.0.46`).

### Thay đổi chính (83 Java source files + 4 Flyway SQL + 3 test suites)
- **Maven Wrapper & Config:** `backend/pom.xml`, `backend/mvnw`, `backend/mvnw.cmd` (Apache Maven `3.9.9` + Java `21 LTS`), `application*.yml` (`dev`, `test`, `prod`).
- **Flyway Migrations (20 bảng `InnoDB` `utf8mb4_unicode_ci` `DATETIME(3)` UTC):**
  - `V1__init_auth_and_curriculum.sql`: `grades`, `subjects`, `grade_subjects`, `chapters`, `topics`, `exam_templates`, `users`, `refresh_tokens`.
  - `V2__init_classroom_and_exam.sql`: `classrooms`, `classroom_members`, `exams`, `exam_questions`, `exam_review_logs`, `classroom_assignments`.
  - `V3__init_attempt_grading_analytics.sql`: `exam_attempts`, `attempt_answers`, `proctor_events`, `ai_grading_jobs`, `ai_quota_configs`, `student_topic_mastery`.
  - `V4__seed_curriculum_and_demo_data.sql`: Seed khung 12 lớp (bật Toán Lớp 1 & Lớp 6 theo CT GDPT 2018), ma trận đề mẫu, hạn mức AI mặc định.
- **Modules Backend (`com.eduplatform.backend.*`):**
  - `common`: `ApiResponse`, `ErrorResponse`, `ErrorCode`, `GlobalExceptionHandler`, `JwtService`, `JwtAuthenticationFilter`, `SecurityConfig`, `OwnershipGuard`, `DemoDataInitializer` (profile `dev`).
  - `auth`: Đăng ký (HS `ACTIVE`, GV `PENDING_APPROVAL`), Login/Refresh JWT, Admin duyệt GV / khóa tài khoản (thu hồi refresh token).
  - `curriculum`, `classroom`, `exam` (ranh giới `CLASS_BANK` toàn quyền GV vs `PUBLIC_BANK` qua `PENDING_REVIEW` → Admin duyệt/từ chối + `exam_review_logs`; ép buộc `reference_answer` cho `AI_ASSISTED`).
  - `attempt`: Snapshot bất biến vào `attempt_answers.question_snapshot`, không lộ đáp án khi `IN_PROGRESS`, `server_deadline_at` + auto-submit scheduler, `proctor_events` chỉ ghi khi `CLOSED`.
  - `grading`: `RuleBasedGrader` (4 dạng tự chấm), `AiGradingGateway` + `GeminiAiGradingGateway` (gọi Gemini Multimodal REST hoặc đối chiếu cục bộ dev khi chưa có API key), `AiGradingWorker` (quota, retry 3 lần, fallback `PENDING_MANUAL_REVIEW`, clamp score), `GradingController` (`TEACHER_OVERRIDDEN`, Admin AI Quota).
  - `analytics`: `TopicMasteryService` (`is_weak` khi `< 60%` & `>= 3` câu, gợi ý tối đa 3 đề `PUBLIC_BANK` `PUBLISHED`), thống kê lớp & Admin overview.
  - `storage`: `ObjectStorageService` (hỗ trợ cả `s3`/MinIO tách `MINIO_INTERNAL_ENDPOINT`/`MINIO_PUBLIC_ENDPOINT` và `local` dev mode).

### Sự cố phát hiện & Cách xử lý (AI-Driven Verification Loop)
- **Lỗi 1:** `mvnw.cmd` bị vỡ dấu nháy khi gọi PowerShell lần đầu → đã tải Maven `3.9.9` vào cache wrapper và sửa lại quoting `$env:DIST_DIR` trong `mvnw.cmd`.
- **Lỗi 2:** Hibernate `6.6.8` `ddl-auto: validate` báo lệch kiểu `tinyint unsigned` vs `integer` tại `ai_grading_jobs.retry_count` → bổ sung `@JdbcTypeCode(SqlTypes.TINYINT)` trên 6 trường entity (`retryCount`, `levelNumber`, `semester` ×3, `maxAttempts`).
- **Lỗi 3:** Hibernate `ddl-auto: validate` báo lệch kiểu `enum` vs `varchar` → bổ sung `columnDefinition = "ENUM(...)"` khớp 100% Flyway SQL trên 12 entity.

### Kết quả kiểm thử (`.\mvnw.cmd test -B` trên MySQL `8.0.46`)
- `RuleBasedGraderTest`: **4/4 PASSED**
- `AiGradingWorkerTest`: **4/4 PASSED**
- `EduReviewIntegrationTest` (chạy trên MySQL 8 thật): **1/1 PASSED**
- **Tổng:** `Tests run: 9, Failures: 0, Errors: 0, Skipped: 0 — BUILD SUCCESS` (20.6s).

---

## [2026-12-21 04:06:20 +07:00] — Hoàn thành Frontend Flutter 3.50.2 (Web + Android + iOS) & Build Web Release

### Ngữ cảnh
- Hoàn thiện toàn bộ giao diện responsive cho 3 vai trò (`ADMIN`, `TEACHER`, `STUDENT`), hỗ trợ cả Desktop (`NavigationRail` >= 1024px) và Mobile (`NavigationBar` < 1024px), cùng bộ công cụ toán học đa phương thức & giám sát đa nền tảng theo `docs/SPEC.md §3`.

### Các nhóm file đã tạo
- **Cấu hình & Đa nền tảng:** `frontend/pubspec.yaml`, `frontend/ios/Runner/Info.plist` (quyền camera/thư viện ảnh + `NSAllowsLocalNetworking=true` dev theo `SPEC §7.4`).
- **Core (`frontend/lib/core/`):**
  - `config/env_config.dart`, `network/dio_client.dart` (JWT interceptor + auto-refresh + Presigned URL upload), `storage/token_storage.dart`, `storage/draft_cache.dart` (lưu nháp cục bộ không dùng `dart:io`).
  - `theme/app_theme.dart`: Material 3 chuẩn + **Theme chữ to thân thiện Lớp 1 (`grade1Friendly`)**.
  - `models/app_models.dart`, `providers/app_providers.dart` (Riverpod), `widgets/responsive_shell.dart`.
  - `proctor/`: `exam_proctor_service.dart` + conditional imports (`exam_proctor_stub.dart`, `exam_proctor_web.dart` dùng `package:web`, `exam_proctor_mobile.dart` dùng `WidgetsBindingObserver`). Tắt hoàn toàn ở `OPEN`, bật duy nhất ở `CLOSED`.
  - `widgets/math/`: `math_text_renderer.dart` (`flutter_math_fork`), `custom_math_keyboard.dart` (3 tab: Cơ bản 1–6, Đại số 6–12 gồm phân số/số mũ/căn/logarit, Hình & Tập hợp), `handwriting_canvas_pad.dart` (xuất PNG `Uint8List`), `essay_answer_input.dart` (3 phương thức nhập tự luận).
- **Features (`frontend/lib/features/`):**
  - `auth/`: `login_screen.dart` (có nút điền nhanh tài khoản demo dev), `register_screen.dart`, `profile_screen.dart`.
  - `student/`: `public_bank_screen.dart`, `student_classrooms_screen.dart`, `exam_room_screen.dart` (đủ 6 dạng câu hỏi, server countdown, autosave + offline cache, cảnh báo giám sát `CLOSED`), `attempt_result_screen.dart`, `weakness_analytics_screen.dart`.
  - `teacher/`: `teacher_classrooms_screen.dart`, `exam_builder_screen.dart` (2 cột Desktop, preview LaTeX realtime, validate `reference_answer` cho `AI_ASSISTED`), `grading_review_screen.dart` (chia đôi màn hình, log giám sát, ghi đè điểm `TEACHER_OVERRIDDEN`), `teacher_analytics_screen.dart`.
  - `admin/`: `admin_dashboard_screen.dart`, `admin_users_screen.dart`, `admin_curriculum_screen.dart`, `admin_review_queue_screen.dart`, `admin_ai_quota_screen.dart`.
- **Entry & Tests:** `frontend/lib/main.dart` (`go_router` role guards), `frontend/test/{widget_test,custom_math_keyboard_test,exam_proctor_service_test}.dart`.

### Sự cố phát hiện & Cách xử lý
- `flutter analyze` báo 1 gợi ý `use_build_context_synchronously` tại `essay_answer_input.dart:126` → sửa gọn kiểm tra `if (!mounted) return;` trước `setState` và `ScaffoldMessenger`. (Các dòng `info` về deprecation của `package:flutter/material.dart` trên Flutter `3.50.2` là thông báo nâng cấp SDK tương lai, không ảnh hưởng compile/runtime.)

### Kết quả kiểm thử & Build
- `flutter analyze --no-pub`: **0 errors, 0 warnings**.
- `flutter test --no-pub`: **5/5 PASSED**.
- `flutter build web --release --no-pub`: **SUCCESS** (97.2s, **Wasm dry run succeeded** — không rò rỉ `dart:io`).

---

## [2026-12-21 04:09:12 +07:00] — E2E Live Smoke Test 11 bước trên `MySQL80` (`edu_review_dev`)

### Ngữ cảnh
- Chạy thực tế file JAR Spring Boot `edu-review-backend-0.2.0.jar` ở profile `dev` (port `18080`) kết nối trực tiếp vào `MySQL80` (`edu_review_dev`, MySQL `8.0.46`) để xác minh toàn bộ luồng nghiệp vụ end-to-end với dữ liệu demo seed từ `DemoDataInitializer`.

### Phát hiện trong quá trình test live
1. **Timing seed BCrypt(12):** Tomcat mở cổng `18080` & `/actuator/health = UP` trước khi `ApplicationRunner` (`DemoDataInitializer`) hoàn tất băm BCrypt(12) cho 5 tài khoản demo. Khi đợi dòng log `Seeded demo accounts`, toàn bộ dữ liệu demo (`admin`, `teacher1`, `teacher_pending`, `student1`, `student6`, lớp `TOAN1A`, `TOAN6A`, đề Kho chung Lớp 1 & Lớp 6, đề chờ duyệt) xuất hiện đầy đủ.
2. **PowerShell UTF-8 body:** Lần gọi đầu tiên với chuỗi tiếng Việt không ép UTF-8 bytes trên PowerShell `5.1` gây lỗi decode JSON `500` tại `PUT /attempt-answers/{id}/grade`; gửi đúng `[System.Text.Encoding]::UTF8.GetBytes(...)` kèm `charset=utf-8` chạy sạch 100%.

### Kết quả 11/11 bước Live E2E (`PASSED`)
1. `GET /actuator/health`: **`UP`**
2. `GET /admin/analytics/overview`: `students=2, teachers=2, pendingTeachers=1, pendingReviewExams=1, publishedPublicExams=2, aiQuota=0/500`
3. `GET /curriculum/grades`: `Lớp 1, Lớp 6` (từ khung 12 lớp seed trong `V4`)
4. `GET /classrooms/teaching` (`teacher1`): `Toán 6A1 - HK1` (`joinCode=TOAN6A`), tìm thấy bài giao `CLOSED` (`assignmentId=1`)
5. `POST /attempts/start` (`student6`, `CLOSED`): Attempt `#1`, `serverDeadlineAt=2026-12-20T21:23:47.054816Z`, **`answerLeaked=False`** (không rò rỉ `answerKey`/`referenceAnswer`/`correctOption`/`solutionExplanation`)
6. `POST /attempts/1/proctor-events` (`TAB_HIDDEN`, `WEB`): `recorded=True, violationCount=1`
7. `POST /attempts/1/submit`: `status=GRADING, autoScore=6.00/10.00`
8. Sau khi `AiGradingWorker` chạy nền: `status=GRADED, totalScore=9.20/10.00, Q4=AI_GRADED (3.20/4.0, conf=0.780)`
9. `PUT /attempt-answers/{q4}/grade` (`teacher1`): **`status=TEACHER_OVERRIDDEN, score=3.50`**
10. `GET /students/me/weaknesses` (`student6`): **`4 topics tracked`** trong `student_topic_mastery`
11. `GET /attempts/1/result`: **`9.50/10.00`** (`Q4=TEACHER_OVERRIDDEN`) — tự động tính lại tổng điểm chính xác sau khi GV ghi đè!

---

## [2026-12-21 04:12:00 +07:00] — Push nhánh `feat/ai-driven-mvp` & Tạo Sơ đồ Dự án Trực quan (Graphify)

### Kết quả Git & Graphify MCP
- **Push GitHub:** Đã push nhánh `feat/ai-driven-mvp` lên `origin` (`https://github.com/HigaWateru/review-knowlegde-for-student-app.git`). **Không chạm nhánh `main`.**
- **Graphify `graph_stats` (trên default branch `main`, commit `bfe52ff`):** `n_nodes=38`, `n_edges=43`, `n_communities=4`.
- **Graphify `index_repository(branch="feat/ai-driven-mvp")`:** Gói hiện tại yêu cầu gói trả phí để index nhánh phụ (`plan_upgrade_required`); sau khi merge PR vào `main`, gọi lại `index_repository` (không truyền `branch`) sẽ index trọn vẹn mã nguồn mới.

### Files trực quan đã tạo
- `docs/PROJECT_GRAPH.md`: 4 sơ đồ Mermaid (Kiến trúc tổng thể & VPS, Đồ thị phụ thuộc 9 modules Backend, Cây kiến trúc Flutter Web+Mobile, Luồng Chấm điểm kết hợp & Giám sát Chế độ Đóng) + thống kê mã nguồn thực tế (`83` Java main, `3` Java test, `4` SQL Flyway, `34` Dart lib, `3` Dart test, `4` CI/CD workflows, `6` infra files).
- `docs/project-graph.html`: Bản đồ kiến trúc tương tác offline (SVG + JS, dark mode, zoom/pan, lọc tầng, tìm kiếm, inspector xem file & mã `FR-*`).

---

## [2026-12-21 04:17:59 +07:00] — Đợt nâng cấp `v0.3.0`: Hardening Bảo mật, Full 6-Type Exam Builder, Attempt Resume, Admin Inspector & README

### Thay đổi chính (Backend — commit `4d06389`)
- `auth/AuthDtos.java`, `AuthService.java`, `AuthController.java`: Thêm `POST /auth/change-password`, `POST /auth/logout`, `POST /admin/users`.
- `exam/ExamService.java`, `ExamController.java`: Thêm `POST /exams/{id}/withdraw-review` (`PENDING_REVIEW` → `DRAFT`) và `POST /admin/exams/{id}/archive` (`PUBLISHED` → `ARCHIVED`), ghi vết `exam_review_logs`.
- `attempt/ExamAttemptRepository.java`, `AttemptService.java`, `AttemptController.java`: Thêm `GET /attempts/{id}/session`, tự động resume phiên `IN_PROGRESS` trong `startAttempt`, resolve `promptMediaUrls`/`studentMediaUrls`, và sửa `@Transactional(noRollbackFor = BusinessException.class)` trên `saveAnswer` để trạng thái `AUTO_SUBMITTED`/`GRADED` không bị rollback khi ném `409 EXAM_ATTEMPT_EXPIRED`.
- `grading/GradingController.java`: Bổ sung `studentMediaUrls` phục vụ zoom ảnh bài làm/vẽ tay.
- **Tests mới:** `TopicMasteryServiceTest.java` (2 tests) & `SecurityAndEdgeCasesIntegrationTest.java` (IDOR, locked user `401`, password change/logout, `OPEN` proctor off, `AFTER_DUE_DATE` solution masking, `withdraw-review`/`archive`, storage MIME/size validation).
- **Xác minh:** `.\mvnw.cmd test -B` trên `MySQL 8.0.46` → **`Tests run: 12, Failures: 0, Errors: 0, Skipped: 0 — BUILD SUCCESS`**.

### Thay đổi chính (Frontend — commit `ad2da6e`)
- `features/student/attempt_history_screen.dart` (mới) + cập nhật `main.dart` (tab `Lịch sử` & route param `attemptId`), `exam_room_screen.dart` (resume session, hiển thị ảnh câu hỏi, khôi phục `DraftCache`), `attempt_result_screen.dart` (zoom ảnh bài làm).
- `features/teacher/teacher_classrooms_screen.dart` (quản lý thành viên lớp thêm/xóa HS, đổi mã lớp, chọn `solutionReleasePolicy`), `exam_builder_screen.dart` (soạn đầy đủ cả 6 dạng câu, `gradingRubric`, upload ảnh minh họa, xóa câu hỏi, rút duyệt, clone đề Kho chung), `grading_review_screen.dart` (`InteractiveViewer` zoom/pan ảnh bài làm/vẽ tay).
- `features/admin/admin_review_queue_screen.dart` (inspector xem chi tiết câu hỏi/LaTeX/đáp án mẫu/review logs + tab gỡ/lưu trữ), `admin_curriculum_screen.dart` (xem cây & thêm Chương/Chuyên đề), `admin_users_screen.dart` (lọc role/status + tạo tài khoản).
- `features/auth/profile_screen.dart` (đổi mật khẩu + gọi `/auth/logout`).
- `test/essay_and_draft_cache_test.dart` (mới) + test fallback LaTeX lỗi trong `custom_math_keyboard_test.dart`.
- **Xác minh:** `flutter analyze --no-pub` (0 errors/warnings), `flutter test --no-pub` (**8/8 PASSED**), `flutter build web --release --no-pub` (**SUCCESS, 46.5s, Wasm dry run succeeded**).

### Tài liệu tổng hợp
- Tạo `README.md`, cập nhật `CHANGELOG.md`, `docs/PROJECT_GRAPH.md`, `docs/project-graph.html`.

---

## [2026-12-21 04:27:51 +07:00] — Wave 3 (`v0.4.0`): Flyway V5, Matrix Check, CSV Export, AI Job Monitor & VPS Runbook

### Thay đổi chính (Backend — commit `4d68a9d`)
- `db/migration/V5__add_performance_indexes.sql`: Thêm 3 composite index (*Expand & Contract* an toàn rollback).
- `exam/ExamService.java`, `ExamController.java`: Thêm `PATCH /exams/{id}`, `POST /exams/{id}/questions/reorder`, `GET /exams/{id}/matrix-check`, mở rộng `GET /exams/public` lọc `semester`, `examType`, `chapterId`, `q`.
- `classroom/ClassroomService.java`, `ClassroomController.java`: Thêm `PATCH /classrooms/{id}`, `DELETE /classrooms/{id}/assignments/{assignmentId}` (chặn xóa khi đã có bài nộp).
- `grading/GradingController.java`, `AiGradingJob.java`, `AiGradingJobRepository.java`: Thêm `GET /assignments/{id}/export-csv` (UTF-8 BOM + `OwnershipGuard`), `GET /admin/ai-jobs`, `POST /admin/ai-jobs/{id}/retry`.
- `analytics/AnalyticsController.java`: Bổ sung `mostMissedQuestions` (top 5) & `assignmentCompletionRates`.
- `common/config/DemoDataInitializer.java`: Bổ sung 2 đề Kho chung HK2 (Toán Lớp 1 & Lớp 6).
- `ExamMatrixAndExportIntegrationTest.java`: **13/13 Backend tests PASS** trên `MySQL 8.0.46`.

### Thay đổi chính (Frontend — commit `93fc35c`)
- `public_bank_screen.dart` (search `q` + lọc HK1/HK2), `exam_room_screen.dart` (gắn cờ xem lại + nút đồng bộ lại từ `DraftCache`), `attempt_result_screen.dart` (auto-polling 3s khi AI đang chấm).
- `exam_builder_screen.dart` (sửa câu hỏi, lên/xuống reorder, hiển thị khớp ma trận đề), `teacher_classrooms_screen.dart` (danh sách bài giao trực tiếp + xóa bài giao + lưu trữ lớp), `grading_review_screen.dart` (xuất/sao chép CSV), `teacher_analytics_screen.dart` (tỷ lệ hoàn thành, chuyên đề yếu lớp, câu sai nhiều nhất).
- `admin_ai_quota_screen.dart` (bảng giám sát AI Grading Jobs + nút retry).
- **Xác minh Frontend:** `flutter analyze --no-pub` (0 errors/warnings), `flutter test --no-pub` (**8/8 PASS**), `flutter build web --release --no-pub` (**SUCCESS, 47.3s, Wasm dry run succeeded**).

### Live E2E Check `v0.4.0` trên `edu_review_dev` (`MySQL 8.0.46`)
- `GET /admin/ai-jobs`: `pending=0, succeeded=1, fallback=0, totalTokens=15`
- `GET /exams/{id}/matrix-check`: `hasTemplate=False, actualTotalScore=10.00`
- `GET /assignments/1/export-csv`: UTF-8 BOM + header chuẩn (`182 bytes`)
- `GET /classrooms/{id}/analytics`: `missedQuestions=4, completionRates=2, avgScore=9.50`

### Tài liệu bổ sung
- Tạo `docs/VPS_DEPLOY_RUNBOOK.md` (A–Z Ubuntu + UFW + Docker + Nginx + Certbot + Backup/Restore + Troubleshooting).







