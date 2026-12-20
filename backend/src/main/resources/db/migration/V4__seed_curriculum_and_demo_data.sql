-- V4: Seed 12-Grade skeleton, activate Grade 1 & Grade 6 Math (CT GDPT 2018), Exam Templates & System AI Quota

INSERT INTO grades (level_number, name, education_stage, is_active) VALUES
    (1,  'Lớp 1',  'PRIMARY',     TRUE),
    (2,  'Lớp 2',  'PRIMARY',     FALSE),
    (3,  'Lớp 3',  'PRIMARY',     FALSE),
    (4,  'Lớp 4',  'PRIMARY',     FALSE),
    (5,  'Lớp 5',  'PRIMARY',     FALSE),
    (6,  'Lớp 6',  'SECONDARY',   TRUE),
    (7,  'Lớp 7',  'SECONDARY',   FALSE),
    (8,  'Lớp 8',  'SECONDARY',   FALSE),
    (9,  'Lớp 9',  'SECONDARY',   FALSE),
    (10, 'Lớp 10', 'HIGH_SCHOOL', FALSE),
    (11, 'Lớp 11', 'HIGH_SCHOOL', FALSE),
    (12, 'Lớp 12', 'HIGH_SCHOOL', FALSE);

INSERT INTO subjects (code, name, is_active) VALUES
    ('MATH', 'Toán học', TRUE),
    ('VIET', 'Tiếng Việt / Ngữ văn', FALSE),
    ('ENG',  'Tiếng Anh', FALSE),
    ('NAT',  'Khoa học tự nhiên', FALSE),
    ('PHY',  'Vật lý', FALSE),
    ('CHEM', 'Hóa học', FALSE);

-- Activate MATH for Grade 1 & Grade 6; register inactive mappings for other grades
INSERT INTO grade_subjects (grade_id, subject_id, is_active)
SELECT g.id, s.id, CASE WHEN g.level_number IN (1, 6) THEN TRUE ELSE FALSE END
FROM grades g
CROSS JOIN subjects s
WHERE s.code = 'MATH';

-- Grade 1 Math Chapters & Topics (CT GDPT 2018)
SET @gs_g1_math = (SELECT gs.id FROM grade_subjects gs JOIN grades g ON gs.grade_id = g.id JOIN subjects s ON gs.subject_id = s.id WHERE g.level_number = 1 AND s.code = 'MATH');

INSERT INTO chapters (grade_subject_id, semester, order_index, name) VALUES
    (@gs_g1_math, 1, 1, 'Các số từ 0 đến 10'),
    (@gs_g1_math, 1, 2, 'Làm quen với một số hình phẳng'),
    (@gs_g1_math, 1, 3, 'Phép cộng, phép trừ trong phạm vi 10'),
    (@gs_g1_math, 2, 4, 'Các số đến 100 & Phép tính không nhớ'),
    (@gs_g1_math, 2, 5, 'Hình khối & Đo độ dài, thời gian');

SET @c1_1 = (SELECT id FROM chapters WHERE grade_subject_id = @gs_g1_math AND order_index = 1);
SET @c1_2 = (SELECT id FROM chapters WHERE grade_subject_id = @gs_g1_math AND order_index = 2);
SET @c1_3 = (SELECT id FROM chapters WHERE grade_subject_id = @gs_g1_math AND order_index = 3);
SET @c1_4 = (SELECT id FROM chapters WHERE grade_subject_id = @gs_g1_math AND order_index = 4);
SET @c1_5 = (SELECT id FROM chapters WHERE grade_subject_id = @gs_g1_math AND order_index = 5);

INSERT INTO topics (chapter_id, order_index, name, description) VALUES
    (@c1_1, 1, 'Đếm và so sánh các số đến 10', 'Nhận biết, đếm số lượng đồ vật và so sánh lớn hơn, bé hơn, bằng nhau'),
    (@c1_1, 2, 'Thứ tự các số và tách gộp số', 'Xếp thứ tự dãy số và tách - gộp trong phạm vi 10'),
    (@c1_2, 1, 'Nhận biết hình vuông, hình tròn, tam giác, chữ nhật', 'Phân biệt các hình phẳng cơ bản qua hình ảnh trực quan'),
    (@c1_3, 1, 'Phép cộng trong phạm vi 10', 'Tính cộng nhẩm và ghép tranh với phép tính cộng'),
    (@c1_3, 2, 'Phép trừ trong phạm vi 10', 'Tính trừ nhẩm và bài toán có lời văn đơn giản'),
    (@c1_4, 1, 'Các số tròn chục và số có 2 chữ số', 'Cấu tạo chục - đơn vị và so sánh số đến 100'),
    (@c1_4, 2, 'Cộng, trừ không nhớ trong phạm vi 100', 'Đặt tính rồi tính và tính nhẩm'),
    (@c1_5, 1, 'Khối lập phương, khối hộp chữ nhật & Đo cm', 'Nhận dạng hình khối và đo độ dài bằng thước thẳng cm');

-- Grade 6 Math Chapters & Topics (CT GDPT 2018)
SET @gs_g6_math = (SELECT gs.id FROM grade_subjects gs JOIN grades g ON gs.grade_id = g.id JOIN subjects s ON gs.subject_id = s.id WHERE g.level_number = 6 AND s.code = 'MATH');

INSERT INTO chapters (grade_subject_id, semester, order_index, name) VALUES
    (@gs_g6_math, 1, 1, 'Tập hợp các số tự nhiên'),
    (@gs_g6_math, 1, 2, 'Tính chia hết trong tập hợp các số tự nhiên'),
    (@gs_g6_math, 1, 3, 'Số nguyên'),
    (@gs_g6_math, 2, 4, 'Phân số và Số thập phân'),
    (@gs_g6_math, 2, 5, 'Hình học trực quan, Đoạn thẳng & Góc'),
    (@gs_g6_math, 2, 6, 'Một số yếu tố Thống kê và Xác suất');

SET @c6_1 = (SELECT id FROM chapters WHERE grade_subject_id = @gs_g6_math AND order_index = 1);
SET @c6_2 = (SELECT id FROM chapters WHERE grade_subject_id = @gs_g6_math AND order_index = 2);
SET @c6_3 = (SELECT id FROM chapters WHERE grade_subject_id = @gs_g6_math AND order_index = 3);
SET @c6_4 = (SELECT id FROM chapters WHERE grade_subject_id = @gs_g6_math AND order_index = 4);
SET @c6_5 = (SELECT id FROM chapters WHERE grade_subject_id = @gs_g6_math AND order_index = 5);
SET @c6_6 = (SELECT id FROM chapters WHERE grade_subject_id = @gs_g6_math AND order_index = 6);

INSERT INTO topics (chapter_id, order_index, name, description) VALUES
    (@c6_1, 1, 'Tập hợp, phần tử và thứ tự thực hiện phép tính', 'Ký hiệu tập hợp, lũy thừa với số mũ tự nhiên'),
    (@c6_1, 2, 'Lũy thừa với số mũ tự nhiên', 'Nhân, chia hai lũy thừa cùng cơ số'),
    (@c6_2, 1, 'Dấu hiệu chia hết, Số nguyên tố & Hợp số', 'Dấu hiệu chia hết cho 2, 3, 5, 9 và phân tích thừa số nguyên tố'),
    (@c6_2, 2, 'Ước chung lớn nhất (ƯCLN) & Bội chung nhỏ nhất (BCNN)', 'Tìm ƯCLN, BCNN và bài toán thực tế'),
    (@c6_3, 1, 'Phép cộng, trừ, nhân, chia số nguyên', 'Quy tắc dấu ngoặc và tính toán số nguyên'),
    (@c6_4, 1, 'Phân số và các phép tính phân số', 'Rút gọn, quy đồng, cộng trừ nhân chia phân số'),
    (@c6_4, 2, 'Số thập phân và tỉ số phần trăm', 'Chuyển đổi phân số - số thập phân và giải toán phần trăm'),
    (@c6_5, 1, 'Chu vi, diện tích hình phẳng & Điểm, đường thẳng, góc', 'Tính diện tích hình chữ nhật, hình thoi, hình bình hành, góc cơ bản'),
    (@c6_6, 1, 'Biểu đồ tranh, biểu đồ cột & Xác suất thực nghiệm', 'Đọc bảng dữ liệu và tính xác suất thực nghiệm đơn giản');

-- Standard Exam Templates
INSERT INTO exam_templates (grade_subject_id, semester, name, default_duration_minutes, matrix_config) VALUES
    (@gs_g1_math, 1, 'Cấu trúc đề thi Học kỳ 1 — Toán Lớp 1 (35 phút)', 35,
     JSON_OBJECT('totalScore', 10, 'sections', JSON_ARRAY(
         JSON_OBJECT('type', 'SINGLE_CHOICE', 'count', 4, 'points', 4),
         JSON_OBJECT('type', 'MATCHING', 'count', 1, 'points', 2),
         JSON_OBJECT('type', 'FILL_IN_BLANK', 'count', 2, 'points', 2),
         JSON_OBJECT('type', 'SHORT_ANSWER', 'count', 1, 'points', 2)
     ))),
    (@gs_g6_math, 1, 'Cấu trúc đề thi Học kỳ 1 — Toán Lớp 6 (90 phút)', 90,
     JSON_OBJECT('totalScore', 10, 'sections', JSON_ARRAY(
         JSON_OBJECT('type', 'SINGLE_CHOICE', 'count', 4, 'points', 2),
         JSON_OBJECT('type', 'TRUE_FALSE', 'count', 1, 'points', 2),
         JSON_OBJECT('type', 'FILL_IN_BLANK', 'count', 2, 'points', 1),
         JSON_OBJECT('type', 'ESSAY', 'count', 2, 'points', 5)
     )));

-- System default AI Quota
INSERT INTO ai_quota_configs (scope_type, scope_id, daily_limit, monthly_limit, used_today, used_month, last_reset_date)
VALUES ('SYSTEM', 0, 500, 10000, 0, 0, UTC_DATE());
