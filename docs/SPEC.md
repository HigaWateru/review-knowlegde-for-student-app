# Đặc tả Kỹ thuật (SPEC) — Hệ thống Ôn tập Kiến thức & Luyện thi Học kỳ

- **Phiên bản tài liệu:** 1.0.0
- **Ngày cập nhật:** 2026-12-16
- **Tài liệu liên quan:** [SRS.md](./SRS.md) | [PLAN.md](./PLAN.md) | [AGENTS.md](../AGENTS.md) | [CHANGELOG.md](../CHANGELOG.md)

---

## 1. Kiến trúc tổng thể hệ thống

Hệ thống theo kiến trúc **Client–Server tách biệt**, gồm 1 codebase **Flutter (Web + Mobile)** giao tiếp với 1 backend **Spring Boot (Modular Monolith)** qua **REST API (JSON)** và xác thực **JWT**. Cơ sở dữ liệu chính là **MySQL 8.0+**, file phương tiện lưu trên **Object Storage chuẩn S3 (MinIO/S3/R2)**, và chấm bài tự luận hỗ trợ AI kết nối qua **Spring AI (`AiGradingGateway`)** mặc định sử dụng **Gemini Multimodal API**.

```mermaid
flowchart TB
    subgraph Clients["Client Apps - Flutter 3.x"]
        WebApp["Flutter Web Responsive\nAdmin / Giáo viên / Học sinh"]
        MobileApp["Flutter Mobile Android & iOS\nHọc sinh / Giáo viên"]
    end

    subgraph Backend["Backend - Spring Boot 3.x Modular Monolith"]
        Gateway["REST API + Spring Security JWT & RBAC"]
        CoreModules["Modules: Auth, Curriculum, Classroom,\nExam, Review, Attempt, Analytics"]
        GradingEngine["Hybrid Grading Engine\nRule-based + Async AI Queue"]
        AiPort["Interface: AiGradingGateway"]
    end

    subgraph Infra["Data & External Services"]
        MySQL["MySQL 8.0+ InnoDB\nQuan hệ + JSON + Outbox/Job Queue"]
        Storage["Object Storage S3 / MinIO\nẢnh đề thi, Canvas PNG, Ảnh bài làm"]
        Gemini["Gemini Multimodal API\nĐọc text/LaTeX/ảnh & đối chiếu đáp án mẫu"]
    end

    WebApp -->|HTTPS REST + JWT| Gateway
    MobileApp -->|HTTPS REST + JWT| Gateway
    WebApp -->|Presigned URL Upload/Download| Storage
    MobileApp -->|Presigned URL Upload/Download| Storage

    Gateway --> CoreModules
    CoreModules --> MySQL
    CoreModules --> GradingEngine
    GradingEngine --> MySQL
    GradingEngine --> AiPort
    AiPort -->|Spring AI| Gemini
```

### Quyết định kiến trúc cốt lõi
1. **Modular Monolith trên Spring Boot 3.x (Java 21):** Phù hợp giai đoạn MVP lẫn mở rộng 12 lớp; đảm bảo giao dịch ACID cho quy trình nộp bài/duyệt đề, đồng thời tách module rõ ràng theo ranh giới nghiệp vụ.
2. **Cổng trừu tượng `AiGradingGateway`:** Tách biệt hoàn toàn nghiệp vụ chấm điểm với nhà cung cấp AI. Có thể đổi từ Gemini sang OpenAI hoặc tách sang microservice Python (Flask/FastAPI) trong tương lai mà không sửa bảng dữ liệu hay API client.
3. **MySQL 8.0+ làm kho dữ liệu duy nhất cho MVP:** Tận dụng cột `JSON` chuẩn của MySQL 8 để lưu cấu trúc linh hoạt của từng dạng câu hỏi/đáp án cho 12 lớp và dùng bảng `ai_grading_jobs` làm hàng đợi chấm AI bền vững (không cần thêm Redis/RabbitMQ ở giai đoạn đầu).

---

## 2. Kiến trúc Backend (Spring Boot 3.x — Java 21)

### 2.1. Công nghệ & Thư viện chuẩn
- **Runtime:** Java 21 LTS, Spring Boot 3.3+ (hoặc bản 3.x ổn định mới nhất).
- **Security:** Spring Security 6, `jjwt` (hoặc Spring OAuth2 Resource Server JWT), BCrypt (`strength = 12`).
- **Persistence:** Spring Data JPA (Hibernate 6), MySQL Connector/J, **Flyway** (`db/migration/V{n}__{desc}.sql`).
- **Validation & Mapping:** Jakarta Bean Validation, MapStruct (hoặc DTO Mapper rõ ràng).
- **AI Integration:** Spring AI (Gemini/Google GenAI starter) sau lớp `AiGradingGateway`.
- **Storage SDK:** AWS SDK v2 S3 (`software.amazon.awssdk:s3`) tương thích MinIO / AWS S3 / Cloudflare R2.
- **API Docs & Observability:** `springdoc-openapi`, Spring Boot Actuator, Structured JSON Logging (Slf4j + Logback).

### 2.2. Cấu trúc Package (Modular Monolith)
```text
com.eduplatform.backend
├── common/
│   ├── config/          # CORS, Jackson, AsyncExecutor, S3, OpenAPI
│   ├── exception/       # GlobalExceptionHandler (RFC 7807 ProblemDetail) & ErrorCode
│   ├── security/        # JwtFilter, SecurityConfig, CurrentUser, OwnershipGuard
│   └── web/             # ApiResponse<T>, PageResponse<T>
├── auth/                # Đăng ký, đăng nhập, refresh token, duyệt GV, khóa tài khoản
├── curriculum/          # Khối (1-12), Môn học, Chương, Chuyên đề, ExamTemplate
├── classroom/           # Lớp học, join_code, thành viên, ClassroomAssignment
├── exam/                # Ngân hàng câu hỏi, Đề thi (PUBLIC_BANK / CLASS_BANK), ReviewLog
├── attempt/             # Phiên làm bài, autosave, timer, submit, ProctorEvent
├── grading/             # Rule-based Grader, Async AI Job Worker, AiGradingGateway, Quota, Override
├── analytics/           # Topic Mastery, gợi ý ôn tập, thống kê lớp & hệ thống
└── storage/             # Sinh Presigned Upload/Download URL, kiểm tra MIME & dung lượng
```

### 2.3. Bảo mật, RBAC & Kiểm tra quyền sở hữu (Ownership)
- Mọi endpoint (trừ `/api/v1/auth/login`, `/api/v1/auth/register`, `/api/v1/auth/refresh`, `/actuator/health`) yêu cầu JWT hợp lệ.
- **2 lớp kiểm tra quyền bắt buộc:**
  1. **Role-level (`@PreAuthorize`):** Kiểm tra `ROLE_ADMIN`, `ROLE_TEACHER`, `ROLE_STUDENT`.
  2. **Resource Ownership (`OwnershipGuard`):**
     - `ROLE_TEACHER` chỉ được thao tác `Classroom`, `CLASS_BANK` Exam, `ClassroomAssignment`, chấm bài và xem log giám sát của **lớp/đề do chính mình tạo**.
     - `ROLE_STUDENT` chỉ được tải đề `PUBLIC_BANK` có `status = 'PUBLISHED'` hoặc `ClassroomAssignment` thuộc **lớp mình là thành viên `ACTIVE`**, và chỉ xem được `ExamAttempt` của chính mình.
     - Trong suốt thời gian `ExamAttempt.status = 'IN_PROGRESS'`, API tải đề **tuyệt đối loại bỏ** `answer_key`, `reference_answer`, `grading_rubric` và `solution_explanation` khỏi payload trả về client.

### 2.4. Chuẩn Response & Xử lý lỗi
- Thành công trả về JSON thống nhất:
```json
{
  "success": true,
  "data": { ... },
  "timestamp": "2026-12-16T08:45:00Z"
}
```
- Lỗi sử dụng chuẩn cấu trúc nhất quán (`ErrorResponse` / RFC 7807 mở rộng):
```json
{
  "success": false,
  "errorCode": "EXAM_ATTEMPT_EXPIRED",
  "message": "Thời gian làm bài đã kết thúc, hệ thống đã tự động nộp bài.",
  "details": [],
  "timestamp": "2026-12-16T08:45:00Z"
}
```

---

## 3. Kiến trúc Frontend (Flutter 3.x — Web & Mobile)

### 3.1. Công nghệ & Thư viện chuẩn
- **Framework:** Flutter 3.x (Dart 3.x, Null-safety).
- **State Management:** `flutter_riverpod` (kết hợp `riverpod_annotation` nếu dùng code-gen).
- **Routing:** `go_router` với Route Guards theo trạng thái đăng nhập và `UserRole` (`ADMIN`, `TEACHER`, `STUDENT`).
- **Networking:** `dio` + Interceptor tự gắn `Authorization: Bearer <token>` và tự động gọi `/auth/refresh` khi gặp `401`.
- **Hiển thị Toán học:** `flutter_math_fork` (render công thức LaTeX inline & block mượt trên cả Web và Mobile).
- **Nhập liệu đa phương thức:**
  - Bộ gõ công thức toán tùy biến (**Custom Math Keyboard**) tự xây dựng trong Flutter.
  - Bảng vẽ tay (**Handwriting Canvas** dùng `CustomPainter` + `PictureRecorder` xuất `Uint8List` PNG).
  - Chọn/chụp ảnh (`image_picker` hỗ trợ Web file picker + Mobile Camera/Gallery).

### 3.2. Cấu trúc thư mục (Feature-first Clean Architecture)
```text
lib/
├── core/
│   ├── config/          # EnvConfig, API base URL
│   ├── network/         # DioClient, AuthInterceptor, ApiException
│   ├── proctor/         # ExamProctorService (abstract + conditional import Web/Mobile)
│   ├── storage/         # TokenStorage (secure storage / web local), DraftCache
│   ├── theme/           # Adaptive themes (Desktop Admin/GV, Kid-friendly Grade 1, Clean Grade 6+)
│   └── widgets/
│       └── math/        # MathTextRenderer, CustomMathKeyboard, HandwritingCanvasPad
├── features/
│   ├── auth/            # Login, Register, Profile
│   ├── admin/           # User approval, Curriculum CRUD, Public Bank review queue, AI Quota
│   ├── teacher/         # Classroom CRUD, Exam Builder, Assignment, Grading & Proctor View
│   └── student/         # Public Bank browser, Classroom feed, Exam Room, Result & Weakness Analytics
└── main.dart
```

### 3.3. Thiết kế Responsive & Tương thích Web/Mobile
- **Breakpoints:**
  - `Desktop (>= 1024px)`: Navigation Rail / Sidebar cố định; tối ưu cho **Admin duyệt đề, Giáo viên soạn đề 2 cột (soạn thảo + xem trước LaTeX), chấm bài chia đôi màn hình (ảnh bài làm bên trái, đáp án mẫu & điểm bên phải)**.
  - `Tablet (600px–1023px)` & `Mobile (< 600px)`: Bottom Navigation / Drawer; tối ưu cho **Học sinh làm bài, vẽ tay và chụp ảnh vở**.
- **Adaptive UX cho Học sinh:**
  - **Lớp 1:** Font chữ lớn (`>= 18–20sp`), nút đáp án to tối thiểu `56dp`, ưu tiên biểu tượng trực quan, ít chữ, thao tác nối cặp bằng chạm-chọn thay vì kéo thả phức tạp trên màn hình nhỏ.
  - **Lớp 6 trở lên:** Bảng điều hướng câu hỏi dạng lưới trạng thái (chưa làm / đã làm / gắn cờ), đồng hồ đếm ngược cố định trên AppBar, trình soạn công thức toán đầy đủ.
- **Quy tắc đa nền tảng Dart:** Không import `dart:io` trực tiếp vào code UI dùng chung; xử lý file/ảnh dùng `Uint8List` / `XFile` và dùng **conditional imports** (`if (dart.library.html)` / `package:web`) cho các module đặc thù như `ExamProctorService`.

### 3.4. Đặc tả `CustomMathKeyboard` (Hỗ trợ 12 lớp)
- Hoạt động như một bottom sheet / panel gắn liền ô nhập liệu của câu `FILL_IN_BLANK`, `SHORT_ANSWER`, `ESSAY` (và trình soạn đề của Giáo viên).
- Gồm 3 tab ký hiệu sinh chuỗi LaTeX chuẩn + hiển thị **xem trước công thức realtime** bằng `flutter_math_fork`:
  1. **Cơ bản (Lớp 1–6):** Số `0–9`, dấu `,` `.`, `+`, `-`, `\times`, `\div`, `=`, `<`, `>`, `\le`, `\ge`, `\ne`, `\frac{☐}{☐}`, `x^{☐}`, `\sqrt{☐}`, `%`, `^\circ`, ngoặc `()`, `[]`, `{}`.
  2. **Đại số & Giải tích (Lớp 6–12):** `\sqrt[n]{☐}`, `\log_{☐}{☐}`, `\ln`, `|☐|`, `\pm`, `\infty`, `\sum`, `\int`, `\lim`, `\sin`, `\cos`, `\tan`, `\pi`.
  3. **Hình học & Tập hợp:** `\in`, `\notin`, `\subset`, `\cup`, `\cap`, `\emptyset`, `\forall`, `\exists`, `\Rightarrow`, `\Leftrightarrow`, `\widehat{ABC}`, `\overline{AB}`, `\perp`, `\parallel`, `\triangle`.
- Hỗ trợ trộn văn bản tiếng Việt và công thức inline bằng dấu `$ ... $` (ví dụ: `Ta có $\frac{1}{2} + \frac{1}{3} = \frac{5}{6}$`).

### 3.5. Đặc tả `ExamProctorService` (Giám sát cơ bản Chế độ Đóng)
| Nền tảng | Cơ chế lắng nghe sự kiện | Loại `ProctorEvent` ghi nhận |
|---|---|---|
| **Flutter Web** | Đăng ký listener `document.visibilitychange` (`document.hidden == true`) và `window.blur` | `TAB_HIDDEN`, `WINDOW_BLUR` |
| **Flutter Mobile** | `WidgetsBindingObserver.didChangeAppLifecycleState` chuyển sang `AppLifecycleState.paused` hoặc `inactive` kéo dài (> 2 giây để tránh nhiễu thông báo hệ thống) | `APP_BACKGROUNDED` |
| **Chế độ Mở (`OPEN`)** | Service **không kích hoạt** listener và không gửi bất kỳ sự kiện giám sát nào | *(Không ghi)* |

---

## 4. Thiết kế Cơ sở dữ liệu (MySQL 8.0+)

### 4.1. Quy ước chung MySQL
- **Engine:** `InnoDB` cho toàn bộ bảng để hỗ trợ transaction ACID và Foreign Key.
- **Charset & Collation:** `utf8mb4` / `utf8mb4_unicode_ci` (lưu tiếng Việt có dấu và ký hiệu toán học an toàn).
- **Khóa chính:** Dùng `BIGINT UNSIGNED AUTO_INCREMENT` cho `id` nội bộ (tối ưu hiệu năng B-Tree clustered index của InnoDB) kết hợp các cột mã nghiệp vụ duy nhất (như `join_code`, `code`).
- **Thời gian:** Lưu `DATETIME(3)` theo chuẩn **UTC** trên toàn bộ hệ thống.

### 4.2. Sơ đồ ERD tổng thể

```mermaid
erDiagram
    USERS ||--o{ REFRESH_TOKENS : has
    USERS ||--o{ CLASSROOMS : teaches
    USERS ||--o{ CLASSROOM_MEMBERS : joins
    CLASSROOMS ||--o{ CLASSROOM_MEMBERS : contains

    GRADES ||--o{ SUBJECTS_GRADES : maps
    SUBJECTS ||--o{ SUBJECTS_GRADES : maps
    SUBJECTS_GRADES ||--o{ CHAPTERS : contains
    CHAPTERS ||--o{ TOPICS : contains
    SUBJECTS_GRADES ||--o{ EXAM_TEMPLATES : defines

    USERS ||--o{ EXAMS : authors
    SUBJECTS_GRADES ||--o{ EXAMS : categorizes
    CLASSROOMS ||--o{ EXAMS : owns_class_bank
    EXAMS ||--o{ EXAM_QUESTIONS : contains
    TOPICS ||--o{ EXAM_QUESTIONS : tags
    EXAMS ||--o{ EXAM_REVIEW_LOGS : audited_by

    CLASSROOMS ||--o{ CLASSROOM_ASSIGNMENTS : assigns
    EXAMS ||--o{ CLASSROOM_ASSIGNMENTS : assigned_in

    USERS ||--o{ EXAM_ATTEMPTS : takes
    EXAMS ||--o{ EXAM_ATTEMPTS : attempted_on
    CLASSROOM_ASSIGNMENTS ||--o{ EXAM_ATTEMPTS : under_assignment

    EXAM_ATTEMPTS ||--o{ ATTEMPT_ANSWERS : includes
    EXAM_QUESTIONS ||--o{ ATTEMPT_ANSWERS : answered_for
    EXAM_ATTEMPTS ||--o{ PROCTOR_EVENTS : logs
    ATTEMPT_ANSWERS ||--o{ AI_GRADING_JOBS : graded_by

    USERS ||--o{ STUDENT_TOPIC_MASTERY : tracks
    TOPICS ||--o{ STUDENT_TOPIC_MASTERY : measured_in
```

### 4.3. Chi tiết các bảng chính

#### Nhóm 1: Xác thực & Người dùng
1. **`users`**: `id`, `username` (UNIQUE), `email` (UNIQUE), `password_hash`, `full_name`, `avatar_url`, `role` (`ENUM('ADMIN','TEACHER','STUDENT')`), `status` (`ENUM('ACTIVE','PENDING_APPROVAL','LOCKED','REJECTED')`), `default_grade_id` (FK nullable -> `grades.id`), `created_at`, `updated_at`.
2. **`refresh_tokens`**: `id`, `user_id` (FK -> `users.id`), `token_hash` (UNIQUE), `expires_at`, `revoked_at`, `created_at`.

#### Nhóm 2: Khung chương trình 12 lớp & Ma trận đề
3. **`grades`**: `id`, `level_number` (`TINYINT`, 1..12, UNIQUE), `name` (vd: "Lớp 1", "Lớp 6"), `education_stage` (`ENUM('PRIMARY','SECONDARY','HIGH_SCHOOL')`), `is_active` (`BOOLEAN`, MVP bật Lớp 1 & 6).
4. **`subjects`**: `id`, `code` (UNIQUE, vd: `MATH`), `name` (vd: "Toán học"), `is_active`.
5. **`grade_subjects`**: `id`, `grade_id` (FK), `subject_id` (FK), `is_active` (UNIQUE `(grade_id, subject_id)` — MVP bật `1-MATH` và `6-MATH`).
6. **`chapters`**: `id`, `grade_subject_id` (FK), `semester` (`TINYINT`, 1 hoặc 2), `order_index`, `name`, `is_active`.
7. **`topics`**: `id`, `chapter_id` (FK), `order_index`, `name`, `description`, `is_active`.
8. **`exam_templates`**: `id`, `grade_subject_id` (FK), `semester`, `name`, `default_duration_minutes`, `matrix_config` (`JSON` — định nghĩa số câu, thang điểm theo mức độ nhận thức và loại câu hỏi).

#### Nhóm 3: Lớp học & Giao bài
9. **`classrooms`**: `id`, `teacher_id` (FK -> `users.id`), `grade_subject_id` (FK), `name`, `school_year`, `join_code` (`VARCHAR(10)`, UNIQUE), `status` (`ENUM('ACTIVE','ARCHIVED')`), `created_at`.
10. **`classroom_members`**: `id`, `classroom_id` (FK), `student_id` (FK -> `users.id`), `status` (`ENUM('ACTIVE','REMOVED')`), `joined_at` (UNIQUE `(classroom_id, student_id)`).
11. **`classroom_assignments`**: `id`, `classroom_id` (FK), `exam_id` (FK -> `exams.id`), `title`, `exam_mode` (`ENUM('OPEN','CLOSED')`), `duration_minutes` (`INT`, bắt buộc `NOT NULL` khi `CLOSED`), `open_at`, `due_at`, `max_attempts` (`TINYINT`, mặc định 1 hoặc 0 = không giới hạn), `solution_release_policy` (`ENUM('IMMEDIATE','AFTER_DUE_DATE')`), `created_at`.

#### Nhóm 4: Đề thi, Câu hỏi & Kiểm duyệt
12. **`exams`**:
    - `id`, `author_id` (FK -> `users.id`), `grade_subject_id` (FK), `chapter_id` (FK nullable, nếu là đề ôn theo chương), `template_id` (FK nullable).
    - `bank_type` (`ENUM('PUBLIC_BANK','CLASS_BANK')`).
    - `classroom_id` (FK nullable -> `classrooms.id`; `NOT NULL` nếu là `CLASS_BANK`).
    - `title`, `description`, `semester` (`TINYINT` nullable), `exam_type` (`ENUM('TOPIC_PRACTICE','MIDTERM','FINAL','MOCK_EXAM')`).
    - `default_duration_minutes`, `total_score` (`DECIMAL(5,2)`).
    - `status` (`ENUM('DRAFT','PENDING_REVIEW','PUBLISHED','REJECTED','ARCHIVED')`).
      - *Luật nghiệp vụ:* Đề `CLASS_BANK` chuyển thẳng `DRAFT` ↔ `PUBLISHED` do Giáo viên quyết định. Đề `PUBLIC_BANK` bắt buộc qua `PENDING_REVIEW` → Admin duyệt `PUBLISHED` / `REJECTED`.
    - `version_no` (`INT`, mặc định 1), `parent_exam_id` (FK nullable khi nhân bản từ Kho chung về Kho lớp), `published_at`, `created_at`, `updated_at`.
13. **`exam_questions`**:
    - `id`, `exam_id` (FK -> `exams.id`), `topic_id` (FK -> `topics.id`), `order_index` (`INT`).
    - `question_type` (`ENUM('SINGLE_CHOICE','TRUE_FALSE','MATCHING','FILL_IN_BLANK','SHORT_ANSWER','ESSAY')`).
    - `difficulty` (`ENUM('EASY','MEDIUM','HARD','ADVANCED')`), `max_score` (`DECIMAL(5,2)`).
    - `grading_mode` (`ENUM('AUTO_RULE','MANUAL','AI_ASSISTED')`).
    - `prompt_text` (`TEXT` — hỗ trợ văn bản + LaTeX `$ ... $`), `prompt_media_urls` (`JSON` — danh sách object key trên S3).
    - `question_payload` (`JSON` — danh sách lựa chọn A/B/C/D, cặp nối trái/phải, hoặc danh sách ý Đúng/Sai).
    - `answer_key` (`JSON` — đáp án chuẩn cho `AUTO_RULE`).
    - `reference_answer` (`TEXT` nullable — **bắt buộc NOT NULL ở tầng ứng dụng khi `grading_mode = 'AI_ASSISTED'`**), `reference_media_urls` (`JSON` nullable), `grading_rubric` (`JSON` nullable).
    - `solution_explanation` (`TEXT` — lời giải mẫu chi tiết).
14. **`exam_review_logs`**: `id`, `exam_id` (FK), `actor_id` (FK -> `users.id`), `from_status`, `to_status`, `comment` (`TEXT` — bắt buộc khi `REJECTED`), `created_at`.

#### Nhóm 5: Làm bài, Giám sát & Chấm điểm
15. **`exam_attempts`**:
    - `id`, `student_id` (FK -> `users.id`), `exam_id` (FK -> `exams.id`), `assignment_id` (FK nullable -> `classroom_assignments.id`).
    - `exam_version_snapshot` (`INT`), `exam_mode` (`ENUM('OPEN','CLOSED')`), `duration_minutes` (`INT` nullable).
    - `server_started_at` (`DATETIME(3)`), `server_deadline_at` (`DATETIME(3)` nullable), `submitted_at` (`DATETIME(3)` nullable).
    - `status` (`ENUM('IN_PROGRESS','SUBMITTED','AUTO_SUBMITTED','GRADING','GRADED')`).
    - `auto_score` (`DECIMAL(5,2)`), `manual_or_ai_score` (`DECIMAL(5,2)`), `total_score` (`DECIMAL(5,2)`), `violation_count` (`INT` DEFAULT 0).
    - *Index:* `INDEX idx_attempt_student_exam (student_id, exam_id)`, `INDEX idx_attempt_assignment (assignment_id)`.
16. **`attempt_answers`**:
    - `id`, `attempt_id` (FK -> `exam_attempts.id`), `question_id` (FK -> `exam_questions.id`).
    - `question_snapshot` (`JSON` — lưu bản sao nội dung câu hỏi, đáp án chuẩn, `max_score`, `grading_mode` tại thời điểm bắt đầu làm để đảm bảo lịch sử bất biến).
    - `student_answer_payload` (`JSON` — lựa chọn đã chọn, text/LaTeX câu trả lời, danh sách `media_keys` ảnh chụp/canvas PNG).
    - `grading_status` (`ENUM('PENDING','AUTO_GRADED','AI_QUEUED','AI_GRADED','PENDING_MANUAL_REVIEW','TEACHER_GRADED','TEACHER_OVERRIDDEN')`).
    - `awarded_score` (`DECIMAL(5,2)` nullable), `is_correct` (`BOOLEAN` nullable).
    - `ai_feedback` (`TEXT` nullable), `ai_confidence` (`DECIMAL(4,3)` nullable), `teacher_feedback` (`TEXT` nullable), `graded_by` (FK nullable -> `users.id`), `graded_at` (`DATETIME(3)` nullable).
    - *Constraint:* `UNIQUE (attempt_id, question_id)`.
17. **`proctor_events`**: `id`, `attempt_id` (FK), `event_type` (`ENUM('TAB_HIDDEN','WINDOW_BLUR','APP_BACKGROUNDED')`), `occurred_at` (`DATETIME(3)`), `duration_ms` (`INT` nullable), `client_platform` (`ENUM('WEB','ANDROID','IOS')`), `metadata` (`JSON` nullable).
18. **`ai_grading_jobs`**: `id`, `attempt_answer_id` (FK UNIQUE hoặc theo lần chạy), `status` (`ENUM('PENDING','PROCESSING','SUCCEEDED','FAILED','FALLBACK_MANUAL')`), `retry_count` (`TINYINT`), `next_retry_at` (`DATETIME(3)`), `provider_name`, `tokens_used` (`INT`), `error_message` (`TEXT`), `created_at`, `updated_at`.
19. **`ai_quota_configs`**: `id`, `scope_type` (`ENUM('SYSTEM','TEACHER')`), `scope_id` (`BIGINT` nullable), `daily_limit` (`INT`), `monthly_limit` (`INT`), `used_today` (`INT`), `used_month` (`INT`), `last_reset_date` (`DATE`).

#### Nhóm 6: Phân tích điểm yếu
20. **`student_topic_mastery`**: `id`, `student_id` (FK), `topic_id` (FK), `total_questions_answered` (`INT`), `correct_count` (`INT`), `earned_score_sum` (`DECIMAL(8,2)`), `max_score_sum` (`DECIMAL(8,2)`), `mastery_percent` (`DECIMAL(5,2)`), `is_weak` (`BOOLEAN` — `TRUE` nếu `mastery_percent < 60` và `total_questions_answered >= 3`), `last_practiced_at` (`DATETIME(3)`). `UNIQUE (student_id, topic_id)`.

### 4.4. Cấu trúc mẫu cột JSON quan trọng
- **`exam_questions.question_payload` & `answer_key`:**
```json
// Ví dụ TRUE_FALSE (chùm 4 ý chuẩn đề thi mới)
{
  "items": [
    {"key": "a", "text": "Số $2$ là số nguyên tố chẵn duy nhất."},
    {"key": "b", "text": "Mọi số nguyên tố đều là số lẻ."}
  ]
}
// answer_key: {"a": true, "b": false}

// Ví dụ MATCHING (Toán Lớp 1)
{
  "left": [{"id": "L1", "text": "3 + 4"}, {"id": "L2", "text": "9 - 2"}],
  "right": [{"id": "R1", "text": "7"}, {"id": "R2", "text": "8"}]
}
// answer_key: {"L1": "R1", "L2": "R1"}
```
- **`attempt_answers.student_answer_payload` (Tự luận đa phương thức):**
```json
{
  "textLatex": "Ta có $x^2 = 9 \\Rightarrow x = 3$ hoặc $x = -3$.",
  "canvasImageKey": "attempts/1042/q5_canvas.png",
  "uploadedImageKeys": ["attempts/1042/q5_photo1.jpg"]
}
```

---

## 5. Đặc tả RESTful API

Tiền tố chung: `/api/v1`

| Nhóm | Method & Endpoint | Role | Mô tả nghiệp vụ |
|---|---|---|---|
| **Auth** | `POST /auth/register` | Public | Đăng ký Học sinh (`ACTIVE`) hoặc Giáo viên (`PENDING_APPROVAL`) |
| | `POST /auth/login` | Public | Đăng nhập, trả Access Token + Refresh Token |
| | `POST /auth/refresh` | Public | Cấp lại Access Token |
| | `GET /me`, `PATCH /me` | All | Xem/cập nhật hồ sơ cá nhân & khối lớp mặc định |
| **Admin** | `GET /admin/users` | `ADMIN` | Lọc user theo role/status |
| | `PATCH /admin/users/{id}/status` | `ADMIN` | Duyệt Giáo viên (`ACTIVE`), từ chối (`REJECTED`), khóa/mở khóa |
| | `GET/POST/PATCH /admin/curriculum/...` | `ADMIN` | Quản lý Grades, Subjects, Chapters, Topics, ExamTemplates |
| | `GET /admin/exams/review-queue` | `ADMIN` | Danh sách đề Kho chung đang `PENDING_REVIEW` |
| | `POST /admin/exams/{id}/approve` | `ADMIN` | Duyệt đề lên Kho chung (`PUBLISHED`) |
| | `POST /admin/exams/{id}/reject` | `ADMIN` | Từ chối đề (`REJECTED`, bắt buộc `comment`) |
| | `GET/PUT /admin/ai-quota` | `ADMIN` | Xem tiêu thụ AI & cấu hình hạn mức ngày/tháng |
| **Curriculum** | `GET /curriculum/grades` | All | Danh sách khối lớp & môn đang kích hoạt (MVP: Lớp 1 & 6 Toán) |
| | `GET /curriculum/grade-subjects/{id}/tree` | All | Cây Chương → Chuyên đề của Khối/Môn |
| **Classroom** | `POST /classrooms`, `GET /classrooms/teaching` | `TEACHER` | Tạo & xem lớp giáo viên quản lý |
| | `POST /classrooms/{id}/rotate-code` | `TEACHER` | Đổi mã tham gia lớp |
| | `POST /classrooms/{id}/members` / `DELETE .../members/{studentId}` | `TEACHER` | Thêm/xóa học sinh trong lớp |
| | `POST /classrooms/join` | `STUDENT` | Học sinh nhập `joinCode` để vào lớp |
| | `GET /classrooms/enrolled` | `STUDENT` | Danh sách lớp học sinh đang tham gia |
| **Exam** | `POST /exams`, `PATCH /exams/{id}` | `TEACHER`, `ADMIN` | Tạo/sửa đề (`CLASS_BANK` hoặc nháp `PUBLIC_BANK`) |
| | `POST /exams/{id}/questions`, `PUT /exams/{id}/questions/{qId}` | `TEACHER`, `ADMIN` | Thêm/sửa câu hỏi (validate bắt buộc `referenceAnswer` nếu `AI_ASSISTED`) |
| | `POST /exams/{id}/publish-class` | `TEACHER` | Xuất bản ngay đề `CLASS_BANK` (không cần Admin duyệt) |
| | `POST /exams/{id}/submit-review` | `TEACHER` | Gửi đề lên Kho chung chờ Admin duyệt (`PENDING_REVIEW`) |
| | `POST /exams/{id}/clone-to-class` | `TEACHER` | Nhân bản đề từ Kho chung sang Kho lớp để tùy biến |
| | `GET /exams/public` | All | Duyệt Kho đề chung (`PUBLISHED`) lọc theo khối/chương/học kỳ |
| **Assignment** | `POST /classrooms/{id}/assignments` | `TEACHER` | Giao đề cho lớp (cấu hình `OPEN`/`CLOSED`, thời gian, hạn nộp) |
| | `GET /classrooms/{id}/assignments` | `TEACHER`, `STUDENT` | Xem danh sách bài giao trong lớp |
| **Attempt** | `POST /attempts/start` | `STUDENT` | Bắt đầu làm bài (tạo `server_deadline_at` nếu `CLOSED`, snapshot câu hỏi) |
| | `PUT /attempts/{id}/answers/{qId}` | `STUDENT` | Lưu nháp đáp án (autosave) khi còn hạn |
| | `POST /attempts/{id}/proctor-events` | `STUDENT` | Ghi log vi phạm chuyển tab/rời app (chỉ khi `CLOSED`) |
| | `POST /attempts/{id}/submit` | `STUDENT` | Nộp bài (kích hoạt chấm `AUTO_RULE` + đẩy job `AI_ASSISTED`) |
| | `GET /attempts/{id}/result` | `STUDENT`, `TEACHER` | Xem kết quả, đáp án mẫu, lời giải, nhận xét AI/GV |
| **Grading** | `GET /assignments/{id}/submissions` | `TEACHER` | Danh sách bài nộp của lớp kèm số vi phạm & trạng thái chấm |
| | `PUT /attempt-answers/{id}/grade` | `TEACHER` | GV chấm tay hoặc ghi đè điểm AI (`TEACHER_OVERRIDDEN`) |
| **Storage** | `POST /storage/presigned-upload` | All | Cấp Presigned PUT URL sau khi kiểm tra MIME (`image/jpeg,png,webp`) & size (`<=5MB`) |
| **Analytics** | `GET /students/me/weaknesses` | `STUDENT` | Thống kê điểm yếu theo Chuyên đề + danh sách đề Kho chung gợi ý |
| | `GET /classrooms/{id}/analytics` | `TEACHER` | Phổ điểm lớp, câu sai nhiều, chuyên đề yếu của lớp |

---

## 6. Luồng kỹ thuật then chốt

### 6.1. Luồng làm bài Chế độ Đóng (Server Timer + Giám sát + Tự nộp)
```mermaid
sequenceDiagram
    actor HS as Học sinh (Flutter)
    participant API as Backend API
    participant DB as MySQL
    participant Job as Scheduler/Worker

    HS->>API: POST /attempts/start (mode=CLOSED)
    API->>DB: Tạo ExamAttempt + snapshot AttemptAnswers + server_deadline_at
    API-->>HS: Trả đề thi không có đáp án + server_deadline_at

    loop Trong khi làm bài
        HS->>API: PUT /attempts/{id}/answers/{qId} (Autosave)
        API->>DB: Kiểm tra now <= server_deadline_at + 15s, lưu JSON đáp án
        opt Khi HS chuyển tab hoặc rời app
            HS->>API: POST /attempts/{id}/proctor-events
            API->>DB: Lưu ProctorEvent + tăng violation_count
        end
    end

    alt HS bấm Nộp bài đúng hạn
        HS->>API: POST /attempts/{id}/submit
        API->>DB: Chuyển SUBMITTED, chạy AUTO_RULE, tạo AI jobs nếu có
    else Hết giờ nhưng HS chưa nộp
        Job->>DB: Quét ExamAttempt quá hạn server_deadline_at + 15s
        Job->>DB: Chuyển AUTO_SUBMITTED, chạy AUTO_RULE, tạo AI jobs
    end
```

### 6.2. Luồng Chấm điểm AI bất đồng bộ (`AI_ASSISTED`) & Ghi đè
1. **Điều kiện tiên quyết:** Câu hỏi có `grading_mode = 'AI_ASSISTED'` và `reference_answer` không rỗng.
2. **Enqueuing:** Khi nộp bài, backend tạo bản ghi trong `ai_grading_jobs` (`status = 'PENDING'`).
3. **Worker xử lý:** Scheduler/Worker định kỳ (hoặc event listener `@Async`) lấy các job `PENDING` / đến hạn `next_retry_at`:
   - Kiểm tra `ai_quota_configs`. Nếu hết quota → chuyển `status = 'FALLBACK_MANUAL'` và `attempt_answers.grading_status = 'PENDING_MANUAL_REVIEW'`.
   - Tải ảnh bài làm (nếu có `canvasImageKey` / `uploadedImageKeys`) từ S3/MinIO sang byte buffer.
   - Gọi `AiGradingGateway.grade(promptInput)` (Spring AI → Gemini Multimodal) với System Prompt nghiêm ngặt:
     > *"Bạn là trợ lý chấm bài Toán. Nhiệm vụ DUY NHẤT của bạn là đối chiếu câu trả lời của học sinh (văn bản LaTeX và/hoặc ảnh viết tay) với Đáp án mẫu và Thang điểm cho trước. Không tự bịa đáp án mới. Nếu ảnh mờ không đọc được, trả confidence < 0.4. Chỉ trả về JSON đúng schema."*
   - **JSON Output Schema bắt buộc từ AI:**
     ```json
     {
       "awardedScore": 1.5,
       "confidence": 0.92,
       "matchedPoints": ["Đúng bước đặt ẩn", "Tính đúng nghiệm dương"],
       "missingOrWrongPoints": ["Thiếu điều kiện xác định"],
       "feedback": "Đúng phần biến đổi chính (1.5/2.0đ), thiếu bước kiểm tra điều kiện."
     }
     ```
   - Backend clamp `awardedScore` vào `[0, max_score]`. Nếu `confidence < 0.50`, chuyển `PENDING_MANUAL_REVIEW` để Giáo viên xem lại; ngược lại cập nhật `AI_GRADED` và tính lại `ExamAttempt.total_score`.
4. **Teacher Override:** Giáo viên luôn có thể gọi `PUT /attempt-answers/{id}/grade` để sửa điểm và nhận xét; hệ thống cập nhật `grading_status = 'TEACHER_OVERRIDDEN'` và tính lại tổng điểm.

### 6.3. Cập nhật Điểm yếu theo Chuyên đề (`Topic Mastery`)
Mỗi khi một câu hỏi đạt trạng thái chấm hoàn tất (`AUTO_GRADED`, `AI_GRADED`, `TEACHER_GRADED`, `TEACHER_OVERRIDDEN`), backend cập nhật bảng `student_topic_mastery` cho `(student_id, topic_id)`:
- Tính `mastery_percent = (earned_score_sum / max_score_sum) * 100`.
- Đánh dấu `is_weak = true` nếu `mastery_percent < 60.0` (và học sinh đã trả lời tối thiểu 3 câu thuộc chuyên đề đó).
- API `GET /students/me/weaknesses` trả về các chuyên đề `is_weak = true` kèm tối đa 3 đề `PUBLIC_BANK` trạng thái `PUBLISHED` chứa nhiều câu hỏi thuộc chuyên đề đó để học sinh ôn tập lại.

---

## 7. Bảo mật Upload, Môi trường & Chiến lược Kiểm thử

### 7.1. Upload ảnh an toàn qua Presigned URL
- Client không gửi file nhị phân nặng qua Spring Boot server mà xin `Presigned PUT URL` từ `/storage/presigned-upload`.
- Backend kiểm tra `contentType` chỉ cho phép `image/jpeg`, `image/png`, `image/webp`; kích thước tối đa `5 MB/file`; mỗi câu tự luận tối đa `4` ảnh chụp + `1` ảnh canvas.
- Object key sinh theo UUID ngẫu nhiên (không dùng tên file gốc của người dùng để tránh Path Traversal).

### 7.2. Cấu hình môi trường & Profiles
- `application-dev.yml`: Kết nối MySQL 8 local/Docker, MinIO local, bật Swagger UI, cấu hình `CORS_ALLOWED_ORIGINS` cho phép Flutter Web/LAN dev.
- `application-prod.yml`: Đọc toàn bộ secret (`DB_PASSWORD`, `JWT_SECRET`, `S3_ACCESS_KEY`, `S3_SECRET_KEY`, `GEMINI_API_KEY`) từ biến môi trường, tắt Swagger UI công khai, bật HTTPS/TLS và giới hạn `CORS_ALLOWED_ORIGINS` theo domain chính thức.
- **Tách biến Endpoint Object Storage (Bắt buộc):**
  - `MINIO_INTERNAL_ENDPOINT` (hoặc `S3_INTERNAL_ENDPOINT`): URL nội bộ Backend dùng để thao tác với MinIO/S3 (ví dụ: `http://minio:9000` trong Docker hoặc `http://localhost:9000` khi chạy local).
  - `MINIO_PUBLIC_ENDPOINT` (hoặc `S3_PUBLIC_ENDPOINT`): URL công khai dùng để **ký Presigned URL** trả về cho Web/Mobile (ví dụ: `https://edu.example.com/storage` trên VPS, `http://192.168.1.x:9000` khi test LAN, hoặc URL HTTPS Tunnel khi test từ iPhone). Nếu không tách 2 biến này, điện thoại thật sẽ nhận Presigned URL trỏ vào `localhost` và upload thất bại.

### 7.3. Chiến lược Kiểm thử (Testing Strategy)
- **Backend:**
  - *Unit Tests (JUnit 5 + Mockito):* Kiểm tra logic chấm `AUTO_RULE`, tính giờ `server_deadline_at`, tính `student_topic_mastery`, mock `AiGradingGateway` test các case JSON hợp lệ / ảnh mờ / lỗi timeout / hết quota.
  - *Integration Tests (Testcontainers MySQL 8):* Kiểm tra Flyway migration, phân quyền RBAC 3 role, luồng duyệt đề Kho chung vs Kho lớp, snapshot câu hỏi khi sửa đề.
- **Frontend (Flutter):**
  - *Unit/Widget Tests:* Kiểm tra `CustomMathKeyboard` sinh đúng chuỗi LaTeX, hiển thị đồng hồ đếm ngược, giao diện Lớp 1 vs Lớp 6, mock `ExamProctorService` khi chuyển trạng thái Web/Mobile.
  - *Integration Test:* Chạy end-to-end các luồng chính (Đăng nhập → Vào lớp → Làm bài Đóng → Chụp/vẽ tự luận → Nộp bài → Giáo viên ghi đè điểm AI).

### 7.4. Kết nối & Kiểm thử trên Thiết bị thật (iOS / Android ↔ Local Backend)
Khi chạy Backend trên máy tính cá nhân và test trực tiếp trên điện thoại thật (đặc biệt là **iPhone/iOS**), **không dùng** `localhost` trong Flutter client; áp dụng một trong 2 phương án sau:

1. **Phương án LAN (Cùng mạng Wi‑Fi / Hotspot):**
   - Truyền địa chỉ IPv4 LAN của máy tính vào Flutter khi build/chạy: `--dart-define=API_BASE_URL=http://<LAN_IP>:8080/api/v1`.
   - Cấu hình `MINIO_PUBLIC_ENDPOINT=http://<LAN_IP>:9000` để iPhone upload trực tiếp ảnh lên MinIO.
   - Mở Windows Defender Firewall cho Inbound TCP cổng `8080` (Spring Boot) và `9000` (MinIO).
   - **Lưu ý riêng cho iOS Native (ATS):** Trong cấu hình dev của `ios/Runner/Info.plist`, bật `NSAllowsLocalNetworking = true` (chỉ áp dụng cho môi trường phát triển, không mở `NSAllowsArbitraryLoads` trên bản phát hành).
2. **Phương án HTTPS Tunnel (`cloudflared` hoặc `ngrok`) + Nginx Local Proxy *(Khuyên dùng cho iOS & Safari)*:**
   - Trong `docker-compose.yml` (dev), đặt 1 container `nginx` nhẹ đứng trước điều hướng `/api/*` → Spring Boot `:8080` và `/storage/*` → MinIO `:9000` trên cùng 1 cổng local.
   - Mở 1 tunnel HTTPS duy nhất trỏ vào Nginx (ví dụ `cloudflared tunnel --url http://localhost:8088`), đặt `API_BASE_URL=https://<tunnel-domain>/api/v1` và `MINIO_PUBLIC_ENDPOINT=https://<tunnel-domain>/storage`.
   - Ưu điểm: Đạt chuẩn HTTPS nên không bị iOS ATS chặn, dùng được Camera/Upload trên Safari iPhone, không cần mở firewall Windows và test được qua 4G/5G từ xa.

---

## 8. Kiến trúc CI/CD & Triển khai trên VPS

Hệ thống sử dụng **GitHub + GitHub Actions + GitHub Container Registry (`GHCR`)** và triển khai lên **VPS Linux (Ubuntu 22.04/24.04 LTS)** theo mô hình **Docker Compose + Nginx + Certbot (Let's Encrypt HTTPS)**.

### 8.1. Sơ đồ Topology triển khai trên VPS

```mermaid
flowchart TB
    Users["Người dùng Web & Mobile App"] -->|"HTTPS 443 / HTTP 80"| Nginx["Nginx Reverse Proxy\n+ Certbot SSL Auto-Renew"]

    subgraph VPS["VPS Ubuntu - Docker Compose Production"]
        Nginx -->|"Route /"| WebContainer["Flutter Web Container\nStatic Bundle"]
        Nginx -->|"Route /api/*"| BackendContainer["Spring Boot Container\nJava 21 :8080"]
        Nginx -->|"Route /storage/*"| MinioContainer["MinIO Container\nS3 API :9000"]

        subgraph InternalNet["Docker Internal Network - app-net"]
            BackendContainer -->|"JDBC internal"| MySQLContainer["MySQL 8.0+ Container\nPort 3306 không public"]
            BackendContainer -->|"S3 internal"| MinioContainer
        end
    end

    BackendContainer -->|"HTTPS"| GeminiAPI["Gemini Multimodal API"]
```

- **Định tuyến Nginx (Production):**
  - `https://<domain>/` → phục vụ bundle tĩnh Flutter Web (`web` container).
  - `https://<domain>/api/*` → proxy tới `backend:8080` (thiết lập `client_max_body_size` hợp lý, giữ header `X-Real-IP`, `X-Forwarded-Proto`).
  - `https://<domain>/storage/*` (hoặc subdomain `storage.<domain>`) → proxy tới `minio:9000` (khớp với `MINIO_PUBLIC_ENDPOINT` để Presigned URL có HTTPS hợp lệ; lưu ý giữ nguyên chữ ký Host/URI theo cấu hình MinIO).
- **Cấu hình VPS tối thiểu khuyến nghị cho MVP:**
  - **2 vCPU / 4 GB RAM / 40 GB SSD**, Ubuntu 22.04/24.04 LTS + Swap 2 GB dự phòng.
  - Giới hạn bộ nhớ container để tránh OOM: Spring Boot `-Xms512m -Xmx1280m`; MySQL `innodb_buffer_pool_size=1G`; giới hạn Docker logging (`json-file`, `max-size: 10m`, `max-file: 3`).

### 8.2. Thiết kế CI Workflows (GitHub Actions)

| Workflow | Trigger | Công việc thực hiện | Đầu ra / Artifact |
|---|---|---|---|
| **`ci-backend.yml`** | Pull Request & Push vào `backend/**`, `infra/**` | Setup JDK 21 + cache Maven; chạy `mvn verify` (Unit Tests + Integration Tests với Testcontainers MySQL 8); build thử Dockerfile Spring Boot (không push ở PR). | Báo cáo test JUnit; đảm bảo 100% pass trước khi merge. |
| **`ci-frontend.yml`** | Pull Request & Push vào `frontend/**` | Setup Flutter 3.x + cache pub; chạy `flutter analyze` & `flutter test`; chạy `flutter build web --release` và `flutter build apk --release` (hoặc `appbundle` khi release). | Upload **Android APK/AAB** làm workflow artifact để cài thử trên thiết bị Android. |
| **`release-ios.yml`** | Thủ công (`workflow_dispatch`) hoặc tag `v*.*.*` | Chạy trên runner `macos-latest` (hoặc dịch vụ build chuyên dụng như Codemagic) để `flutter build ipa --release` kèm Apple signing certificate/provisioning profile và đẩy lên TestFlight. | File `.ipa` / bản TestFlight (tách riêng để không tốn quota runner macOS ở mỗi PR). |

### 8.3. Thiết kế CD lên VPS (`cd-vps.yml`) & Cơ chế Auto-Rollback

- **Trigger:** Push vào nhánh `main` sau khi CI pass (khuyến khích bật **GitHub Environment `production` approval** khi lên chính thức; có thể dùng nhánh `develop` cho môi trường Staging tương tự).
- **Quy trình 5 bước tự động:**
  1. **Build & Push Images:** Đăng nhập `ghcr.io`, build multi-stage Docker images cho `backend` và `frontend-web`, gắn tag `ghcr.io/<owner>/<repo>-backend:<git-sha>` (và `:latest`) rồi push lên GHCR.
  2. **Kết nối SSH an toàn:** Action kết nối vào VPS bằng user `deploy` (không dùng `root`) qua SSH private key lưu trong GitHub Secrets.
  3. **Backup an toàn trước nâng cấp:** Chạy dump nhanh MySQL (`pre_deploy_<sha>.sql.gz`) lưu vào thư mục `/opt/edu-app/backups/`.
  4. **Cập nhật & Migration có lưu vết phiên bản cũ:** Đọc `CURRENT_TAG` đang chạy lưu vào biến `PREVIOUS_TAG`, cập nhật `IMAGE_TAG=<git-sha>` trong file `.env.deploy`, chạy `docker compose -f docker-compose.prod.yml pull backend web` và `docker compose -f docker-compose.prod.yml up -d --no-deps backend web` (Spring Boot tự động chạy Flyway migration mới khi khởi động).
  5. **Healthcheck & Auto-Rollback:** Polling endpoint nội bộ `http://127.0.0.1:8080/actuator/health` tối đa 90 giây (mỗi 5 giây):
     - Nếu trả HTTP `200` (`"status":"UP"`): hoàn tất deploy, dọn image cũ dư thừa (`docker image prune -f`).
     - Nếu quá thời gian hoặc fail: **tự động rollback** `IMAGE_TAG=$PREVIOUS_TAG`, chạy lại `docker compose -f docker-compose.prod.yml up -d --no-deps backend web`, xác nhận lại healthcheck và đánh dấu job CD thất bại kèm log container để kiểm tra.
- **Quy tắc bắt buộc cho Flyway để Rollback an toàn (Expand & Contract):** Mọi thay đổi schema CSDL ở production phải tương thích ngược với phiên bản backend liền trước (thêm cột nullable/bảng mới trước, không xóa/đổi tên cột đang dùng ngay trong cùng 1 đợt release) để khi auto-rollback container cũ vẫn chạy ổn định trên DB đã migrate.

### 8.4. SSL (Nginx + Certbot), Sao lưu & Bảo mật VPS

1. **SSL tự động với Certbot:**
   - Giai đoạn khởi tạo dùng webroot challenge (`/.well-known/acme-challenge/`) qua container `certbot` để cấp chứng chỉ Let's Encrypt cho domain chính (và domain storage nếu tách).
   - Thiết lập cron hoặc service `certbot` chạy `certbot renew --webroot` mỗi 12 giờ và reload Nginx (`docker compose exec -T nginx nginx -s reload`) không gián đoạn kết nối.
2. **Sao lưu MySQL định kỳ:**
   - Cron job trên VPS chạy hàng ngày lúc 02:00 sáng (UTC+7): `mysqldump --single-transaction --routines --triggers | gzip` → `/opt/edu-app/backups/`, tự động xóa bản local cũ hơn **14 ngày** và khuyến nghị đồng bộ thêm lên bucket off-site (Cloudflare R2 / AWS S3).
   - Định kỳ hàng tháng diễn tập khôi phục (`restore`) trên môi trường test để xác nhận file backup sử dụng được.
3. **Hardening & Quản lý Secrets trên VPS:**
   - Tường lửa **UFW** trên VPS chỉ mở cổng `22` (SSH key-only, tắt đăng nhập password và tắt root SSH), `80` (redirect sang HTTPS/Certbot challenge), và `443` (HTTPS). Cài đặt `fail2ban` chống brute-force SSH.
   - **Tuyệt đối không** publish port `3306` (MySQL) và `9001` (MinIO Console) ra public IP trong `docker-compose.prod.yml` (nếu cần quản trị thì dùng SSH tunnel tạm thời).
   - File `.env.prod` nằm trực tiếp trên VPS với quyền `chmod 600` (không commit lên Git).
   - **Danh sách GitHub Secrets bắt buộc cho CI/CD:** `VPS_HOST`, `VPS_PORT`, `VPS_USER`, `VPS_SSH_KEY`, `GHCR_READ_TOKEN` (hoặc dùng `GITHUB_TOKEN` + PAT `read:packages` cho VPS pull image), và tùy chọn secrets build Mobile (`ANDROID_KEYSTORE_BASE64`, `ANDROID_KEYSTORE_PASSWORD`, `IOS_CERTIFICATES...`).
