package com.eduplatform.backend.exam;

import com.eduplatform.backend.auth.User;
import com.eduplatform.backend.auth.UserRepository;
import com.eduplatform.backend.common.config.JsonHelper;
import com.eduplatform.backend.common.exception.BusinessException;
import com.eduplatform.backend.common.exception.ErrorCode;
import com.eduplatform.backend.common.security.CurrentUser;
import com.eduplatform.backend.common.security.OwnershipGuard;
import com.eduplatform.backend.curriculum.ExamTemplate;
import com.eduplatform.backend.curriculum.ExamTemplateRepository;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;

@Service
public class ExamService {
    private final ExamRepository examRepo;
    private final ExamQuestionRepository questionRepo;
    private final ExamReviewLogRepository reviewLogRepo;
    private final ExamTemplateRepository templateRepo;
    private final UserRepository userRepo;
    private final OwnershipGuard ownershipGuard;
    private final JsonHelper jsonHelper;

    public ExamService(ExamRepository examRepo, ExamQuestionRepository questionRepo,
                       ExamReviewLogRepository reviewLogRepo, ExamTemplateRepository templateRepo,
                       UserRepository userRepo, OwnershipGuard ownershipGuard, JsonHelper jsonHelper) {
        this.examRepo = examRepo;
        this.questionRepo = questionRepo;
        this.reviewLogRepo = reviewLogRepo;
        this.templateRepo = templateRepo;
        this.userRepo = userRepo;
        this.ownershipGuard = ownershipGuard;
        this.jsonHelper = jsonHelper;
    }

    public record CreateExamRequest(
            @NotNull Long gradeSubjectId,
            Long chapterId,
            Long templateId,
            @NotNull BankType bankType,
            Long classroomId,
            @NotBlank String title,
            String description,
            Integer semester,
            String examType,
            Integer defaultDurationMinutes
    ) {}

    public record UpsertQuestionRequest(
            @NotNull Long topicId,
            @NotNull Integer orderIndex,
            @NotNull QuestionType questionType,
            String difficulty,
            @NotNull BigDecimal maxScore,
            GradingMode gradingMode,
            @NotBlank String promptText,
            Object promptMediaUrls,
            Object questionPayload,
            Object answerKey,
            String referenceAnswer,
            Object referenceMediaUrls,
            Object gradingRubric,
            String solutionExplanation
    ) {}

    public record ReviewDecisionRequest(String comment) {}

    public record UpdateExamRequest(
            String title,
            String description,
            Integer semester,
            String examType,
            Integer defaultDurationMinutes,
            Long templateId
    ) {}

    public record ReorderQuestionsRequest(@NotNull List<Long> questionIds) {}

    public record MatrixSectionCheck(
            String questionType,
            int expectedCount,
            int actualCount,
            BigDecimal expectedPoints,
            BigDecimal actualPoints,
            boolean matched
    ) {}

    public record MatrixCheckView(
            boolean hasTemplate,
            Long templateId,
            String templateName,
            boolean matched,
            BigDecimal expectedTotalScore,
            BigDecimal actualTotalScore,
            List<MatrixSectionCheck> sections
    ) {}

    public record QuestionDetailView(
            Long id, Long examId, Long topicId, Integer orderIndex, QuestionType questionType,
            String difficulty, BigDecimal maxScore, GradingMode gradingMode, String promptText,
            JsonNode promptMediaUrls, JsonNode questionPayload, JsonNode answerKey,
            String referenceAnswer, JsonNode referenceMediaUrls, JsonNode gradingRubric,
            String solutionExplanation
    ) {}

    public record ExamSummaryView(
            Long id, Long authorId, String authorName, Long gradeSubjectId, Long chapterId,
            BankType bankType, Long classroomId, String title, String description, Integer semester,
            String examType, Integer defaultDurationMinutes, BigDecimal totalScore, ExamStatus status,
            Integer versionNo, int questionCount, Instant publishedAt, Instant updatedAt
    ) {}

    public record ExamDetailView(ExamSummaryView exam, List<QuestionDetailView> questions, List<ReviewLogView> reviewLogs) {}
    public record ReviewLogView(Long id, Long actorId, ExamStatus fromStatus, ExamStatus toStatus, String comment, Instant createdAt) {}

    @Transactional
    public ExamSummaryView createExam(CurrentUser user, CreateExamRequest req) {
        if (req.bankType() == BankType.CLASS_BANK) {
            if (req.classroomId() == null) {
                throw new BusinessException(ErrorCode.VALIDATION_ERROR, "Đề Kho lớp học (CLASS_BANK) bắt buộc chọn classroomId.");
            }
            ownershipGuard.requireTeachingClassroom(req.classroomId(), user);
        }
        Exam e = new Exam();
        e.setAuthorId(user.id());
        e.setGradeSubjectId(req.gradeSubjectId());
        e.setChapterId(req.chapterId());
        e.setTemplateId(req.templateId());
        e.setBankType(req.bankType());
        e.setClassroomId(req.bankType() == BankType.CLASS_BANK ? req.classroomId() : null);
        e.setTitle(req.title().trim());
        e.setDescription(req.description());
        e.setSemester(req.semester());
        e.setExamType(req.examType() != null ? req.examType() : "TOPIC_PRACTICE");
        e.setDefaultDurationMinutes(req.defaultDurationMinutes() != null ? req.defaultDurationMinutes() : 45);
        e.setStatus(ExamStatus.DRAFT);
        return toSummary(examRepo.save(e));
    }

    @Transactional
    public QuestionDetailView addQuestion(Long examId, CurrentUser user, UpsertQuestionRequest req) {
        Exam exam = examRepo.findById(examId).orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
        ownershipGuard.requireExamEditable(exam, user);
        if (exam.getBankType() == BankType.PUBLIC_BANK && exam.getStatus() == ExamStatus.PENDING_REVIEW && !user.isAdmin()) {
            throw new BusinessException(ErrorCode.INVALID_STATE_TRANSITION, "Không thể sửa đề đang chờ Admin duyệt.");
        }
        ExamQuestion q = new ExamQuestion();
        applyQuestionFields(q, examId, req);
        q = questionRepo.save(q);
        recalculateTotalScore(exam);
        return toQuestionView(q);
    }

    @Transactional
    public QuestionDetailView updateQuestion(Long examId, Long questionId, CurrentUser user, UpsertQuestionRequest req) {
        Exam exam = examRepo.findById(examId).orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
        ownershipGuard.requireExamEditable(exam, user);
        ExamQuestion q = questionRepo.findById(questionId).orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
        if (!q.getExamId().equals(examId)) {
            throw new BusinessException(ErrorCode.NOT_FOUND);
        }
        applyQuestionFields(q, examId, req);
        q = questionRepo.save(q);
        exam.setVersionNo(exam.getVersionNo() + 1);
        recalculateTotalScore(exam);
        return toQuestionView(q);
    }

    @Transactional
    public void deleteQuestion(Long examId, Long questionId, CurrentUser user) {
        Exam exam = examRepo.findById(examId).orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
        ownershipGuard.requireExamEditable(exam, user);
        ExamQuestion q = questionRepo.findById(questionId).orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
        if (q.getExamId().equals(examId)) {
            questionRepo.delete(q);
            recalculateTotalScore(exam);
        }
    }

    /**
     * Teacher has full authority over CLASS_BANK exams: publish directly without Admin review (AGENTS.md §3.2).
     */
    @Transactional
    public ExamSummaryView publishClassExam(Long examId, CurrentUser user) {
        Exam exam = examRepo.findById(examId).orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
        ownershipGuard.requireExamEditable(exam, user);
        if (exam.getBankType() != BankType.CLASS_BANK) {
            throw new BusinessException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Đề Kho chung (PUBLIC_BANK) bắt buộc phải gửi Admin duyệt, không thể tự xuất bản.");
        }
        validateExamHasQuestions(examId);
        ExamStatus prev = exam.getStatus();
        exam.setStatus(ExamStatus.PUBLISHED);
        exam.setPublishedAt(Instant.now());
        examRepo.save(exam);
        recordReviewLog(examId, user.id(), prev, ExamStatus.PUBLISHED, "Giáo viên xuất bản Kho đề lớp học.");
        return toSummary(exam);
    }

    /**
     * PUBLIC_BANK exams must go through PENDING_REVIEW -> Admin approval (AGENTS.md §3.2, FR-REV-01).
     */
    @Transactional
    public ExamSummaryView submitForReview(Long examId, CurrentUser user) {
        Exam exam = examRepo.findById(examId).orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
        ownershipGuard.requireExamEditable(exam, user);
        if (exam.getBankType() != BankType.PUBLIC_BANK) {
            throw new BusinessException(ErrorCode.INVALID_STATE_TRANSITION, "Chỉ đề Kho chung mới cần gửi Admin duyệt.");
        }
        validateExamHasQuestions(examId);
        ExamStatus prev = exam.getStatus();
        exam.setStatus(ExamStatus.PENDING_REVIEW);
        examRepo.save(exam);
        recordReviewLog(examId, user.id(), prev, ExamStatus.PENDING_REVIEW, "Gửi đề xuất bản lên Kho đề chung.");
        return toSummary(exam);
    }

    @Transactional
    public ExamSummaryView approvePublicExam(Long examId, CurrentUser admin, String comment) {
        Exam exam = examRepo.findById(examId).orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
        if (exam.getBankType() != BankType.PUBLIC_BANK) {
            throw new BusinessException(ErrorCode.INVALID_STATE_TRANSITION);
        }
        ExamStatus prev = exam.getStatus();
        exam.setStatus(ExamStatus.PUBLISHED);
        exam.setPublishedAt(Instant.now());
        examRepo.save(exam);
        recordReviewLog(examId, admin.id(), prev, ExamStatus.PUBLISHED, comment != null ? comment : "Đã phê duyệt.");
        return toSummary(exam);
    }

    @Transactional
    public ExamSummaryView rejectPublicExam(Long examId, CurrentUser admin, String comment) {
        if (comment == null || comment.isBlank()) {
            throw new BusinessException(ErrorCode.REJECT_COMMENT_REQUIRED);
        }
        Exam exam = examRepo.findById(examId).orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
        ExamStatus prev = exam.getStatus();
        exam.setStatus(ExamStatus.REJECTED);
        examRepo.save(exam);
        recordReviewLog(examId, admin.id(), prev, ExamStatus.REJECTED, comment.trim());
        return toSummary(exam);
    }

    @Transactional
    public ExamSummaryView withdrawReview(Long examId, CurrentUser user) {
        Exam exam = examRepo.findById(examId).orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
        ownershipGuard.requireExamEditable(exam, user);
        if (exam.getBankType() != BankType.PUBLIC_BANK || exam.getStatus() != ExamStatus.PENDING_REVIEW) {
            throw new BusinessException(ErrorCode.INVALID_STATE_TRANSITION, "Chỉ có thể rút đề Kho chung đang chờ duyệt.");
        }
        exam.setStatus(ExamStatus.DRAFT);
        examRepo.save(exam);
        recordReviewLog(examId, user.id(), ExamStatus.PENDING_REVIEW, ExamStatus.DRAFT, "Giáo viên rút đề về nháp để chỉnh sửa.");
        return toSummary(exam);
    }

    @Transactional
    public ExamSummaryView archivePublicExam(Long examId, CurrentUser admin, String comment) {
        Exam exam = examRepo.findById(examId).orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
        if (exam.getBankType() != BankType.PUBLIC_BANK) {
            throw new BusinessException(ErrorCode.INVALID_STATE_TRANSITION);
        }
        ExamStatus prev = exam.getStatus();
        exam.setStatus(ExamStatus.ARCHIVED);
        examRepo.save(exam);
        recordReviewLog(examId, admin.id(), prev, ExamStatus.ARCHIVED,
                comment != null && !comment.isBlank() ? comment.trim() : "Admin gỡ/lưu trữ đề khỏi Kho chung.");
        return toSummary(exam);
    }

    @Transactional
    public ExamSummaryView cloneToClass(Long sourceExamId, Long targetClassroomId, CurrentUser teacher) {
        ownershipGuard.requireTeachingClassroom(targetClassroomId, teacher);
        Exam src = examRepo.findById(sourceExamId).orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
        if (src.getBankType() == BankType.PUBLIC_BANK && src.getStatus() != ExamStatus.PUBLISHED && !teacher.isAdmin()) {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }
        Exam copy = new Exam();
        copy.setAuthorId(teacher.id());
        copy.setGradeSubjectId(src.getGradeSubjectId());
        copy.setChapterId(src.getChapterId());
        copy.setTemplateId(src.getTemplateId());
        copy.setBankType(BankType.CLASS_BANK);
        copy.setClassroomId(targetClassroomId);
        copy.setTitle(src.getTitle() + " (Bản sao lớp)");
        copy.setDescription(src.getDescription());
        copy.setSemester(src.getSemester());
        copy.setExamType(src.getExamType());
        copy.setDefaultDurationMinutes(src.getDefaultDurationMinutes());
        copy.setTotalScore(src.getTotalScore());
        copy.setStatus(ExamStatus.DRAFT);
        copy.setParentExamId(src.getId());
        copy = examRepo.save(copy);

        for (ExamQuestion q : questionRepo.findByExamIdOrderByOrderIndexAsc(sourceExamId)) {
            ExamQuestion nq = new ExamQuestion();
            nq.setExamId(copy.getId());
            nq.setTopicId(q.getTopicId());
            nq.setOrderIndex(q.getOrderIndex());
            nq.setQuestionType(q.getQuestionType());
            nq.setDifficulty(q.getDifficulty());
            nq.setMaxScore(q.getMaxScore());
            nq.setGradingMode(q.getGradingMode());
            nq.setPromptText(q.getPromptText());
            nq.setPromptMediaUrls(q.getPromptMediaUrls());
            nq.setQuestionPayload(q.getQuestionPayload());
            nq.setAnswerKey(q.getAnswerKey());
            nq.setReferenceAnswer(q.getReferenceAnswer());
            nq.setReferenceMediaUrls(q.getReferenceMediaUrls());
            nq.setGradingRubric(q.getGradingRubric());
            nq.setSolutionExplanation(q.getSolutionExplanation());
            questionRepo.save(nq);
        }
        return toSummary(copy);
    }

    @Transactional
    public ExamSummaryView updateExam(Long examId, CurrentUser user, UpdateExamRequest req) {
        Exam exam = examRepo.findById(examId).orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
        ownershipGuard.requireExamEditable(exam, user);
        if (exam.getBankType() == BankType.PUBLIC_BANK && exam.getStatus() == ExamStatus.PENDING_REVIEW && !user.isAdmin()) {
            throw new BusinessException(ErrorCode.INVALID_STATE_TRANSITION, "Không thể sửa đề đang chờ Admin duyệt.");
        }
        if (req.title() != null && !req.title().isBlank()) exam.setTitle(req.title().trim());
        if (req.description() != null) exam.setDescription(req.description());
        if (req.semester() != null) exam.setSemester(req.semester());
        if (req.examType() != null && !req.examType().isBlank()) exam.setExamType(req.examType());
        if (req.defaultDurationMinutes() != null && req.defaultDurationMinutes() > 0) {
            exam.setDefaultDurationMinutes(req.defaultDurationMinutes());
        }
        if (req.templateId() != null) exam.setTemplateId(req.templateId());
        return toSummary(examRepo.save(exam));
    }

    @Transactional
    public List<QuestionDetailView> reorderQuestions(Long examId, CurrentUser user, List<Long> questionIds) {
        Exam exam = examRepo.findById(examId).orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
        ownershipGuard.requireExamEditable(exam, user);
        List<ExamQuestion> existing = questionRepo.findByExamIdOrderByOrderIndexAsc(examId);
        Map<Long, ExamQuestion> byId = new HashMap<>();
        existing.forEach(q -> byId.put(q.getId(), q));
        int order = 1;
        Set<Long> seen = new HashSet<>();
        for (Long qId : questionIds) {
            ExamQuestion q = byId.get(qId);
            if (q != null && seen.add(qId)) {
                q.setOrderIndex(order++);
                questionRepo.save(q);
            }
        }
        for (ExamQuestion q : existing) {
            if (!seen.contains(q.getId())) {
                q.setOrderIndex(order++);
                questionRepo.save(q);
            }
        }
        return questionRepo.findByExamIdOrderByOrderIndexAsc(examId).stream().map(this::toQuestionView).toList();
    }

    @Transactional(readOnly = true)
    public MatrixCheckView checkMatrix(Long examId, CurrentUser user) {
        Exam exam = examRepo.findById(examId).orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
        if (!user.isAdmin() && !exam.getAuthorId().equals(user.id())
                && !(exam.getBankType() == BankType.PUBLIC_BANK && exam.getStatus() == ExamStatus.PUBLISHED)) {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }
        List<ExamQuestion> questions = questionRepo.findByExamIdOrderByOrderIndexAsc(examId);
        BigDecimal actualTotal = questions.stream().map(ExamQuestion::getMaxScore).reduce(BigDecimal.ZERO, BigDecimal::add);

        if (exam.getTemplateId() == null) {
            return new MatrixCheckView(false, null, null, true, BigDecimal.ZERO, actualTotal, List.of());
        }
        ExamTemplate template = templateRepo.findById(exam.getTemplateId()).orElse(null);
        if (template == null) {
            return new MatrixCheckView(false, null, null, true, BigDecimal.ZERO, actualTotal, List.of());
        }

        Map<String, Integer> actualCountMap = new HashMap<>();
        Map<String, BigDecimal> actualPointMap = new HashMap<>();
        for (ExamQuestion q : questions) {
            String key = q.getQuestionType().name();
            actualCountMap.merge(key, 1, Integer::sum);
            actualPointMap.merge(key, q.getMaxScore(), BigDecimal::add);
        }

        JsonNode config = jsonHelper.readTree(template.getMatrixConfig());
        BigDecimal expectedTotal = config.path("totalScore").decimalValue();
        List<MatrixSectionCheck> sections = new ArrayList<>();
        boolean allMatched = actualTotal.compareTo(expectedTotal) == 0;
        if (config.has("sections") && config.get("sections").isArray()) {
            for (JsonNode s : config.get("sections")) {
                String type = s.path("type").asText("");
                int expCount = s.path("count").asInt(0);
                BigDecimal expPts = s.path("points").decimalValue();
                int actCount = actualCountMap.getOrDefault(type, 0);
                BigDecimal actPts = actualPointMap.getOrDefault(type, BigDecimal.ZERO);
                boolean secMatch = actCount == expCount && actPts.compareTo(expPts) == 0;
                if (!secMatch) allMatched = false;
                sections.add(new MatrixSectionCheck(type, expCount, actCount, expPts, actPts, secMatch));
            }
        }
        return new MatrixCheckView(true, template.getId(), template.getName(), allMatched, expectedTotal, actualTotal, sections);
    }

    @Transactional(readOnly = true)
    public List<ExamSummaryView> listPublicPublished(Long gradeSubjectId) {
        return listPublicPublished(gradeSubjectId, null, null, null, null);
    }

    @Transactional(readOnly = true)
    public List<ExamSummaryView> listPublicPublished(Long gradeSubjectId, Integer semester, String examType,
                                                     Long chapterId, String query) {
        List<Exam> list = gradeSubjectId != null
                ? examRepo.findByBankTypeAndStatusAndGradeSubjectIdOrderByPublishedAtDesc(BankType.PUBLIC_BANK, ExamStatus.PUBLISHED, gradeSubjectId)
                : examRepo.findByBankTypeAndStatusOrderByPublishedAtDesc(BankType.PUBLIC_BANK, ExamStatus.PUBLISHED);
        String needle = (query != null && !query.isBlank()) ? query.trim().toLowerCase() : null;
        return list.stream()
                .filter(e -> semester == null || Objects.equals(e.getSemester(), semester))
                .filter(e -> examType == null || examType.isBlank() || examType.equalsIgnoreCase(e.getExamType()))
                .filter(e -> chapterId == null || Objects.equals(e.getChapterId(), chapterId))
                .filter(e -> {
                    if (needle == null) return true;
                    String hay = ((e.getTitle() != null ? e.getTitle() : "") + " " + (e.getDescription() != null ? e.getDescription() : "")).toLowerCase();
                    return hay.contains(needle);
                })
                .map(this::toSummary)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<ExamSummaryView> listMine(CurrentUser user) {
        return examRepo.findByAuthorIdOrderByUpdatedAtDesc(user.id()).stream().map(this::toSummary).toList();
    }

    @Transactional(readOnly = true)
    public List<ExamSummaryView> listReviewQueue() {
        return examRepo.findByBankTypeAndStatusOrderByPublishedAtDesc(BankType.PUBLIC_BANK, ExamStatus.PENDING_REVIEW)
                .stream().map(this::toSummary).toList();
    }

    @Transactional(readOnly = true)
    public ExamDetailView getExamDetailForAuthorOrAdmin(Long examId, CurrentUser user) {
        Exam exam = examRepo.findById(examId).orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
        if (!user.isAdmin() && !exam.getAuthorId().equals(user.id())) {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }
        List<QuestionDetailView> qs = questionRepo.findByExamIdOrderByOrderIndexAsc(examId).stream().map(this::toQuestionView).toList();
        List<ReviewLogView> logs = reviewLogRepo.findByExamIdOrderByCreatedAtDesc(examId).stream()
                .map(l -> new ReviewLogView(l.getId(), l.getActorId(), l.getFromStatus(), l.getToStatus(), l.getComment(), l.getCreatedAt()))
                .toList();
        return new ExamDetailView(toSummary(exam), qs, logs);
    }

    private void applyQuestionFields(ExamQuestion q, Long examId, UpsertQuestionRequest req) {
        GradingMode mode = req.gradingMode() != null ? req.gradingMode() : defaultModeFor(req.questionType());
        if (mode == GradingMode.AI_ASSISTED) {
            if (req.questionType() != QuestionType.SHORT_ANSWER && req.questionType() != QuestionType.ESSAY) {
                throw new BusinessException(ErrorCode.VALIDATION_ERROR, "AI chấm chỉ áp dụng cho câu Trả lời ngắn hoặc Tự luận.");
            }
            if (req.referenceAnswer() == null || req.referenceAnswer().isBlank()) {
                throw new BusinessException(ErrorCode.AI_REFERENCE_ANSWER_REQUIRED);
            }
        }
        q.setExamId(examId);
        q.setTopicId(req.topicId());
        q.setOrderIndex(req.orderIndex());
        q.setQuestionType(req.questionType());
        q.setDifficulty(req.difficulty() != null ? req.difficulty() : "EASY");
        q.setMaxScore(req.maxScore());
        q.setGradingMode(mode);
        q.setPromptText(req.promptText());
        q.setPromptMediaUrls(jsonHelper.toJson(req.promptMediaUrls()));
        q.setQuestionPayload(jsonHelper.toJson(req.questionPayload()));
        q.setAnswerKey(jsonHelper.toJson(req.answerKey()));
        q.setReferenceAnswer(req.referenceAnswer());
        q.setReferenceMediaUrls(jsonHelper.toJson(req.referenceMediaUrls()));
        q.setGradingRubric(jsonHelper.toJson(req.gradingRubric()));
        q.setSolutionExplanation(req.solutionExplanation());
    }

    private GradingMode defaultModeFor(QuestionType type) {
        return switch (type) {
            case SINGLE_CHOICE, TRUE_FALSE, MATCHING, FILL_IN_BLANK -> GradingMode.AUTO_RULE;
            case SHORT_ANSWER, ESSAY -> GradingMode.MANUAL;
        };
    }

    private void validateExamHasQuestions(Long examId) {
        if (questionRepo.findByExamIdOrderByOrderIndexAsc(examId).isEmpty()) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "Đề thi phải có ít nhất 1 câu hỏi.");
        }
    }

    private void recalculateTotalScore(Exam exam) {
        BigDecimal sum = questionRepo.findByExamIdOrderByOrderIndexAsc(exam.getId()).stream()
                .map(ExamQuestion::getMaxScore)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        exam.setTotalScore(sum);
        examRepo.save(exam);
    }

    private void recordReviewLog(Long examId, Long actorId, ExamStatus from, ExamStatus to, String comment) {
        ExamReviewLog log = new ExamReviewLog();
        log.setExamId(examId);
        log.setActorId(actorId);
        log.setFromStatus(from);
        log.setToStatus(to);
        log.setComment(comment);
        reviewLogRepo.save(log);
    }

    public ExamSummaryView toSummary(Exam e) {
        String authorName = userRepo.findById(e.getAuthorId()).map(User::getFullName).orElse("");
        int count = questionRepo.findByExamIdOrderByOrderIndexAsc(e.getId()).size();
        return new ExamSummaryView(e.getId(), e.getAuthorId(), authorName, e.getGradeSubjectId(), e.getChapterId(),
                e.getBankType(), e.getClassroomId(), e.getTitle(), e.getDescription(), e.getSemester(),
                e.getExamType(), e.getDefaultDurationMinutes(), e.getTotalScore(), e.getStatus(),
                e.getVersionNo(), count, e.getPublishedAt(), e.getUpdatedAt());
    }

    private QuestionDetailView toQuestionView(ExamQuestion q) {
        return new QuestionDetailView(q.getId(), q.getExamId(), q.getTopicId(), q.getOrderIndex(),
                q.getQuestionType(), q.getDifficulty(), q.getMaxScore(), q.getGradingMode(),
                q.getPromptText(), jsonHelper.readTree(q.getPromptMediaUrls()),
                jsonHelper.readTree(q.getQuestionPayload()), jsonHelper.readTree(q.getAnswerKey()),
                q.getReferenceAnswer(), jsonHelper.readTree(q.getReferenceMediaUrls()),
                jsonHelper.readTree(q.getGradingRubric()), q.getSolutionExplanation());
    }
}
