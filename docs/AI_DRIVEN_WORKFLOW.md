# Quy trình Phát triển Theo Định hướng AI (AI-Driven Development Workflow)

Tài liệu này mô tả phương pháp **AI-Driven Software Engineering** được áp dụng trực tiếp trong quá trình xây dựng **Hệ thống Ôn tập Kiến thức & Luyện thi Học kỳ**.

---

## 1. Triết lý & Kiến trúc Quy trình

```mermaid
flowchart LR
    S["1. Spec-Driven Context\nAGENTS.md + SRS + SPEC + PLAN"] --> P["2. Structured Plan\nChia Phase nhỏ & DoD rõ ràng"]
    P --> C["3. Guardrailed Implementation\nBackend Spring + Flutter + Infra"]
    C --> V["4. Automated Verification Gates\nMySQL 8 Tests + Flutter Test + Build"]
    V --> T["5. Traceability & Memory\nDEV_LOG + CHANGELOG + PLAN"]
    T --> G["6. Graphify Visualization\nSơ đồ kiến trúc & phụ thuộc"]
```

### 4 Trụ cột AI-Driven được áp dụng:
1. **Spec-Driven Context Engineering:** Toàn bộ mã nguồn được sinh và kiểm chứng từ nguồn chuẩn duy nhất (`AGENTS.md` → `docs/SRS.md` → `docs/SPEC.md` → `docs/PLAN.md`), không code cảm tính.
2. **Hard Domain Invariants (Ràng buộc bất biến):** Mọi luật nghiệp vụ cốt lõi được ép ở cả **Database Schema (Flyway)**, **Backend Guard (`@PreAuthorize`, `OwnershipGuard`, Validation)** và **Automated Tests** (không chỉ ở giao diện).
3. **Verification-First Delivery:** Không coi một Phase là hoàn thành nếu chưa chạy pass test thực tế (`mvnw.cmd test` trên MySQL 8.0 thật, `flutter analyze`, `flutter test`, `flutter build web --release`, E2E Live Smoke Test).
4. **Continuous Contextual Logging:** Mọi thay đổi theo thời gian, quyết định kỹ thuật, lý do chọn phương án và kết quả kiểm thử đều được ghi nối tiếp vào [DEV_LOG.md](./DEV_LOG.md) và tổng hợp vào [CHANGELOG.md](../CHANGELOG.md).

---

## 2. Ma trận Truy vết (Traceability Matrix: SRS ↔ Code ↔ Test)

| Mã yêu cầu | Mô tả tóm tắt | Backend Module / API | Frontend Feature / Widget | Kiểm thử xác minh |
|---|---|---|---|---|
| `FR-AUTH-01..03` | JWT, Đăng ký HS/GV chờ duyệt, Admin khóa TK | `auth/` + `common/security/` | `features/auth/`, `features/admin/admin_users_screen.dart` | `AuthAndRbacIntegrationTest`, `login_screen_test.dart` |
| `FR-CUR-01..02` | Khung 12 lớp (bật Toán 1 & 6), Ma trận đề | `curriculum/` + `V4__seed...sql` | `features/admin/admin_curriculum_screen.dart` | `AuthAndRbacIntegrationTest` |
| `FR-CLS-01..02` | Lớp học, `join_code`, Giao đề Mở/Đóng | `classroom/` | `features/teacher/teacher_classrooms_screen.dart`, `features/student/student_classrooms_screen.dart` | `ExamWorkflowAndAttemptIntegrationTest` |
| `FR-EXM-01..04` | 6 dạng câu hỏi, LaTeX/Ảnh, `CLASS_BANK` toàn quyền, ràng buộc `reference_answer` cho `AI_ASSISTED` | `exam/` | `features/teacher/exam_builder_screen.dart` | `ExamWorkflowAndAttemptIntegrationTest` |
| `FR-REV-01..03` | Duyệt Kho đề chung (`PENDING_REVIEW` → `PUBLISHED`/`REJECTED`), `exam_review_logs` | `exam/` | `features/admin/admin_review_queue_screen.dart` | `ExamWorkflowAndAttemptIntegrationTest` |
| `FR-ATT-01..06` | Chế độ Mở/Đóng, Snapshot đề, không lộ đáp án, Server Timer, Autosave, `ExamProctorService`, 3 cách nhập tự luận | `attempt/` | `features/student/exam_room_screen.dart`, `core/proctor/`, `core/widgets/math/` | `ExamWorkflowAndAttemptIntegrationTest`, `custom_math_keyboard_test.dart`, `exam_proctor_service_test.dart`, `exam_room_widget_test.dart` |
| `FR-GRD-01..04` | `AUTO_RULE`, `AiGradingGateway` bất đồng bộ + Quota + Fallback, GV ghi đè `TEACHER_OVERRIDDEN` | `grading/` | `features/teacher/grading_review_screen.dart`, `features/admin/admin_ai_quota_screen.dart` | `RuleBasedGraderTest`, `AiGradingWorkerTest`, `ExamWorkflowAndAttemptIntegrationTest` |
| `FR-ANA-01..03` | Kết quả, Lời giải mẫu, `Topic Mastery`, Gợi ý ôn tập, Dashboard GV/Admin | `analytics/` | `features/student/attempt_result_screen.dart`, `features/student/weakness_analytics_screen.dart`, `features/teacher/teacher_analytics_screen.dart`, `features/admin/admin_dashboard_screen.dart` | `TopicMasteryServiceTest`, `ExamWorkflowAndAttemptIntegrationTest` |
| `NFR-01..07` | BCrypt, Presigned URL, `utf8mb4_unicode_ci`, Expand & Contract Flyway, CI/CD VPS | `storage/`, `infra/`, `.github/workflows/` | `core/network/`, `core/storage/` | Build Web + Dockerfiles + Live Smoke Test |

---

## 3. Quy tắc Đánh giá & Kiểm soát Rủi ro trong phiên chạy tự động
- Mọi secret sản xuất không được hardcode trong file commit.
- Thay đổi DB chỉ đi qua Flyway `V1`..`V4` mới, tuân thủ *Expand & Contract*.
- Code Flutter dùng chung tuyệt đối không import `dart:io` để bảo đảm build Web sạch 100%.
- Mỗi Phase hoàn tất đều tạo Git commit riêng trên nhánh `feat/ai-driven-mvp` để người dùng dễ review diff từng chặng khi quay lại.
