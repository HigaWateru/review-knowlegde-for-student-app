package com.eduplatform.backend.common.config;

import com.eduplatform.backend.auth.*;
import com.eduplatform.backend.classroom.*;
import com.eduplatform.backend.curriculum.*;
import com.eduplatform.backend.exam.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * Seeds demo accounts, classrooms, and rich Grade 1 & Grade 6 Math exams in dev profile only.
 */
@Component
@ConditionalOnProperty(name = "app.seed-demo-data", havingValue = "true")
public class DemoDataInitializer implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(DemoDataInitializer.class);

    private final UserRepository userRepo;
    private final GradeRepository gradeRepo;
    private final SubjectRepository subjectRepo;
    private final GradeSubjectRepository gsRepo;
    private final ChapterRepository chapterRepo;
    private final TopicRepository topicRepo;
    private final ClassroomRepository classroomRepo;
    private final ClassroomMemberRepository memberRepo;
    private final ClassroomAssignmentRepository assignmentRepo;
    private final ExamRepository examRepo;
    private final ExamQuestionRepository questionRepo;
    private final PasswordEncoder passwordEncoder;
    private final JsonHelper jsonHelper;

    public DemoDataInitializer(UserRepository userRepo, GradeRepository gradeRepo, SubjectRepository subjectRepo,
                               GradeSubjectRepository gsRepo, ChapterRepository chapterRepo, TopicRepository topicRepo,
                               ClassroomRepository classroomRepo, ClassroomMemberRepository memberRepo,
                               ClassroomAssignmentRepository assignmentRepo, ExamRepository examRepo,
                               ExamQuestionRepository questionRepo, PasswordEncoder passwordEncoder,
                               JsonHelper jsonHelper) {
        this.userRepo = userRepo;
        this.gradeRepo = gradeRepo;
        this.subjectRepo = subjectRepo;
        this.gsRepo = gsRepo;
        this.chapterRepo = chapterRepo;
        this.topicRepo = topicRepo;
        this.classroomRepo = classroomRepo;
        this.memberRepo = memberRepo;
        this.assignmentRepo = assignmentRepo;
        this.examRepo = examRepo;
        this.questionRepo = questionRepo;
        this.passwordEncoder = passwordEncoder;
        this.jsonHelper = jsonHelper;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (userRepo.existsByUsername("admin")) return;

        Grade g1 = gradeRepo.findByLevelNumber(1).orElseThrow();
        Grade g6 = gradeRepo.findByLevelNumber(6).orElseThrow();
        Subject math = subjectRepo.findByCode("MATH").orElseThrow();
        GradeSubject gs1 = gsRepo.findByGradeIdAndSubjectId(g1.getId(), math.getId()).orElseThrow();
        GradeSubject gs6 = gsRepo.findByGradeIdAndSubjectId(g6.getId(), math.getId()).orElseThrow();

        User admin = createUser("admin", "admin@eduplatform.local", "Admin@123", "Quản trị viên Hệ thống", UserRole.ADMIN, UserStatus.ACTIVE, null);
        User teacher = createUser("teacher1", "teacher1@eduplatform.local", "Teacher@123", "Cô Nguyễn Thị Hoa", UserRole.TEACHER, UserStatus.ACTIVE, null);
        createUser("teacher_pending", "pending@eduplatform.local", "Teacher@123", "Thầy Trần Minh (Chờ duyệt)", UserRole.TEACHER, UserStatus.PENDING_APPROVAL, null);
        User stu1 = createUser("student1", "student1@eduplatform.local", "Student@123", "Bé An (Lớp 1)", UserRole.STUDENT, UserStatus.ACTIVE, g1.getId());
        User stu6 = createUser("student6", "student6@eduplatform.local", "Student@123", "Minh Quân (Lớp 6)", UserRole.STUDENT, UserStatus.ACTIVE, g6.getId());

        List<Chapter> c1List = chapterRepo.findByGradeSubjectIdOrderBySemesterAscOrderIndexAsc(gs1.getId());
        List<Topic> t1List = topicRepo.findByChapterIdInOrderByOrderIndexAsc(c1List.stream().map(Chapter::getId).toList());
        List<Chapter> c6List = chapterRepo.findByGradeSubjectIdOrderBySemesterAscOrderIndexAsc(gs6.getId());
        List<Topic> t6List = topicRepo.findByChapterIdInOrderByOrderIndexAsc(c6List.stream().map(Chapter::getId).toList());

        // Public Bank Exam 1: Grade 1 Math
        Exam exam1 = createExam(admin.getId(), gs1.getId(), c1List.get(0).getId(), BankType.PUBLIC_BANK, null,
                "Đề Ôn tập Học kỳ 1 — Toán Lớp 1 (Cơ bản)", "Đề mẫu bám sát CT GDPT 2018 cho học sinh Lớp 1.", 1, 35, ExamStatus.PUBLISHED);
        addQ(exam1.getId(), t1List.get(0).getId(), 1, QuestionType.SINGLE_CHOICE, GradingMode.AUTO_RULE, "2.50",
                "Số nào lớn hơn trong hai số sau: $5$ và $8$?",
                Map.of("options", List.of(Map.of("key", "A", "text", "Số 5"), Map.of("key", "B", "text", "Số 8"), Map.of("key", "C", "text", "Bằng nhau"))),
                Map.of("correctOption", "B"), null, "Vì 8 đứng sau 5 trên tia số nên 8 > 5.");
        addQ(exam1.getId(), t1List.get(3).getId(), 2, QuestionType.MATCHING, GradingMode.AUTO_RULE, "2.50",
                "Bé hãy nối phép tính ở cột trái với kết quả đúng ở cột phải nhé!",
                Map.of("left", List.of(Map.of("id", "L1", "text", "3 + 4"), Map.of("id", "L2", "text", "5 + 5")),
                        "right", List.of(Map.of("id", "R1", "text", "7"), Map.of("id", "R2", "text", "10"))),
                Map.of("pairs", Map.of("L1", "R1", "L2", "R2")), null, "3 + 4 = 7 và 5 + 5 = 10.");
        addQ(exam1.getId(), t1List.get(4).getId(), 3, QuestionType.FILL_IN_BLANK, GradingMode.AUTO_RULE, "2.50",
                "Điền số thích hợp: $9 - 3 = ?$",
                Map.of("placeholder", "Nhập số..."),
                Map.of("acceptedValues", List.of("6")), null, "9 bớt 3 còn 6.");
        addQ(exam1.getId(), t1List.get(3).getId(), 4, QuestionType.SHORT_ANSWER, GradingMode.AI_ASSISTED, "2.50",
                "Lan có 4 cái kẹo, mẹ cho thêm 3 cái kẹo. Hỏi Lan có tất cả mấy cái kẹo?",
                Map.of("hint", "Bé có thể viết đáp số hoặc vẽ hình"),
                null, "Lan có tất cả 7 cái kẹo (4 + 3 = 7).", "Số kẹo của Lan là: 4 + 3 = 7 (cái kẹo).");
        recalcExam(exam1);

        // Public Bank Exam 2: Grade 6 Math (with LaTeX fractions, powers, TRUE_FALSE cluster, ESSAY AI_ASSISTED)
        Exam exam6 = createExam(teacher.getId(), gs6.getId(), c6List.get(0).getId(), BankType.PUBLIC_BANK, null,
                "Đề Luyện thi Học kỳ 1 — Toán Lớp 6 (Chuẩn mới)", "Bám sát cấu trúc đề thi THCS gồm Trắc nghiệm, Đúng/Sai, Điền số và Tự luận.", 1, 60, ExamStatus.PUBLISHED);
        addQ(exam6.getId(), t6List.get(1).getId(), 1, QuestionType.SINGLE_CHOICE, GradingMode.AUTO_RULE, "2.00",
                "Kết quả của phép tính $2^3 \\cdot 2^2$ là:",
                Map.of("options", List.of(
                        Map.of("key", "A", "text", "$2^5 = 32$"),
                        Map.of("key", "B", "text", "$2^6 = 64$"),
                        Map.of("key", "C", "text", "$4^5$"),
                        Map.of("key", "D", "text", "$2^1 = 2$")
                )),
                Map.of("correctOption", "A"), null, "Nhân hai lũy thừa cùng cơ số: $2^3 \\cdot 2^2 = 2^{3+2} = 2^5 = 32$.");
        addQ(exam6.getId(), t6List.get(2).getId(), 2, QuestionType.TRUE_FALSE, GradingMode.AUTO_RULE, "2.00",
                "Xét tính Đúng / Sai của các khẳng định sau:",
                Map.of("items", List.of(
                        Map.of("key", "a", "text", "Số $2$ là số nguyên tố chẵn duy nhất."),
                        Map.of("key", "b", "text", "Mọi số lẻ đều là số nguyên tố."),
                        Map.of("key", "c", "text", "Số $120$ chia hết cho cả $2, 3$ và $5$."),
                        Map.of("key", "d", "text", "Số $0$ là ước của mọi số tự nhiên.")
                )),
                Map.of("items", Map.of("a", true, "b", false, "c", true, "d", false)), null,
                "a) Đúng; b) Sai (9 là hợp số); c) Đúng; d) Sai (0 không là ước của số nào).");
        addQ(exam6.getId(), t6List.get(5).getId(), 3, QuestionType.FILL_IN_BLANK, GradingMode.AUTO_RULE, "2.00",
                "Tính giá trị biểu thức: $\\frac{1}{2} + \\frac{1}{4}$ (ghi dưới dạng số thập phân):",
                Map.of("placeholder", "Ví dụ: 0.75"),
                Map.of("acceptedValues", List.of("0.75", "0,75", "3/4", "\\frac{3}{4}")), null,
                "$\\frac{1}{2} + \\frac{1}{4} = \\frac{3}{4} = 0.75$.");
        addQ(exam6.getId(), t6List.get(4).getId(), 4, QuestionType.ESSAY, GradingMode.AI_ASSISTED, "4.00",
                "Tìm số nguyên $x$, biết: $2x - 5 = 11$. Trình bày rõ các bước giải.",
                Map.of("hint", "Học sinh có thể gõ LaTeX, vẽ tay hoặc chụp ảnh vở."),
                null, "2x = 11 + 5 = 16; x = 16 : 2 = 8. Vậy x = 8.",
                "Bước 1: $2x = 11 + 5 = 16$ (2đ).\nBước 2: $x = 16 : 2 = 8$ (2đ).\nKết luận: $x = 8$.");
        recalcExam(exam6);

        // Semester 2 Public Bank Exams (for semester filtering demo)
        Exam exam1Hk2 = createExam(admin.getId(), gs1.getId(), c1List.get(Math.min(3, c1List.size() - 1)).getId(), BankType.PUBLIC_BANK, null,
                "Đề Ôn tập Học kỳ 2 — Toán Lớp 1 (Số đến 100)", "Ôn tập các số có 2 chữ số, cộng trừ không nhớ và đo độ dài.", 2, 35, ExamStatus.PUBLISHED);
        addQ(exam1Hk2.getId(), t1List.get(Math.min(5, t1List.size() - 1)).getId(), 1, QuestionType.SINGLE_CHOICE, GradingMode.AUTO_RULE, "5.00",
                "Số gồm 4 chục và 5 đơn vị viết là:",
                Map.of("options", List.of(Map.of("key", "A", "text", "54"), Map.of("key", "B", "text", "45"), Map.of("key", "C", "text", "405"))),
                Map.of("correctOption", "B"), null, "4 chục là 40, thêm 5 đơn vị là 45.");
        addQ(exam1Hk2.getId(), t1List.get(Math.min(6, t1List.size() - 1)).getId(), 2, QuestionType.FILL_IN_BLANK, GradingMode.AUTO_RULE, "5.00",
                "Tính nhẩm: $30 + 25 = ?$", Map.of("placeholder", "Nhập số..."), Map.of("acceptedValues", List.of("55")), null, "30 + 20 = 50, thêm 5 bằng 55.");
        recalcExam(exam1Hk2);

        Exam exam6Hk2 = createExam(teacher.getId(), gs6.getId(), c6List.get(Math.min(3, c6List.size() - 1)).getId(), BankType.PUBLIC_BANK, null,
                "Đề Ôn tập Học kỳ 2 — Toán Lớp 6 (Phân số & Xác suất)", "Tổng hợp kiến thức phân số, số thập phân, hình học trực quan và xác suất thực nghiệm.", 2, 60, ExamStatus.PUBLISHED);
        addQ(exam6Hk2.getId(), t6List.get(Math.min(5, t6List.size() - 1)).getId(), 1, QuestionType.SINGLE_CHOICE, GradingMode.AUTO_RULE, "4.00",
                "Rút gọn phân số $\\frac{18}{24}$ về phân số tối giản:",
                Map.of("options", List.of(Map.of("key", "A", "text", "$\\frac{3}{4}$"), Map.of("key", "B", "text", "$\\frac{6}{8}$"), Map.of("key", "C", "text", "$\\frac{9}{12}$"))),
                Map.of("correctOption", "A"), null, "Chia cả tử và mẫu cho ƯCLN(18,24) = 6 được $\\frac{3}{4}$.");
        addQ(exam6Hk2.getId(), t6List.get(Math.min(6, t6List.size() - 1)).getId(), 2, QuestionType.FILL_IN_BLANK, GradingMode.AUTO_RULE, "3.00",
                "Đổi $\\frac{3}{5}$ ra số thập phân:", Map.of("placeholder", "Ví dụ: 0.6"), Map.of("acceptedValues", List.of("0.6", "0,6")), null, "$3 : 5 = 0.6$.");
        addQ(exam6Hk2.getId(), t6List.get(Math.min(7, t6List.size() - 1)).getId(), 3, QuestionType.SHORT_ANSWER, GradingMode.AI_ASSISTED, "3.00",
                "Một hình chữ nhật có chiều dài $8\\text{ cm}$, chiều rộng $5\\text{ cm}$. Tính diện tích hình chữ nhật đó.",
                Map.of("hint", "Ghi rõ công thức và đơn vị"), null, "Diện tích hình chữ nhật là 8 × 5 = 40 cm².",
                "S = dài × rộng = 8 × 5 = 40 (cm²).");
        recalcExam(exam6Hk2);

        // One pending review exam for Admin queue demo
        Exam pendingExam = createExam(teacher.getId(), gs6.getId(), c6List.get(1).getId(), BankType.PUBLIC_BANK, null,
                "Đề Chuyên đề ƯCLN & BCNN — Toán 6 (Chờ Admin duyệt)", "Đề đóng góp Kho chung đang chờ phê duyệt.", 1, 45, ExamStatus.PENDING_REVIEW);
        addQ(pendingExam.getId(), t6List.get(3).getId(), 1, QuestionType.SINGLE_CHOICE, GradingMode.AUTO_RULE, "10.00",
                "ƯCLN(12, 18) bằng bao nhiêu?",
                Map.of("options", List.of(Map.of("key", "A", "text", "3"), Map.of("key", "B", "text", "6"), Map.of("key", "C", "text", "36"))),
                Map.of("correctOption", "B"), null, "12 = 2^2*3, 18 = 2*3^2 nên ƯCLN = 2*3 = 6.");
        recalcExam(pendingExam);

        // Classroom "Toán 6A1" with student6 enrolled & 2 assignments (CLOSED & OPEN)
        Classroom cls6 = new Classroom();
        cls6.setTeacherId(teacher.getId());
        cls6.setGradeSubjectId(gs6.getId());
        cls6.setName("Toán 6A1 - HK1");
        cls6.setSchoolYear("2026-2027");
        cls6.setJoinCode("TOAN6A");
        cls6.setStatus("ACTIVE");
        cls6 = classroomRepo.save(cls6);

        ClassroomMember cm = new ClassroomMember();
        cm.setClassroomId(cls6.getId());
        cm.setStudentId(stu6.getId());
        cm.setStatus("ACTIVE");
        memberRepo.save(cm);

        ClassroomAssignment closedA = new ClassroomAssignment();
        closedA.setClassroomId(cls6.getId());
        closedA.setExamId(exam6.getId());
        closedA.setTitle("Kiểm tra 15 phút (Chế độ Đóng)");
        closedA.setExamMode(ExamMode.CLOSED);
        closedA.setDurationMinutes(15);
        closedA.setMaxAttempts(3);
        closedA.setSolutionReleasePolicy("IMMEDIATE");
        assignmentRepo.save(closedA);

        ClassroomAssignment openA = new ClassroomAssignment();
        openA.setClassroomId(cls6.getId());
        openA.setExamId(exam6.getId());
        openA.setTitle("Bài ôn tập tự do ở nhà (Chế độ Mở)");
        openA.setExamMode(ExamMode.OPEN);
        openA.setMaxAttempts(0);
        openA.setSolutionReleasePolicy("IMMEDIATE");
        assignmentRepo.save(openA);

        // Classroom for Grade 1
        Classroom cls1 = new Classroom();
        cls1.setTeacherId(teacher.getId());
        cls1.setGradeSubjectId(gs1.getId());
        cls1.setName("Toán 1A - Vui học");
        cls1.setSchoolYear("2026-2027");
        cls1.setJoinCode("TOAN1A");
        cls1.setStatus("ACTIVE");
        cls1 = classroomRepo.save(cls1);

        ClassroomMember cm1 = new ClassroomMember();
        cm1.setClassroomId(cls1.getId());
        cm1.setStudentId(stu1.getId());
        cm1.setStatus("ACTIVE");
        memberRepo.save(cm1);

        ClassroomAssignment a1 = new ClassroomAssignment();
        a1.setClassroomId(cls1.getId());
        a1.setExamId(exam1.getId());
        a1.setTitle("Phiếu ôn tập cuối tuần Lớp 1 (Chế độ Mở)");
        a1.setExamMode(ExamMode.OPEN);
        a1.setMaxAttempts(0);
        a1.setSolutionReleasePolicy("IMMEDIATE");
        assignmentRepo.save(a1);

        log.info("Seeded demo accounts: admin/Admin@123, teacher1/Teacher@123, student1/Student@123, student6/Student@123 (join codes: TOAN1A, TOAN6A)");
    }

    private User createUser(String username, String email, String pass, String fullName, UserRole role, UserStatus status, Long gradeId) {
        User u = new User();
        u.setUsername(username);
        u.setEmail(email);
        u.setPasswordHash(passwordEncoder.encode(pass));
        u.setFullName(fullName);
        u.setRole(role);
        u.setStatus(status);
        u.setDefaultGradeId(gradeId);
        return userRepo.save(u);
    }

    private Exam createExam(Long authorId, Long gsId, Long chapterId, BankType bank, Long clsId,
                            String title, String desc, int semester, int duration, ExamStatus status) {
        Exam e = new Exam();
        e.setAuthorId(authorId);
        e.setGradeSubjectId(gsId);
        e.setChapterId(chapterId);
        e.setBankType(bank);
        e.setClassroomId(clsId);
        e.setTitle(title);
        e.setDescription(desc);
        e.setSemester(semester);
        e.setExamType("FINAL");
        e.setDefaultDurationMinutes(duration);
        e.setStatus(status);
        if (status == ExamStatus.PUBLISHED) e.setPublishedAt(Instant.now());
        return examRepo.save(e);
    }

    private void addQ(Long examId, Long topicId, int order, QuestionType type, GradingMode mode, String score,
                      String prompt, Object payload, Object key, String refAns, String explanation) {
        ExamQuestion q = new ExamQuestion();
        q.setExamId(examId);
        q.setTopicId(topicId);
        q.setOrderIndex(order);
        q.setQuestionType(type);
        q.setDifficulty(order == 4 ? "HARD" : "MEDIUM");
        q.setMaxScore(new BigDecimal(score));
        q.setGradingMode(mode);
        q.setPromptText(prompt);
        q.setQuestionPayload(jsonHelper.toJson(payload));
        q.setAnswerKey(jsonHelper.toJson(key));
        q.setReferenceAnswer(refAns);
        q.setSolutionExplanation(explanation);
        questionRepo.save(q);
    }

    private void recalcExam(Exam exam) {
        BigDecimal total = questionRepo.findByExamIdOrderByOrderIndexAsc(exam.getId()).stream()
                .map(ExamQuestion::getMaxScore).reduce(BigDecimal.ZERO, BigDecimal::add);
        exam.setTotalScore(total);
        examRepo.save(exam);
    }
}
