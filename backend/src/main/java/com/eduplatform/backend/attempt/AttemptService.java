package com.eduplatform.backend.attempt;

import com.eduplatform.backend.classroom.ClassroomAssignment;
import com.eduplatform.backend.classroom.ClassroomAssignmentRepository;
import com.eduplatform.backend.common.config.AppProperties;
import com.eduplatform.backend.common.config.JsonHelper;
import com.eduplatform.backend.common.exception.BusinessException;
import com.eduplatform.backend.common.exception.ErrorCode;
import com.eduplatform.backend.common.security.CurrentUser;
import com.eduplatform.backend.common.security.OwnershipGuard;
import com.eduplatform.backend.exam.*;
import com.eduplatform.backend.grading.AiGradingJob;
import com.eduplatform.backend.grading.AiGradingJobRepository;
import com.eduplatform.backend.grading.AiGradingWorker;
import com.eduplatform.backend.grading.RuleBasedGrader;
import com.eduplatform.backend.storage.ObjectStorageService;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;

@Service
public class AttemptService {
    private static final Logger log = LoggerFactory.getLogger(AttemptService.class);

    private final ExamAttemptRepository attemptRepo;
    private final AttemptAnswerRepository answerRepo;
    private final ProctorEventRepository proctorRepo;
    private final ExamRepository examRepo;
    private final ExamQuestionRepository questionRepo;
    private final ClassroomAssignmentRepository assignmentRepo;
    private final AiGradingJobRepository aiJobRepo;
    private final RuleBasedGrader ruleBasedGrader;
    private final AiGradingWorker aiGradingWorker;
    private final OwnershipGuard ownershipGuard;
    private final ObjectStorageService storageService;
    private final JsonHelper jsonHelper;
    private final AppProperties properties;

    public AttemptService(ExamAttemptRepository attemptRepo, AttemptAnswerRepository answerRepo,
                          ProctorEventRepository proctorRepo, ExamRepository examRepo,
                          ExamQuestionRepository questionRepo, ClassroomAssignmentRepository assignmentRepo,
                          AiGradingJobRepository aiJobRepo, RuleBasedGrader ruleBasedGrader,
                          AiGradingWorker aiGradingWorker, OwnershipGuard ownershipGuard,
                          ObjectStorageService storageService, JsonHelper jsonHelper, AppProperties properties) {
        this.attemptRepo = attemptRepo;
        this.answerRepo = answerRepo;
        this.proctorRepo = proctorRepo;
        this.examRepo = examRepo;
        this.questionRepo = questionRepo;
        this.assignmentRepo = assignmentRepo;
        this.aiJobRepo = aiJobRepo;
        this.ruleBasedGrader = ruleBasedGrader;
        this.aiGradingWorker = aiGradingWorker;
        this.ownershipGuard = ownershipGuard;
        this.storageService = storageService;
        this.jsonHelper = jsonHelper;
        this.properties = properties;
    }

    public record StartAttemptRequest(Long examId, Long assignmentId, ExamMode preferredMode) {}
    public record SaveAnswerRequest(@NotNull Object studentAnswerPayload) {}
    public record ProctorEventRequest(@NotBlank String eventType, Integer durationMs, String clientPlatform, Object metadata) {}

    /**
     * Sanitized question view during IN_PROGRESS:
     * NEVER exposes answer_key, reference_answer, grading_rubric, or solution_explanation (AGENTS.md §3.6).
     */
    public record InProgressQuestionView(
            Long answerId, Long questionId, Long topicId, Integer orderIndex,
            QuestionType questionType, String difficulty, BigDecimal maxScore, GradingMode gradingMode,
            String promptText, JsonNode promptMediaUrls, JsonNode questionPayload,
            JsonNode studentAnswerPayload
    ) {}

    public record AttemptSessionView(
            Long attemptId, Long examId, String examTitle, Long assignmentId,
            ExamMode examMode, Integer durationMinutes, Instant serverStartedAt,
            Instant serverDeadlineAt, AttemptStatus status, int violationCount,
            BigDecimal maxScore, List<InProgressQuestionView> questions
    ) {}

    public record ResultQuestionView(
            Long answerId, Long questionId, Long topicId, Integer orderIndex,
            QuestionType questionType, BigDecimal maxScore, GradingMode gradingMode,
            String promptText, JsonNode promptMediaUrls, JsonNode questionPayload,
            JsonNode studentAnswerPayload, GradingStatus gradingStatus,
            BigDecimal awardedScore, Boolean isCorrect, String aiFeedback,
            BigDecimal aiConfidence, String teacherFeedback,
            List<String> studentMediaUrls,
            Boolean solutionVisible, JsonNode answerKey, String referenceAnswer, String solutionExplanation
    ) {}

    public record AttemptResultView(
            Long attemptId, Long examId, String examTitle, Long assignmentId,
            ExamMode examMode, AttemptStatus status, Instant serverStartedAt,
            Instant submittedAt, BigDecimal autoScore, BigDecimal manualOrAiScore,
            BigDecimal totalScore, BigDecimal maxScore, int violationCount,
            List<ResultQuestionView> questions
    ) {}

    public record AttemptSummaryView(
            Long attemptId, Long examId, String examTitle, Long assignmentId,
            ExamMode examMode, AttemptStatus status, BigDecimal totalScore,
            BigDecimal maxScore, int violationCount, Instant serverStartedAt, Instant submittedAt
    ) {}

    @Transactional
    public AttemptSessionView startAttempt(CurrentUser student, StartAttemptRequest req) {
        Exam exam;
        ClassroomAssignment assignment = null;
        ExamMode mode;
        Integer durationMinutes;
        Instant now = Instant.now();

        if (req.assignmentId() != null) {
            assignment = assignmentRepo.findById(req.assignmentId())
                    .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Không tìm thấy bài giao."));
            ownershipGuard.requireEnrolledOrTeacher(assignment.getClassroomId(), student);
            if ((assignment.getOpenAt() != null && now.isBefore(assignment.getOpenAt()))
                    || (assignment.getDueAt() != null && now.isAfter(assignment.getDueAt()))) {
                throw new BusinessException(ErrorCode.ASSIGNMENT_NOT_OPEN);
            }
            // Resume existing non-expired IN_PROGRESS attempt instead of consuming another attempt
            Optional<ExamAttempt> existingOpt = attemptRepo.findFirstByStudentIdAndAssignmentIdAndStatus(
                    student.id(), assignment.getId(), AttemptStatus.IN_PROGRESS);
            if (existingOpt.isPresent()) {
                ExamAttempt existing = existingOpt.get();
                if (!isPastDeadline(existing)) {
                    return buildSessionView(existing);
                }
                finalizeAttempt(existing, AttemptStatus.AUTO_SUBMITTED);
            }
            if (assignment.getMaxAttempts() != null && assignment.getMaxAttempts() > 0) {
                long used = attemptRepo.countByStudentIdAndAssignmentId(student.id(), assignment.getId());
                if (used >= assignment.getMaxAttempts()) {
                    throw new BusinessException(ErrorCode.MAX_ATTEMPTS_REACHED);
                }
            }
            exam = examRepo.findById(assignment.getExamId()).orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
            mode = assignment.getExamMode();
            durationMinutes = assignment.getDurationMinutes();
        } else {
            if (req.examId() == null) {
                throw new BusinessException(ErrorCode.VALIDATION_ERROR, "Cần truyền examId hoặc assignmentId.");
            }
            exam = examRepo.findById(req.examId()).orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
            if (exam.getBankType() != BankType.PUBLIC_BANK || exam.getStatus() != ExamStatus.PUBLISHED) {
                throw new BusinessException(ErrorCode.FORBIDDEN, "Học sinh chỉ có thể tự luyện đề Kho chung đã được duyệt.");
            }
            mode = req.preferredMode() != null ? req.preferredMode() : ExamMode.OPEN;
            durationMinutes = (mode == ExamMode.CLOSED) ? exam.getDefaultDurationMinutes() : null;
        }

        if (mode == ExamMode.CLOSED && (durationMinutes == null || durationMinutes <= 0)) {
            durationMinutes = exam.getDefaultDurationMinutes() > 0 ? exam.getDefaultDurationMinutes() : 45;
        }

        List<ExamQuestion> questions = questionRepo.findByExamIdOrderByOrderIndexAsc(exam.getId());
        BigDecimal totalMax = questions.stream().map(ExamQuestion::getMaxScore).reduce(BigDecimal.ZERO, BigDecimal::add);

        ExamAttempt attempt = new ExamAttempt();
        attempt.setStudentId(student.id());
        attempt.setExamId(exam.getId());
        attempt.setAssignmentId(assignment != null ? assignment.getId() : null);
        attempt.setExamVersionSnapshot(exam.getVersionNo());
        attempt.setExamMode(mode);
        attempt.setDurationMinutes(durationMinutes);
        attempt.setServerStartedAt(now);
        attempt.setServerDeadlineAt(mode == ExamMode.CLOSED ? now.plus(durationMinutes, ChronoUnit.MINUTES) : null);
        attempt.setStatus(AttemptStatus.IN_PROGRESS);
        attempt.setMaxScore(totalMax);
        attempt = attemptRepo.save(attempt);

        List<InProgressQuestionView> viewQuestions = new ArrayList<>();
        for (ExamQuestion q : questions) {
            // Immutable snapshot (AGENTS.md §3.6)
            Map<String, Object> snapshot = new LinkedHashMap<>();
            snapshot.put("questionId", q.getId());
            snapshot.put("topicId", q.getTopicId());
            snapshot.put("questionType", q.getQuestionType().name());
            snapshot.put("difficulty", q.getDifficulty());
            snapshot.put("maxScore", q.getMaxScore());
            snapshot.put("gradingMode", q.getGradingMode().name());
            snapshot.put("promptText", q.getPromptText());
            snapshot.put("promptMediaUrls", jsonHelper.readTree(q.getPromptMediaUrls()));
            snapshot.put("questionPayload", jsonHelper.readTree(q.getQuestionPayload()));
            snapshot.put("answerKey", jsonHelper.readTree(q.getAnswerKey()));
            snapshot.put("referenceAnswer", q.getReferenceAnswer());
            snapshot.put("gradingRubric", jsonHelper.readTree(q.getGradingRubric()));
            snapshot.put("solutionExplanation", q.getSolutionExplanation());

            AttemptAnswer aa = new AttemptAnswer();
            aa.setAttemptId(attempt.getId());
            aa.setQuestionId(q.getId());
            aa.setTopicId(q.getTopicId());
            aa.setOrderIndex(q.getOrderIndex());
            aa.setQuestionSnapshot(jsonHelper.toJson(snapshot));
            aa.setGradingStatus(GradingStatus.PENDING);
            aa = answerRepo.save(aa);

            viewQuestions.add(new InProgressQuestionView(
                    aa.getId(), q.getId(), q.getTopicId(), q.getOrderIndex(),
                    q.getQuestionType(), q.getDifficulty(), q.getMaxScore(), q.getGradingMode(),
                    q.getPromptText(), jsonHelper.readTree(q.getPromptMediaUrls()),
                    jsonHelper.readTree(q.getQuestionPayload()), null
            ));
        }

        return new AttemptSessionView(attempt.getId(), exam.getId(), exam.getTitle(),
                attempt.getAssignmentId(), attempt.getExamMode(), attempt.getDurationMinutes(),
                attempt.getServerStartedAt(), attempt.getServerDeadlineAt(), attempt.getStatus(),
                attempt.getViolationCount(), attempt.getMaxScore(), viewQuestions);
    }

    @Transactional
    public AttemptSessionView getSession(Long attemptId, CurrentUser student) {
        ExamAttempt attempt = requireOwnedAttempt(attemptId, student);
        if (attempt.getStatus() != AttemptStatus.IN_PROGRESS) {
            throw new BusinessException(ErrorCode.EXAM_ATTEMPT_ALREADY_SUBMITTED);
        }
        if (isPastDeadline(attempt)) {
            finalizeAttempt(attempt, AttemptStatus.AUTO_SUBMITTED);
            throw new BusinessException(ErrorCode.EXAM_ATTEMPT_EXPIRED);
        }
        return buildSessionView(attempt);
    }

    private AttemptSessionView buildSessionView(ExamAttempt attempt) {
        Exam exam = examRepo.findById(attempt.getExamId()).orElse(null);
        List<InProgressQuestionView> qs = answerRepo.findByAttemptIdOrderByOrderIndexAsc(attempt.getId()).stream().map(aa -> {
            JsonNode snap = jsonHelper.readTree(aa.getQuestionSnapshot());
            // NEVER leak answerKey, referenceAnswer, gradingRubric, solutionExplanation
            return new InProgressQuestionView(
                    aa.getId(), aa.getQuestionId(), aa.getTopicId(), aa.getOrderIndex(),
                    QuestionType.valueOf(snap.path("questionType").asText("SINGLE_CHOICE")),
                    snap.path("difficulty").asText("EASY"),
                    snap.path("maxScore").decimalValue(),
                    GradingMode.valueOf(snap.path("gradingMode").asText("AUTO_RULE")),
                    snap.path("promptText").asText(""),
                    resolvePromptMedia(snap.get("promptMediaUrls")),
                    snap.get("questionPayload"),
                    jsonHelper.readTree(aa.getStudentAnswerPayload())
            );
        }).toList();
        return new AttemptSessionView(attempt.getId(), attempt.getExamId(),
                exam != null ? exam.getTitle() : "", attempt.getAssignmentId(),
                attempt.getExamMode(), attempt.getDurationMinutes(),
                attempt.getServerStartedAt(), attempt.getServerDeadlineAt(), attempt.getStatus(),
                attempt.getViolationCount(), attempt.getMaxScore(), qs);
    }

    private JsonNode resolvePromptMedia(JsonNode raw) {
        if (raw == null || !raw.isArray()) return raw;
        List<String> urls = new ArrayList<>();
        for (JsonNode n : raw) {
            String key = n.asText("");
            if (!key.isBlank()) {
                urls.add(key.startsWith("http") ? key : storageService.getPublicUrl(key));
            }
        }
        return jsonHelper.getObjectMapper().valueToTree(urls);
    }

    private List<String> extractStudentMediaUrls(JsonNode stuPayload) {
        if (stuPayload == null || stuPayload.isNull()) return List.of();
        List<String> urls = new ArrayList<>();
        String canvas = stuPayload.path("canvasImageKey").asText("");
        if (!canvas.isBlank()) urls.add(storageService.getPublicUrl(canvas));
        if (stuPayload.has("uploadedImageKeys") && stuPayload.get("uploadedImageKeys").isArray()) {
            for (JsonNode n : stuPayload.get("uploadedImageKeys")) {
                String k = n.asText("");
                if (!k.isBlank()) urls.add(storageService.getPublicUrl(k));
            }
        }
        return urls;
    }

    @Transactional(noRollbackFor = BusinessException.class)
    public void saveAnswer(Long attemptId, Long questionId, CurrentUser student, Object studentAnswerPayload) {
        ExamAttempt attempt = requireOwnedAttempt(attemptId, student);
        if (attempt.getStatus() != AttemptStatus.IN_PROGRESS) {
            throw new BusinessException(ErrorCode.EXAM_ATTEMPT_ALREADY_SUBMITTED);
        }
        if (isPastDeadline(attempt)) {
            finalizeAttempt(attempt, AttemptStatus.AUTO_SUBMITTED);
            throw new BusinessException(ErrorCode.EXAM_ATTEMPT_EXPIRED);
        }
        AttemptAnswer aa = answerRepo.findByAttemptIdAndQuestionId(attemptId, questionId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Không tìm thấy câu hỏi trong phiên làm bài."));
        aa.setStudentAnswerPayload(jsonHelper.toJson(studentAnswerPayload));
        answerRepo.save(aa);
    }

    @Transactional
    public Map<String, Object> recordProctorEvent(Long attemptId, CurrentUser student, ProctorEventRequest req) {
        ExamAttempt attempt = requireOwnedAttempt(attemptId, student);
        // OPEN mode disables proctoring completely (AGENTS.md §3.5)
        if (attempt.getExamMode() != ExamMode.CLOSED) {
            return Map.of("recorded", false, "reason", "OPEN mode does not record proctor events");
        }
        if (attempt.getStatus() != AttemptStatus.IN_PROGRESS) {
            return Map.of("recorded", false, "reason", "Attempt is no longer IN_PROGRESS");
        }
        ProctorEvent ev = new ProctorEvent();
        ev.setAttemptId(attemptId);
        ev.setEventType(req.eventType());
        ev.setOccurredAt(Instant.now());
        ev.setDurationMs(req.durationMs());
        ev.setClientPlatform(req.clientPlatform() != null ? req.clientPlatform() : "WEB");
        ev.setMetadata(jsonHelper.toJson(req.metadata()));
        proctorRepo.save(ev);

        attempt.setViolationCount(attempt.getViolationCount() + 1);
        attemptRepo.save(attempt);
        return Map.of("recorded", true, "violationCount", attempt.getViolationCount());
    }

    @Transactional
    public AttemptResultView submitAttempt(Long attemptId, CurrentUser student) {
        ExamAttempt attempt = requireOwnedAttempt(attemptId, student);
        if (attempt.getStatus() != AttemptStatus.IN_PROGRESS) {
            return buildResultView(attempt, student);
        }
        AttemptStatus status = isPastDeadline(attempt) ? AttemptStatus.AUTO_SUBMITTED : AttemptStatus.SUBMITTED;
        finalizeAttempt(attempt, status);
        return buildResultView(attempt, student);
    }

    @Scheduled(fixedDelayString = "${app.exam.auto-submit-poll-ms:15000}")
    @Transactional
    public void autoSubmitExpiredAttempts() {
        int grace = properties.exam() != null ? properties.exam().submitGraceSeconds() : 15;
        Instant cutoff = Instant.now().minusSeconds(grace);
        List<ExamAttempt> expired = attemptRepo.findByStatusAndServerDeadlineAtBefore(AttemptStatus.IN_PROGRESS, cutoff);
        for (ExamAttempt attempt : expired) {
            log.info("Auto-submitting expired CLOSED attempt {}", attempt.getId());
            finalizeAttempt(attempt, AttemptStatus.AUTO_SUBMITTED);
        }
    }

    @Transactional(readOnly = true)
    public AttemptResultView getResult(Long attemptId, CurrentUser user) {
        ExamAttempt attempt = attemptRepo.findById(attemptId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
        if (user.isStudent() && !attempt.getStudentId().equals(user.id())) {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }
        if (user.isTeacher() && attempt.getAssignmentId() != null) {
            ClassroomAssignment a = assignmentRepo.findById(attempt.getAssignmentId()).orElse(null);
            if (a != null) ownershipGuard.requireTeachingClassroom(a.getClassroomId(), user);
        }
        if (attempt.getStatus() == AttemptStatus.IN_PROGRESS) {
            throw new BusinessException(ErrorCode.INVALID_STATE_TRANSITION, "Bài làm chưa được nộp.");
        }
        return buildResultView(attempt, user);
    }

    @Transactional(readOnly = true)
    public List<AttemptSummaryView> listMyAttempts(CurrentUser student) {
        List<ExamAttempt> list = attemptRepo.findByStudentIdOrderByServerStartedAtDesc(student.id());
        Map<Long, String> titles = new HashMap<>();
        examRepo.findAllById(list.stream().map(ExamAttempt::getExamId).distinct().toList())
                .forEach(e -> titles.put(e.getId(), e.getTitle()));
        return list.stream().map(a -> new AttemptSummaryView(
                a.getId(), a.getExamId(), titles.getOrDefault(a.getExamId(), ""), a.getAssignmentId(),
                a.getExamMode(), a.getStatus(), a.getTotalScore(), a.getMaxScore(),
                a.getViolationCount(), a.getServerStartedAt(), a.getSubmittedAt()
        )).toList();
    }

    private void finalizeAttempt(ExamAttempt attempt, AttemptStatus submitStatus) {
        attempt.setStatus(submitStatus);
        attempt.setSubmittedAt(Instant.now());
        attemptRepo.save(attempt);

        List<AttemptAnswer> answers = answerRepo.findByAttemptIdOrderByOrderIndexAsc(attempt.getId());
        for (AttemptAnswer aa : answers) {
            JsonNode snap = jsonHelper.readTree(aa.getQuestionSnapshot());
            QuestionType qType = QuestionType.valueOf(snap.path("questionType").asText("SINGLE_CHOICE"));
            GradingMode gMode = GradingMode.valueOf(snap.path("gradingMode").asText("AUTO_RULE"));
            BigDecimal maxScore = snap.path("maxScore").decimalValue();
            if (maxScore.compareTo(BigDecimal.ZERO) <= 0) maxScore = BigDecimal.ONE;

            if (gMode == GradingMode.AUTO_RULE) {
                RuleBasedGrader.RuleGradeResult res = ruleBasedGrader.grade(
                        qType, snap.get("answerKey"), jsonHelper.readTree(aa.getStudentAnswerPayload()), maxScore);
                aa.setAwardedScore(res.awardedScore());
                aa.setIsCorrect(res.correct());
                aa.setAiFeedback(res.feedback());
                aa.setGradingStatus(GradingStatus.AUTO_GRADED);
                aa.setGradedAt(Instant.now());
                answerRepo.save(aa);
            } else if (gMode == GradingMode.AI_ASSISTED) {
                aa.setGradingStatus(GradingStatus.AI_QUEUED);
                answerRepo.save(aa);
                if (aiJobRepo.findByAttemptAnswerId(aa.getId()).isEmpty()) {
                    AiGradingJob job = new AiGradingJob();
                    job.setAttemptAnswerId(aa.getId());
                    job.setStatus("PENDING");
                    job.setNextRetryAt(Instant.now());
                    aiJobRepo.save(job);
                }
            } else {
                aa.setGradingStatus(GradingStatus.PENDING_MANUAL_REVIEW);
                answerRepo.save(aa);
            }
        }
        aiGradingWorker.recalculateAttemptTotalsAndMastery(attempt.getId());
    }

    private AttemptResultView buildResultView(ExamAttempt attempt, CurrentUser viewer) {
        Exam exam = examRepo.findById(attempt.getExamId()).orElse(null);
        boolean showSolution = true;
        if (viewer.isStudent() && attempt.getAssignmentId() != null) {
            ClassroomAssignment a = assignmentRepo.findById(attempt.getAssignmentId()).orElse(null);
            if (a != null && "AFTER_DUE_DATE".equals(a.getSolutionReleasePolicy())
                    && a.getDueAt() != null && Instant.now().isBefore(a.getDueAt())) {
                showSolution = false;
            }
        }
        final boolean reveal = showSolution;
        List<ResultQuestionView> qs = answerRepo.findByAttemptIdOrderByOrderIndexAsc(attempt.getId()).stream().map(aa -> {
            JsonNode snap = jsonHelper.readTree(aa.getQuestionSnapshot());
            BigDecimal maxScore = snap.path("maxScore").decimalValue();
            return new ResultQuestionView(
                    aa.getId(), aa.getQuestionId(), aa.getTopicId(), aa.getOrderIndex(),
                    QuestionType.valueOf(snap.path("questionType").asText("SINGLE_CHOICE")),
                    maxScore,
                    GradingMode.valueOf(snap.path("gradingMode").asText("AUTO_RULE")),
                    snap.path("promptText").asText(""),
                    snap.get("promptMediaUrls"),
                    snap.get("questionPayload"),
                    jsonHelper.readTree(aa.getStudentAnswerPayload()),
                    aa.getGradingStatus(),
                    aa.getAwardedScore(), aa.getIsCorrect(),
                    aa.getAiFeedback(), aa.getAiConfidence(), aa.getTeacherFeedback(),
                    extractStudentMediaUrls(jsonHelper.readTree(aa.getStudentAnswerPayload())),
                    reveal,
                    reveal ? snap.get("answerKey") : null,
                    reveal ? snap.path("referenceAnswer").asText(null) : null,
                    reveal ? snap.path("solutionExplanation").asText(null) : null
            );
        }).toList();

        return new AttemptResultView(attempt.getId(), attempt.getExamId(),
                exam != null ? exam.getTitle() : "", attempt.getAssignmentId(),
                attempt.getExamMode(), attempt.getStatus(), attempt.getServerStartedAt(),
                attempt.getSubmittedAt(), attempt.getAutoScore(), attempt.getManualOrAiScore(),
                attempt.getTotalScore(), attempt.getMaxScore(), attempt.getViolationCount(), qs);
    }

    private ExamAttempt requireOwnedAttempt(Long attemptId, CurrentUser student) {
        ExamAttempt a = attemptRepo.findById(attemptId).orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
        if (!a.getStudentId().equals(student.id())) {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }
        return a;
    }

    private boolean isPastDeadline(ExamAttempt attempt) {
        if (attempt.getExamMode() != ExamMode.CLOSED || attempt.getServerDeadlineAt() == null) return false;
        int grace = properties.exam() != null ? properties.exam().submitGraceSeconds() : 15;
        return Instant.now().isAfter(attempt.getServerDeadlineAt().plusSeconds(grace));
    }
}
