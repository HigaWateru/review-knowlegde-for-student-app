# Sơ đồ Kiến trúc & Đồ thị Dự án Trực quan (PROJECT_GRAPH.md)

Tài liệu này tổng hợp **đồ thị kiến trúc & phụ thuộc thực tế** của toàn bộ dự án trên nhánh **`feat/ai-driven-mvp`**, kết hợp kết quả từ **Graphify MCP** trên `HigaWateru/review-knowlegde-for-student-app`.

> **Bản đồ tương tác offline:** Mở trực tiếp file [project-graph.html](./project-graph.html) bằng trình duyệt bất kỳ để **zoom/pan, lọc theo tầng kiến trúc, tìm kiếm và bấm vào từng node** xem chi tiết danh sách file, API và mã `FR-*`.

---

## 1. Trạng thái Graphify MCP (`HigaWateru/review-knowlegde-for-student-app`)

- **Kết quả gọi `graph_stats` (snapshot `main`, commit `bfe52ff`):**
  - `n_nodes`: **38**, `n_edges`: **43**, `n_communities`: **4**, `model`: `minishlab/potion-multilingual-128M` (được index từ bộ tài liệu nền tảng ban đầu trên nhánh `main`).
- **Kết quả gọi `index_repository(branch="feat/ai-driven-mvp")`:**
  - Gói hiện tại của Graphify Cloud chỉ hỗ trợ index **default branch (`main`)** (`outcome: plan_upgrade_required` khi chỉ định nhánh phụ).
  - **Bước tiếp theo để Graphify index toàn bộ code mới:** Sau khi review & merge PR từ `feat/ai-driven-mvp` vào `main`, chạy lại `index_repository` (không truyền `branch`) — toàn bộ 83 file Java, 34 file Dart, 4 Flyway SQL và 4 workflow CI/CD sẽ tự động vào đồ thị Graphify Cloud.

---

## 2. Thống kê Mã nguồn Thực tế trên nhánh `feat/ai-driven-mvp`

| Thành phần | Số lượng | Chi tiết chính |
|---|---|---|
| **Backend Java (Main)** | **83** file `.java` | Spring Boot `3.4.3`, Java `21 LTS`, 9 modules |
| **Backend Tests** | **6** test class (**13/13 PASS**) | `RuleBasedGraderTest` (4), `AiGradingWorkerTest` (4), `TopicMasteryServiceTest` (2), `EduReviewIntegrationTest` (1), `SecurityAndEdgeCasesIntegrationTest` (1), `ExamMatrixAndExportIntegrationTest` (1) trên MySQL `8.0.46` |
| **Database Flyway SQL** | **5** migrations (**20** bảng + V5 indexes) | `V1`..`V5` (`InnoDB`, `utf8mb4_unicode_ci`, `DATETIME(3)` UTC, seed 12 lớp & Toán 1, 6, index tối ưu) |
| **Frontend Dart (Lib)** | **35** file `.dart` | Flutter `3.50.2`, Web Responsive + Android + iOS, **0** `dart:io` leaks |
| **Frontend Tests** | **4** test file (**8/8 PASS**) | `custom_math_keyboard_test`, `exam_proctor_service_test`, `essay_and_draft_cache_test`, `widget_test` |
| **CI/CD Workflows** | **4** file `.yml` | `ci-backend`, `ci-frontend`, `cd-vps`, `release-ios` |
| **Infra & VPS Scripts** | **6** file | `docker-compose.yml`, `docker-compose.prod.yml`, Nginx dev/prod, `deploy-vps.sh`, `backup-mysql.sh` |
| **Tài liệu Markdown** | **9** file `.md` (gốc + `docs/`) | `README.md`, `AGENTS.md`, `CHANGELOG.md`, `SRS.md`, `SPEC.md`, `PLAN.md`, `AI_DRIVEN_WORKFLOW.md`, `DEV_LOG.md`, `PROJECT_GRAPH.md` |

---

## 3. Đồ thị 1 — Kiến trúc Tổng thể & Triển khai VPS

```mermaid
flowchart TB
    subgraph Clients["Frontend - Flutter 3.50.2"]
        Web["Flutter Web SPA\n(build/web - Wasm ready)"]
        Mobile["Flutter Mobile\n(Android APK & iOS)"]
    end

    subgraph Edge["VPS Ubuntu - Nginx + Certbot"]
        Nginx["Nginx Reverse Proxy\nHTTPS 443 + Auto-SSL"]
    end

    subgraph Backend["Backend - Spring Boot 3.4.3 (Java 21)"]
        API["REST API + JWT + RBAC\nOwnershipGuard"]
        Worker["AiGradingWorker\n& AutoSubmitScheduler"]
        Port["AiGradingGateway"]
    end

    subgraph Storage["Data & AI Services"]
        MySQL["MySQL 8.0+ InnoDB\n20 tables (utf8mb4_unicode_ci)"]
        MinIO["Object Storage S3/MinIO\n(Split Internal / Public URL)"]
        Gemini["Gemini Multimodal API\n(hoặc local fallback dev)"]
    end

    Web -->|"HTTPS REST"| Nginx
    Mobile -->|"HTTPS REST"| Nginx
    Nginx -->|"/"| Web
    Nginx -->|"/api/*"| API
    Nginx -->|"/storage/*"| MinIO
    API --> MySQL
    API --> Worker
    Worker --> MySQL
    Worker --> Port
    Worker --> MinIO
    Port --> Gemini
```

---

## 4. Đồ thị 2 — Phụ thuộc các Module Backend (Modular Monolith)

```mermaid
flowchart LR
    common["common\nSecurity, JWT, OwnershipGuard,\nGlobalExceptionHandler, DemoSeed"]
    auth["auth\nUser, RefreshToken,\nAdmin Approval"]
    curriculum["curriculum\n12 Grades, Chapters,\nTopics, ExamTemplates"]
    classroom["classroom\nClassroom, Members,\nAssignments (OPEN/CLOSED)"]
    exam["exam\nExams, Questions (6 types),\nReviewLog (PUBLIC/CLASS)"]
    attempt["attempt\nExamAttempt, Snapshot,\nProctorEvent, AutoSubmit"]
    grading["grading\nRuleBasedGrader, AiGradingWorker,\nAiGradingGateway, AiQuota"]
    analytics["analytics\nTopicMasteryService,\nWeakness & Class Stats"]
    storage["storage\nObjectStorageService\n(S3 Presign / Local Dev)"]

    auth --> common
    curriculum --> common
    classroom --> common
    classroom --> auth
    classroom --> exam
    exam --> common
    exam --> auth
    attempt --> common
    attempt --> classroom
    attempt --> exam
    attempt --> grading
    grading --> common
    grading --> attempt
    grading --> storage
    grading --> analytics
    analytics --> attempt
    analytics --> curriculum
    analytics --> exam
    analytics --> grading
    storage --> common
```

---

## 5. Đồ thị 3 — Cây Kiến trúc Frontend Flutter (Web + Mobile)

```mermaid
flowchart TB
    Main["lib/main.dart\nProviderScope + GoRouter\n(Grade 1 vs Standard Theme)"]

    subgraph Core["lib/core/"]
        Net["network/dio_client.dart\nJWT Refresh + Presigned Upload"]
        Store["storage/\ntoken_storage + draft_cache"]
        Proctor["proctor/exam_proctor_service.dart\nConditional Import: Web / Mobile"]
        Math["widgets/math/\nMathTextRenderer + CustomMathKeyboard\n+ HandwritingCanvasPad + EssayAnswerInput"]
        Shell["widgets/responsive_shell.dart\nNavigationRail / BottomBar"]
    end

    subgraph Features["lib/features/"]
        AuthF["auth/\nLogin, Register, Profile"]
        StuF["student/\nPublicBank, Classrooms,\nExamRoom, Result, Weaknesses"]
        TchF["teacher/\nClassrooms, ExamBuilder (2-col),\nGradingReview, Analytics"]
        AdmF["admin/\nDashboard, Users, Curriculum,\nReviewQueue, AiQuota"]
    end

    Main --> Shell
    Main --> AuthF
    Main --> StuF
    Main --> TchF
    Main --> AdmF
    StuF --> Math
    StuF --> Proctor
    TchF --> Math
    AuthF --> Net
    StuF --> Net
    TchF --> Net
    AdmF --> Net
    Net --> Store
```

---

## 6. Đồ thị 4 — Luồng Nghiệp vụ Lõi (Chế độ Đóng + AI Chấm + Ghi đè GV)

```mermaid
flowchart LR
    Start["POST /attempts/start\n(CLOSED + Snapshot + Không lộ đáp án)"]
    Proctor["ExamProctorService\n(Web/Mobile -> proctor_events)"]
    Save["PUT /answers/{qId}\n(Autosave + DraftCache)"]
    Submit["POST /attempts/{id}/submit\n(hoặc AutoSubmitScheduler)"]
    Rule["RuleBasedGrader\n(Trắc nghiệm / Đúng-Sai / Nối / Điền số)"]
    Queue["ai_grading_jobs\n(Kiểm tra ai_quota_configs)"]
    AI["GeminiAiGradingGateway\n(Chỉ đối chiếu reference_answer)"]
    Fallback["PENDING_MANUAL_REVIEW\n(nếu lỗi / hết quota / conf < 0.50)"]
    Override["Giáo viên chấm / Ghi đè\n(TEACHER_OVERRIDDEN)"]
    Mastery["student_topic_mastery\n(Gợi ý đề ôn tập < 60%)"]

    Start --> Save
    Start --> Proctor
    Save --> Submit
    Submit --> Rule
    Submit --> Queue
    Queue --> AI
    AI -->|"conf < 0.50 / lỗi"| Fallback
    AI -->|"conf >= 0.50"| Mastery
    Rule --> Mastery
    Fallback --> Override
    AI -.->|"GV xem lại"| Override
    Override --> Mastery
```
