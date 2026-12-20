# Đặc tả Yêu cầu Phần mềm (SRS) — Hệ thống Ôn tập Kiến thức & Luyện thi Học kỳ

- **Phiên bản tài liệu:** 1.0.0
- **Ngày cập nhật:** 2026-12-16
- **Trạng thái:** Đã chốt phạm vi MVP (chưa triển khai mã nguồn)
- **Tài liệu liên quan:** [SPEC.md](./SPEC.md) | [PLAN.md](./PLAN.md) | [AGENTS.md](../AGENTS.md) | [CHANGELOG.md](../CHANGELOG.md)

---

## 1. Giới thiệu

### 1.1. Mục đích
Tài liệu này mô tả đầy đủ các yêu cầu chức năng và phi chức năng cho ứng dụng **Hỗ trợ Ôn tập Kiến thức, Làm bài tập và Luyện thi Học kỳ** (sau đây gọi là **Hệ thống**) phục vụ 3 nhóm người dùng: **Admin**, **Giáo viên** và **Học sinh**. Đây là nguồn chuẩn duy nhất (Single Source of Truth) về nghiệp vụ để thiết kế kỹ thuật ([SPEC.md](./SPEC.md)), lập kế hoạch phát triển ([PLAN.md](./PLAN.md)) và kiểm thử nghiệm thu.

### 1.2. Phạm vi sản phẩm: Tầm nhìn 12 lớp vs Giai đoạn 1 (MVP)
| Khía cạnh | Tầm nhìn dài hạn (12 lớp) | Giai đoạn 1 — MVP |
|---|---|---|
| **Khối lớp** | Khối 1 đến Khối 12 (Tiểu học, THCS, THPT) | **Lớp 1** và **Lớp 6** |
| **Môn học** | Đa môn (Toán, Ngữ văn, Tiếng Anh, KHTN, Lý, Hóa, Sinh...) | **Môn Toán** (bám sát Chương trình GDPT 2018) |
| **Nền tảng** | Flutter đa nền tảng (Web, Android, iOS) | **Flutter Web Responsive + Mobile** (ưu tiên Web cho Admin/GV soạn đề, Mobile/Web cho HS làm bài) |
| **Ngôn ngữ** | Tiếng Việt | Tiếng Việt |
| **Cấu trúc đề thi** | Ma trận đề linh hoạt theo từng môn & cấp học | Bám sát cấu trúc đề thi học kỳ Toán hiện hành (Trắc nghiệm nhiều lựa chọn, Đúng/Sai, Nối đáp án, Điền đáp án ngắn, Tự luận) |

> **Nguyên tắc thiết kế từ ngày đầu:** Kiến trúc dữ liệu, khung chương trình và bộ nhập công thức toán học phải hỗ trợ sẵn mô hình **12 lớp, nhiều môn**, kể cả ký hiệu toán bậc cao (phân số, số mũ, căn thức, logarit...) dù MVP mới mở nội dung cho Toán Lớp 1 và Lớp 6.

### 1.3. Bảng thuật ngữ & Khái niệm
| Thuật ngữ | Định nghĩa trong hệ thống |
|---|---|
| **Kho đề chung (`PUBLIC_BANK`)** | Thư viện đề ôn tập và đề thi mẫu công khai theo Khối/Môn/Chương/Học kỳ. Mọi đề đưa lên đây **bắt buộc phải qua Admin duyệt**. |
| **Kho đề lớp học (`CLASS_BANK`)** | Đề ôn tập hoặc bài kiểm tra do Giáo viên tạo và giao riêng cho Lớp học của mình. **Giáo viên toàn quyền** tạo, sửa, phát hành mà **không cần Admin duyệt**. |
| **Chế độ Mở (`OPEN`)** | Chế độ luyện tập cho phép học sinh chuyển tab, tra cứu tài liệu bên ngoài tự do; không ghi nhận vi phạm chuyển tab. |
| **Chế độ Đóng (`CLOSED`)** | Chế độ mô phỏng kiểm tra thật: bắt buộc có đồng hồ đếm ngược (đồng bộ theo giờ server), hết giờ tự động nộp bài và bật **giám sát cơ bản** (cảnh báo + ghi log chuyển tab / rời app). |
| **Tự chấm (`AUTO_RULE`)** | Hệ thống tự động chấm 100% theo quy tắc chính xác cho các câu hỏi chuẩn hóa. |
| **GV tự chấm (`MANUAL`)** | Giáo viên trực tiếp đọc bài làm (text/LaTeX/hình vẽ/ảnh chụp) của học sinh để chấm điểm và ghi nhận xét. |
| **AI chấm (`AI_ASSISTED`)** | Chỉ áp dụng khi câu trả lời ngắn/tự luận có **đáp án mẫu cho trước**. AI đóng vai trò **đối chiếu** bài làm của học sinh với đáp án mẫu theo mức độ tương thích, không tự giải đề tự do. Giáo viên luôn có quyền xem lại và ghi đè điểm. |
| **Chuyên đề (`Topic`)** | Đơn vị kiến thức nhỏ nằm trong Chương (`Chapter`), dùng để gắn thẻ câu hỏi và thống kê điểm yếu của học sinh. |

---

## 2. Mô tả tổng quan & Phân quyền

### 2.1. Chân dung 3 vai trò người dùng
Hệ thống chỉ có **đúng 3 vai trò** (không có role Phụ huynh riêng; với học sinh Lớp 1, phụ huynh hỗ trợ trực tiếp trên tài khoản Học sinh):

1. **Admin (`ROLE_ADMIN`):** Quản trị viên vận hành hệ thống. Chịu trách nhiệm quản lý tài khoản & duyệt quyền Giáo viên, cấu hình khung chương trình 12 lớp và ma trận cấu trúc đề chuẩn, kiểm duyệt chất lượng đề trước khi xuất bản lên Kho đề chung, và kiểm soát hạn mức/chi phí AI chấm bài.
2. **Giáo viên (`ROLE_TEACHER`):** Người biên soạn nội dung và giảng dạy. Quản lý lớp học riêng, tự tạo ngân hàng câu hỏi/đề thi cho lớp mình với toàn quyền quyết định, đề xuất đề hay lên Kho đề chung, cấu hình chế độ thi/chấm bài, chấm bài tự luận hoặc rà soát điểm AI chấm, theo dõi log giám sát và tiến độ học sinh.
3. **Học sinh (`ROLE_STUDENT`):** Người học. Tham gia lớp học bằng mã lớp (hoặc được giáo viên thêm vào), tự luyện từ Kho đề chung hoặc làm bài giao từ Lớp học theo chế độ Mở/Đóng, nộp bài tự luận qua bộ gõ công thức/bảng vẽ/ảnh chụp vở, xem điểm, lời giải mẫu và theo dõi điểm yếu theo chuyên đề.

### 2.2. Ma trận phân quyền (RBAC Matrix)
Ký hiệu: `✓` (Được phép), `✓*` (Chỉ trên tài nguyên mình sở hữu / lớp mình tham gia), `✗` (Không được phép).

| Nhóm chức năng | Hành động cụ thể | Admin | Giáo viên | Học sinh |
|---|---|:---:|:---:|:---:|
| **Tài khoản** | Đăng ký tài khoản Học sinh / Đăng nhập / Đổi mật khẩu | ✓ | ✓ | ✓ |
| | Đăng ký làm Giáo viên (chờ duyệt) hoặc được Admin cấp quyền | ✗ | ✓ | ✗ |
| | Duyệt tài khoản Giáo viên, khóa/mở tài khoản bất kỳ | ✓ | ✗ | ✗ |
| **Khung chương trình** | Quản lý Khối (1–12), Môn học, Chương, Chuyên đề, Ma trận đề chuẩn | ✓ | ✗ | ✗ |
| | Xem danh mục Khối/Môn/Chương/Chuyên đề đang kích hoạt | ✓ | ✓ | ✓ |
| **Lớp học** | Tạo, sửa, đóng lớp học; tạo/đặt lại mã tham gia lớp | ✗ | ✓* | ✗ |
| | Thêm/xóa học sinh trong lớp mình | ✗ | ✓* | ✗ |
| | Tham gia lớp bằng mã lớp; xem danh sách bài được giao | ✗ | ✗ | ✓* |
| **Đề thi — Kho chung** | Tạo đề nháp và gửi yêu cầu xuất bản lên Kho đề chung | ✓ | ✓ | ✗ |
| | Duyệt (`PUBLISHED`) hoặc từ chối (`REJECTED` + lý do) đề Kho chung | ✓ | ✗ | ✗ |
| | Gỡ/lưu trữ đề đã xuất bản trên Kho đề chung | ✓ | ✗ | ✗ |
| | Làm bài từ các đề Kho chung trạng thái `PUBLISHED` | ✗ | ✗ | ✓ |
| **Đề thi — Kho lớp** | Tạo, sửa, nhân bản, lưu trữ đề trong lớp của mình (không cần duyệt) | ✗ | ✓* | ✗ |
| | Giao đề cho lớp, cài đặt Mở/Đóng, thời gian, hạn nộp, số lượt làm | ✗ | ✓* | ✗ |
| **Chấm & Giám sát** | Chọn chế độ chấm (`MANUAL` / `AI_ASSISTED`) khi tạo câu tự luận/ngắn | ✓ | ✓* | ✗ |
| | Chấm tay bài tự luận, xem lại & ghi đè điểm AI chấm | ✗ | ✓* | ✗ |
| | Xem log giám sát chuyển tab/rời app của bài nộp trong lớp mình | ✗ | ✓* | ✗ |
| **Thống kê & AI Quota** | Cấu hình hạn mức AI (ngày/tháng/giáo viên) và xem log tiêu thụ AI | ✓ | ✗ | ✗ |
| | Xem thống kê kết quả & điểm yếu theo lớp mình quản lý | ✗ | ✓* | ✗ |
| | Xem lịch sử bài làm, lời giải mẫu và điểm yếu cá nhân theo chuyên đề | ✗ | ✗ | ✓* |

### 2.3. Giả định & Ràng buộc
- Học sinh cần kết nối Internet khi tải đề, đồng bộ thời gian chế độ Đóng, lưu nháp tự động và nộp bài (có cơ chế lưu đệm cục bộ tạm thời khi mất mạng ngắn hạn — xem Mục 5).
- Quy trình kiểm duyệt Kho đề chung áp dụng cho cả đề do Giáo viên đóng góp (Admin phải duyệt); đề do chính Admin tạo cho Kho chung có thể chuyển thẳng `PUBLISHED` hoặc qua bước xác nhận nội bộ của Admin.
- AI chấm bài **chỉ hoạt động khi có `reference_answer` (đáp án mẫu)** do người ra đề cung cấp; nếu không có đáp án mẫu, hệ thống không cho phép bật chế độ `AI_ASSISTED`.

---

## 3. Yêu cầu chức năng chi tiết

### 3.1. Xác thực & Quản lý tài khoản (`FR-AUTH`)
- **`FR-AUTH-01` Đăng ký & Đăng nhập:** Hệ thống hỗ trợ đăng ký tài khoản bằng email hoặc tên đăng nhập + mật khẩu, chọn vai trò đăng ký là `STUDENT` (kích hoạt ngay) hoặc `TEACHER` (trạng thái `PENDING_APPROVAL` cho đến khi Admin duyệt). Đăng nhập trả về cặp Access Token và Refresh Token (JWT).
- **`FR-AUTH-02` Quản lý hồ sơ cá nhân:** Người dùng xem/cập nhật họ tên, ảnh đại diện, khối lớp mặc định (với Học sinh: mặc định chọn Lớp 1 hoặc Lớp 6 trong MVP), đổi mật khẩu.
- **`FR-AUTH-03` Quản trị tài khoản (Admin):** Admin xem danh sách người dùng theo vai trò/trạng thái, duyệt hoặc từ chối hồ sơ đăng ký Giáo viên, tạo tài khoản Giáo viên/Admin mới, khóa (`LOCKED`) hoặc mở khóa (`ACTIVE`) tài khoản. Tài khoản bị khóa bị thu hồi phiên đăng nhập hiện tại ngay lập tức.

### 3.2. Khung chương trình 12 lớp & Ma trận cấu trúc đề (`FR-CUR`)
- **`FR-CUR-01` Cây chương trình đa cấp:** Hệ thống quản lý cấu trúc phân cấp: `Khối lớp (Grade 1..12)` → `Môn học (Subject)` → `Học kỳ / Chương (Chapter)` → `Chuyên đề (Topic)`. Mỗi cấp có trạng thái `ACTIVE` / `INACTIVE` (MVP bật sẵn `Khối 1 - Toán` và `Khối 6 - Toán`; các khối/môn khác tồn tại ở dạng sẵn sàng mở rộng).
- **`FR-CUR-02` Ma trận cấu trúc đề chuẩn (`ExamTemplate`):** Admin có thể định nghĩa các mẫu cấu trúc đề thi học kỳ chuẩn theo Khối + Môn + Học kỳ (ví dụ: tỷ lệ điểm Trắc nghiệm / Đúng-Sai / Tự luận, số lượng câu theo mức độ Nhận biết / Thông hiểu / Vận dụng / Vận dụng cao, thời lượng chuẩn) để Giáo viên tham chiếu hoặc tạo đề theo khung chuẩn.

### 3.3. Quản lý Lớp học & Giao bài (`FR-CLS`)
- **`FR-CLS-01` Tạo & quản lý lớp học:** Giáo viên tạo lớp gắn với Khối lớp & Môn học (ví dụ: "Toán 6A1 - HK1"), hệ thống sinh mã lớp duy nhất (`join_code`, 6–8 ký tự chữ hoa và số, có thể làm mới mã). Giáo viên có thể thêm học sinh theo username/email hoặc cho học sinh tự nhập mã lớp để tham gia, và có quyền xóa học sinh khỏi lớp hoặc lưu trữ lớp.
- **`FR-CLS-02` Giao đề cho lớp (`ClassroomAssignment`):** Giáo viên chọn đề từ kho lớp mình (hoặc nhân bản từ Kho đề chung để tùy biến cho lớp) và giao cho lớp với cấu hình:
  - Tên đợt kiểm tra/ôn tập.
  - Chế độ làm bài: `OPEN` (Mở) hoặc `CLOSED` (Đóng).
  - Thời gian làm bài (`duration_minutes` — **bắt buộc** nếu chọn `CLOSED`, tùy chọn nếu chọn `OPEN`).
  - Thời gian mở đề (`open_at`) và hạn nộp (`due_at`), số lượt làm tối đa (`max_attempts`).
  - Thời điểm công bố đáp án/lời giải mẫu (ngay sau khi nộp hoặc sau khi hết hạn nộp toàn lớp).

### 3.4. Ngân hàng câu hỏi & Soạn đề thi (`FR-EXM`)
- **`FR-EXM-01` Hỗ trợ đa dạng loại câu hỏi bám sát đề thi hiện hành:**
  1. `SINGLE_CHOICE`: Trắc nghiệm 1 đáp án đúng (hỗ trợ 2–4 lựa chọn, phù hợp cả Lớp 1 và Lớp 6).
  2. `TRUE_FALSE`: Câu Đúng/Sai đơn hoặc chùm nhiều ý Đúng/Sai trong 1 câu (bám sát cấu trúc đề thi mới).
  3. `MATCHING`: Nối cột A với cột B (đặc biệt hữu ích cho Toán Lớp 1: nối phép tính với kết quả, nối hình với tên gọi).
  4. `FILL_IN_BLANK`: Điền số / biểu thức ngắn vào chỗ trống (so khớp chính xác hoặc chuẩn hóa khoảng trắng/dấu phẩy thập phân).
  5. `SHORT_ANSWER`: Trả lời ngắn (kết quả hoặc lời giải 1–2 dòng).
  6. `ESSAY`: Tự luận trình bày lời giải chi tiết.
- **`FR-EXM-02` Nội dung câu hỏi giàu định dạng:** Mỗi câu hỏi hỗ trợ văn bản tiếng Việt, công thức toán học chuẩn **LaTeX** (phân số, số mũ, căn bậc hai/n, logarit, tập hợp, hệ phương trình...), **ảnh minh họa đính kèm** (hình học, tranh đếm số cho Lớp 1), mức độ nhận thức (`EASY/MEDIUM/HARD/ADVANCED` tương ứng Nhận biết → Vận dụng cao), gắn thẻ **Chuyên đề (`topic_id`)**, điểm tối đa (`max_score`), và **Lời giải mẫu (`solution_explanation`)**.
- **`FR-EXM-03` Cấu hình chế độ chấm theo từng câu:**
  - Các câu `SINGLE_CHOICE`, `TRUE_FALSE`, `MATCHING`, `FILL_IN_BLANK` mặc định chấm bằng **`AUTO_RULE`** (tự chấm 100%).
  - Các câu `SHORT_ANSWER`, `ESSAY` cho phép Giáo viên chọn **`MANUAL`** (GV tự chấm) hoặc **`AI_ASSISTED`** (AI chấm).
  - **Ràng buộc bắt buộc:** Khi chọn `AI_ASSISTED`, người tạo đề **bắt buộc phải nhập Đáp án mẫu (`reference_answer`)** (có thể kèm văn bản/LaTeX và/hoặc ảnh đáp án chuẩn + thang điểm chi tiết `grading_rubric`). Nếu thiếu đáp án mẫu, hệ thống không cho lưu cấu hình `AI_ASSISTED`.
- **`FR-EXM-04` Quản lý đề thi theo 2 kho tách biệt:**
  - Đề thuộc `CLASS_BANK` thuộc toàn quyền Giáo viên tạo ra: Giáo viên có thể tạo, sửa, xuất bản ngay cho lớp mình mà không qua bước duyệt của Admin.
  - Đề đã có học sinh làm bài không được sửa trực tiếp làm sai lệch kết quả cũ; hệ thống lưu snapshot đề tại thời điểm học sinh bắt đầu làm bài (hoặc tạo phiên bản mới khi chỉnh sửa).
  - Giáo viên có thể nhân bản đề từ Kho chung sang Kho lớp để chỉnh sửa cho phù hợp trình độ lớp mình.

### 3.5. Quy trình Duyệt Kho đề chung (`FR-REV`)
- **`FR-REV-01` Gửi duyệt đề lên Kho chung:** Giáo viên đánh dấu một đề hoàn thiện để đóng góp lên Kho đề chung (`DRAFT` → `PENDING_REVIEW`). Khi ở trạng thái `PENDING_REVIEW`, giáo viên không được tự ý sửa nội dung trừ khi rút yêu cầu về `DRAFT`.
- **`FR-REV-02` Hàng đợi & Thao tác duyệt (Admin):** Admin xem danh sách đề chờ duyệt (lọc theo Khối, Môn, người gửi), kiểm tra nội dung từng câu, đáp án mẫu, gắn thẻ chuyên đề, cấu trúc ma trận và quyết định:
  - **Phê duyệt (`PUBLISHED`):** Đề xuất hiện ngay trong Kho đề chung cho tất cả Học sinh thuộc khối/môn đó luyện tập.
  - **Từ chối (`REJECTED`):** Bắt buộc nhập lý do từ chối cụ thể để Giáo viên chỉnh sửa và gửi lại.
- **`FR-REV-03` Nhật ký kiểm duyệt:** Mọi thao tác gửi duyệt, phê duyệt, từ chối, gỡ xuất bản đều được lưu vết (`exam_review_logs`) kèm thời gian và người thực hiện.

### 3.6. Trải nghiệm làm bài Học sinh — Mở/Đóng, Công thức Toán & Giám sát (`FR-ATT`)
- **`FR-ATT-01` Chọn đề & Bắt đầu làm bài:**
  - Từ Kho đề chung: Học sinh chọn Khối/Môn → Chương/Học kỳ → Đề thi → Tự chọn chế độ **Mở (`OPEN`)** hoặc **Đóng (`CLOSED`)** (nếu đề hỗ trợ cả hai).
  - Từ Lớp học: Chế độ Mở/Đóng và thời gian tuân theo thiết lập bắt buộc của Giáo viên trong `ClassroomAssignment`.
  - Trước khi vào chế độ Đóng, hệ thống hiển thị màn hình xác nhận rõ ràng: thời lượng làm bài, quy tắc không rời màn hình/tab và cơ chế tự nộp khi hết giờ.
- **`FR-ATT-02` Giao diện làm bài thích ứng lứa tuổi (MVP Lớp 1 vs Lớp 6):**
  - Với **Lớp 1**: Nút bấm lớn, chữ to rõ ràng, hỗ trợ hình ảnh trực quan, thao tác chạm chọn / nối cặp đơn giản, hạn chế chữ rườm rà.
  - Với **Lớp 6 (và bậc cao hơn)**: Thanh điều hướng danh sách câu hỏi nhanh (đã làm / chưa làm / đánh dấu xem lại), hiển thị công thức toán sắc nét, trình nhập bài tự luận đầy đủ.
- **`FR-ATT-03` Nhập câu trả lời Tự luận / Trả lời ngắn đa phương thức:** Học sinh có thể kết hợp hoặc chọn 1 trong 3 cách cho mỗi câu `SHORT_ANSWER` / `ESSAY`:
  1. **Gõ trực tiếp kèm Bàn phím công thức Toán (Custom Math Keyboard):** Nhập văn bản và chèn nhanh các mẫu công thức sinh chuẩn **LaTeX** (phân số $\frac{a}{b}$, số mũ $a^n$, căn thức $\sqrt{x}$, logarit $\log_a b$, chỉ số dưới, ký hiệu $\le, \ge, \ne, \in, \subset$...) kèm khung xem trước công thức trực tiếp.
  2. **Bảng vẽ tay (Handwriting Canvas):** Viết/vẽ trực tiếp bằng chuột, ngón tay hoặc bút cảm ứng lên khung vẽ; xuất thành ảnh PNG đính kèm câu trả lời.
  3. **Chụp ảnh / Tải ảnh từ thiết bị:** Chụp trực tiếp bằng camera điện thoại hoặc chọn ảnh bài làm viết trên giấy (hỗ trợ tối đa nhiều ảnh trên 1 câu theo giới hạn hệ thống, xem trước và xoay/xóa ảnh trước khi nộp).
- **`FR-ATT-04` Lưu nháp tự động (Autosave):** Trong lúc làm bài, đáp án của học sinh được tự động lưu định kỳ về server (và đệm cục bộ) để tránh mất bài khi tải lại trang hoặc rớt mạng tạm thời.
- **`FR-ATT-05` Bộ đếm thời gian & Tự động nộp bài (Chế độ Đóng):**
  - Đồng hồ đếm ngược tính dựa trên mốc `server_deadline_at` do backend cấp khi bắt đầu làm bài (không tin tưởng đồng hồ máy client).
  - Khi hết thời gian (có khoảng ân hạn kỹ thuật ngắn cho trễ mạng), hệ thống tự động chốt và nộp bài (`AUTO_SUBMITTED`) với toàn bộ câu trả lời đã lưu.
- **`FR-ATT-06` Giám sát cơ bản (Chế độ Đóng vs Chế độ Mở):**
  - **Chế độ Mở (`OPEN`):** Không kích hoạt giám sát chuyển tab; học sinh tự do chuyển tab trình duyệt hoặc mở ứng dụng khác để tra cứu tài liệu.
  - **Chế độ Đóng (`CLOSED`):** Kích hoạt `ExamProctorService` theo dõi sự kiện rời tab / mất tiêu điểm trình duyệt (Web) hoặc đưa app xuống nền / chuyển app (Mobile). Mỗi lần xảy ra:
    1. Hiển thị cảnh báo trực quan cho học sinh khi quay lại bài thi.
    2. Ghi log sự kiện (`proctor_events`: loại sự kiện, thời điểm, thời lượng rời màn hình nếu đo được).
    3. Tổng hợp số lần vi phạm và nhật ký chi tiết hiển thị cho Giáo viên ở màn hình chấm/xem bài nộp của lớp (hệ thống **không tự đánh trượt**, quyền quyết định xử lý thuộc về Giáo viên).

### 3.7. Hệ thống Chấm điểm kết hợp (`FR-GRD`)
- **`FR-GRD-01` Chấm tự động theo quy tắc (`AUTO_RULE`):** Ngay khi bài thi chuyển sang trạng thái nộp (`SUBMITTED` / `AUTO_SUBMITTED`), backend chấm tức thì toàn bộ các câu `SINGLE_CHOICE`, `TRUE_FALSE`, `MATCHING`, `FILL_IN_BLANK` theo đáp án chuẩn.
- **`FR-GRD-02` Chấm bằng AI đối chiếu đáp án mẫu (`AI_ASSISTED`):**
  - Với các câu chọn `AI_ASSISTED`, hệ thống đẩy vào hàng đợi xử lý bất đồng bộ sau khi nộp bài (học sinh nhận phản hồi ngay rằng phần trắc nghiệm đã có điểm, phần tự luận đang được AI chấm).
  - AI nhận vào: đề bài, **đáp án mẫu cho trước (`reference_answer` + `grading_rubric`)**, điểm tối đa của câu, và bài làm của học sinh (text/LaTeX và/hoặc ảnh vẽ tay/ảnh chụp).
  - **Nguyên tắc cứng:** AI chỉ **so sánh mức độ tương thích/chính xác của bài làm so với đáp án mẫu** (kể cả nhận diện chữ viết tay và biểu thức toán học từ ảnh), trả về: điểm đề xuất (`0..max_score`), nhận xét ngắn giải thích vì sao đạt/trừ điểm (`ai_feedback`), và mức độ tự tin (`ai_confidence`).
  - **Cơ chế an toàn & Fallback:** Nếu vượt hạn mức AI do Admin cấu hình, hoặc API AI lỗi/timeout quá số lần thử lại, hoặc ảnh quá mờ (`ai_confidence` dưới ngưỡng), hệ thống chuyển trạng thái câu hỏi sang `PENDING_MANUAL_REVIEW` để Giáo viên chấm thủ công, không tự ý cho điểm 0 oan.
- **`FR-GRD-03` Giáo viên chấm tay & Ghi đè điểm AI (`MANUAL` / `TEACHER_OVERRIDDEN`):**
  - Giáo viên xem danh sách bài nộp của lớp (lọc được các bài đang chờ chấm tay hoặc có độ tin cậy AI thấp).
  - Với từng câu, giáo viên xem bài làm của học sinh (kể cả ảnh phóng to/xoay), đáp án mẫu, điểm + nhận xét của AI (nếu có), nhập điểm mới và nhận xét của giáo viên.
  - Khi giáo viên sửa điểm câu đã có AI chấm, hệ thống ghi nhận trạng thái `TEACHER_OVERRIDDEN` và tự động tính lại tổng điểm bài thi.
- **`FR-GRD-04` Quản lý hạn mức AI (Admin):** Admin cấu hình giới hạn số lượt gọi AI chấm bài (theo ngày/tháng toàn hệ thống và mặc định theo giáo viên/lớp), xem biểu đồ mức tiêu thụ và tỷ lệ lỗi/ghi đè.

### 3.8. Kết quả, Lời giải mẫu & Thống kê điểm yếu (`FR-ANA`)
- **`FR-ANA-01` Xem kết quả chi tiết & Lời giải mẫu:** Sau khi nộp bài (hoặc sau thời điểm giáo viên cho phép công bố), học sinh xem được tổng điểm, điểm từng phần, trạng thái đúng/sai từng câu, đáp án đúng, lời giải mẫu chi tiết (`solution_explanation`), nhận xét từ AI hoặc Giáo viên.
- **`FR-ANA-02` Thống kê điểm yếu theo Chuyên đề (`Topic Mastery`):** Hệ thống tổng hợp lịch sử làm bài của học sinh theo từng `Topic` (số câu đã làm, tỷ lệ đúng, điểm trung bình có trọng số theo thời gian gần nhất) để đánh dấu các chuyên đề còn yếu (ví dụ: tỷ lệ đúng < 60%) và **gợi ý các đề/bài ôn tập phù hợp** trong Kho đề chung cho chuyên đề đó.
- **`FR-ANA-03` Thống kê dành cho Giáo viên & Admin:**
  - Giáo viên xem phổ điểm lớp, tỷ lệ hoàn thành bài giao, danh sách câu hỏi học sinh sai nhiều nhất, chuyên đề yếu chung của cả lớp, và số lần cảnh báo giám sát Chế độ Đóng.
  - Admin xem tổng quan số lượng người dùng hoạt động, số lượng đề theo khối/môn, trạng thái hàng đợi duyệt đề và tình trạng tiêu thụ AI quota.

---

## 4. Yêu cầu phi chức năng (NFR)

| Mã | Nhóm | Yêu cầu cụ thể |
|---|---|---|
| **`NFR-01`** | **Hiệu năng** | API đọc/lưu đáp án autosave phản hồi trung bình < 300ms ở điều kiện mạng chuẩn; tải một đề 40 câu kèm ảnh dưới 2 giây. Chấm tự động trắc nghiệm hoàn tất trong < 1 giây khi nộp bài; AI grading chạy bất đồng bộ để không chặn luồng nộp bài. |
| **`NFR-02`** | **Bảo mật & Toàn vẹn** | Mật khẩu băm bằng BCrypt; giao tiếp qua HTTPS; JWT Access Token ngắn hạn + Refresh Token có cơ chế thu hồi; kiểm tra RBAC và quyền sở hữu tài nguyên (IDOR protection) ở tầng Backend cho mọi endpoint; không trả đáp án đúng hoặc lời giải mẫu về client khi học sinh đang làm bài. |
| **`NFR-03`** | **Toàn vẹn thi Chế độ Đóng** | Thời gian làm bài tính 100% theo đồng hồ máy chủ; client chỉ hiển thị đếm ngược từ `server_deadline_at`. Mọi hành vi gửi đáp án sau thời gian hết hạn + ân hạn kỹ thuật (ví dụ 15 giây) bị từ chối hoặc khóa theo trạng thái `AUTO_SUBMITTED`. |
| **`NFR-04`** | **Khả năng mở rộng** | CSDL MySQL thiết kế chuẩn hóa cho 12 khối lớp và đa môn học; cấu trúc câu hỏi mở rộng qua JSON schema có kiểm soát phiên bản; cổng `AiGradingGateway` tách biệt để dễ đổi nhà cung cấp AI hoặc tách thành service Python riêng về sau mà không sửa nghiệp vụ lõi. |
| **`NFR-05`** | **Tính khả dụng & UX** | Giao diện Flutter responsive hoạt động mượt trên trình duyệt desktop (Chrome/Edge/Safari) cho Admin/GV và màn hình cảm ứng (Android/iOS/Mobile Web) cho Học sinh. Hỗ trợ font chữ thân thiện, hiển thị công thức toán LaTeX rõ nét không bị cắt xén. |
| **`NFR-06`** | **Lưu trữ & An toàn dữ liệu** | MySQL 8.0+ sử dụng bộ mã `utf8mb4_unicode_ci` hỗ trợ đầy đủ tiếng Việt và ký hiệu toán học Unicode. Ảnh tải lên kiểm tra định dạng (JPEG/PNG/WEBP), giới hạn dung lượng (tối đa 5MB/ảnh), upload trực tiếp lên Object Storage qua Presigned URL. Hỗ trợ sao lưu định kỳ MySQL. |
| **`NFR-07`** | **Khả năng quan sát & Chi phí AI** | Ghi log có cấu trúc cho các sự kiện duyệt đề, chấm AI, ghi đè điểm và vi phạm giám sát. Mỗi job AI lưu số token/lượt sử dụng để Admin kiểm soát chi phí. |

---

## 5. Trường hợp biên & Luật xử lý lỗi

| Tình huống biên | Hành vi hệ thống bắt buộc |
|---|---|
| **Học sinh mất mạng giữa chừng ở Chế độ Đóng** | Client lưu tạm các đáp án chưa đồng bộ vào bộ nhớ cục bộ (`local storage`) và hiển thị trạng thái "Mất kết nối — đang lưu tạm". Thời gian server vẫn chạy. Nếu có mạng lại trước khi hết hạn, client tự đồng bộ lại; nếu hết giờ khi đang mất mạng, backend tự chốt bài theo đáp án đã đồng bộ gần nhất khi quá hạn. |
| **Nộp bài đúng khoảnh khắc hết giờ** | Backend áp dụng cửa sổ ân hạn ngắn (ví dụ 15 giây so với `server_deadline_at`) để nhận request nộp bài cuối cùng đang trên đường truyền; quá cửa sổ này hệ thống chốt bài tự động theo dữ liệu đã lưu trên server. |
| **Giáo viên sửa hoặc xóa đề đã có học sinh làm** | Không cho phép xóa cứng hoặc sửa đè trực tiếp làm thay đổi đề của các lượt làm bài cũ. Mọi lượt làm bài gắn với snapshot câu hỏi/đáp án tại thời điểm bắt đầu làm. |
| **Ảnh viết tay quá mờ, cắt xén hoặc AI không chắc chắn** | AI trả về `ai_confidence` thấp kèm thông báo không đủ dữ liệu đọc ảnh; hệ thống giữ trạng thái `PENDING_MANUAL_REVIEW` và gắn cờ nổi bật để Giáo viên chấm tay thay vì cho điểm sai. |
| **AI API quá tải, lỗi mạng hoặc hết Quota** | Job chấm AI tự động retry theo cơ chế exponential backoff (tối đa 3 lần). Nếu vẫn lỗi hoặc đã hết quota hệ thống, chuyển trạng thái câu sang `PENDING_MANUAL_REVIEW` và thông báo rõ cho Giáo viên & Học sinh. |
| **Giáo viên tạo câu `AI_ASSISTED` nhưng xóa mất đáp án mẫu** | Validation ở cả Frontend và Backend chặn lưu đề / chuyển trạng thái giao bài nếu câu `AI_ASSISTED` có `reference_answer` rỗng. |
| **Admin thu hồi quyền hoặc khóa Giáo viên** | Các đề đã duyệt trên Kho chung vẫn giữ nguyên (thuộc sở hữu hệ thống/lưu trữ an toàn); giáo viên bị khóa mất quyền đăng nhập, thao tác lớp học và các yêu cầu duyệt đang chờ có thể bị tạm dừng. |
