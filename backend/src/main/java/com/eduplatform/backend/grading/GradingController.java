package com.eduplatform.backend.grading;

import com.eduplatform.backend.attempt.*;
import com.eduplatform.backend.auth.User;
import com.eduplatform.backend.auth.UserRepository;
import com.eduplatform.backend.classroom.ClassroomAssignment;
import com.eduplatform.backend.classroom.ClassroomAssignmentRepository;
import com.eduplatform.backend.common.config.JsonHelper;
import com.eduplatform.backend.common.exception.BusinessException;
import com.eduplatform.backend.common.exception.ErrorCode;
import com.eduplatform.backend.common.security.CurrentUser;
import com.eduplatform.backend.common.security.OwnershipGuard;
import com.eduplatform.backend.common.web.ApiResponse;
import com.eduplatform.backend.storage.ObjectStorageService;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.*;

@RestController
@RequestMapping("/api/v1")
public class GradingController {
    private final ClassroomAssignmentRepository assignmentRepo;
    private final ExamAttemptRepository attemptRepo;
    private final AttemptAnswerRepository answerRepo;
    private final ProctorEventRepository proctorRepo;
    private final UserRepository userRepo;
    private final OwnershipGuard ownershipGuard;
    private final AiGradingWorker aiWorker;
    private final AiGradingJobRepository aiJobRepo;
    private final AiQuotaConfigRepository quotaRepo;
    private final ObjectStorageService storageService;
    private final JsonHelper jsonHelper;

    public GradingController(ClassroomAssignmentRepository assignmentRepo, ExamAttemptRepository attemptRepo,
                             AttemptAnswerRepository answerRepo, ProctorEventRepository proctorRepo,
                             UserRepository userRepo, OwnershipGuard ownershipGuard,
                             AiGradingWorker aiWorker, AiGradingJobRepository aiJobRepo,
                             AiQuotaConfigRepository quotaRepo,
                             ObjectStorageService storageService, JsonHelper jsonHelper) {
        this.assignmentRepo = assignmentRepo;
        this.attemptRepo = attemptRepo;
        this.answerRepo = answerRepo;
        this.proctorRepo = proctorRepo;
        this.userRepo = userRepo;
        this.ownershipGuard = ownershipGuard;
        this.aiWorker = aiWorker;
        this.aiJobRepo = aiJobRepo;
        this.quotaRepo = quotaRepo;
        this.storageService = storageService;
        this.jsonHelper = jsonHelper;
    }

    public record SubmissionRowView(Long attemptId, Long studentId, String studentName, AttemptStatus status,
                                    BigDecimal autoScore, BigDecimal manualOrAiScore, BigDecimal totalScore,
                                    BigDecimal maxScore, int violationCount, long pendingManualCount, Instant submittedAt) {}
    public record ProctorLogView(Long id, String eventType, Instant occurredAt, Integer durationMs, String clientPlatform) {}
    public record TeacherGradeAnswerRequest(@NotNull BigDecimal awardedScore, String teacherFeedback) {}
    public record GradingAnswerView(Long answerId, Long questionId, Integer orderIndex, String questionType,
                                    String gradingMode, BigDecimal maxScore, String promptText,
                                    String referenceAnswer, JsonNode studentAnswerPayload,
                                    List<String> studentMediaUrls,
                                    GradingStatus gradingStatus, BigDecimal awardedScore,
                                    String aiFeedback, BigDecimal aiConfidence, String teacherFeedback) {}
    public record GradingDetailView(Long attemptId, String studentName, AttemptStatus status,
                                    BigDecimal totalScore, BigDecimal maxScore, int violationCount,
                                    List<ProctorLogView> proctorLogs, List<GradingAnswerView> answers) {}
    public record UpdateQuotaRequest(@NotNull Integer dailyLimit, @NotNull Integer monthlyLimit) {}
    public record AiJobItemView(Long id, Long attemptAnswerId, String status, int retryCount,
                                String providerName, int tokensUsed, String errorMessage,
                                Instant createdAt, Instant updatedAt) {}
    public record AiJobsMonitorView(long pendingCount, long succeededCount, long fallbackCount,
                                    long failedCount, long totalTokensUsed, List<AiJobItemView> jobs) {}

    @GetMapping("/assignments/{assignmentId}/submissions")
    @PreAuthorize("hasAnyRole('TEACHER','ADMIN')")
    @Transactional(readOnly = true)
    public ApiResponse<List<SubmissionRowView>> listSubmissions(@PathVariable Long assignmentId,
                                                                @AuthenticationPrincipal CurrentUser user) {
        ClassroomAssignment a = assignmentRepo.findById(assignmentId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
        ownershipGuard.requireTeachingClassroom(a.getClassroomId(), user);

        List<ExamAttempt> attempts = attemptRepo.findByAssignmentIdOrderBySubmittedAtDesc(assignmentId);
        Map<Long, String> names = new HashMap<>();
        userRepo.findAllById(attempts.stream().map(ExamAttempt::getStudentId).distinct().toList())
                .forEach(u -> names.put(u.getId(), u.getFullName()));

        List<SubmissionRowView> rows = attempts.stream().map(at -> {
            long pending = answerRepo.findByAttemptIdOrderByOrderIndexAsc(at.getId()).stream()
                    .filter(aa -> aa.getGradingStatus() == GradingStatus.PENDING_MANUAL_REVIEW
                            || aa.getGradingStatus() == GradingStatus.AI_QUEUED).count();
            return new SubmissionRowView(at.getId(), at.getStudentId(), names.getOrDefault(at.getStudentId(), ""),
                    at.getStatus(), at.getAutoScore(), at.getManualOrAiScore(), at.getTotalScore(),
                    at.getMaxScore(), at.getViolationCount(), pending, at.getSubmittedAt());
        }).toList();
        return ApiResponse.ok(rows);
    }

    @GetMapping("/attempts/{attemptId}/grading-detail")
    @PreAuthorize("hasAnyRole('TEACHER','ADMIN')")
    @Transactional(readOnly = true)
    public ApiResponse<GradingDetailView> getGradingDetail(@PathVariable Long attemptId,
                                                           @AuthenticationPrincipal CurrentUser user) {
        ExamAttempt at = attemptRepo.findById(attemptId).orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
        if (at.getAssignmentId() != null) {
            ClassroomAssignment a = assignmentRepo.findById(at.getAssignmentId()).orElse(null);
            if (a != null) ownershipGuard.requireTeachingClassroom(a.getClassroomId(), user);
        } else if (!user.isAdmin()) {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }
        String studentName = userRepo.findById(at.getStudentId()).map(User::getFullName).orElse("");
        List<ProctorLogView> logs = proctorRepo.findByAttemptIdOrderByOccurredAtAsc(attemptId).stream()
                .map(p -> new ProctorLogView(p.getId(), p.getEventType(), p.getOccurredAt(), p.getDurationMs(), p.getClientPlatform()))
                .toList();
        List<GradingAnswerView> answers = answerRepo.findByAttemptIdOrderByOrderIndexAsc(attemptId).stream().map(aa -> {
            JsonNode snap = jsonHelper.readTree(aa.getQuestionSnapshot());
            JsonNode stuPayload = jsonHelper.readTree(aa.getStudentAnswerPayload());
            return new GradingAnswerView(aa.getId(), aa.getQuestionId(), aa.getOrderIndex(),
                    snap.path("questionType").asText(""), snap.path("gradingMode").asText(""),
                    snap.path("maxScore").decimalValue(), snap.path("promptText").asText(""),
                    snap.path("referenceAnswer").asText(null),
                    stuPayload,
                    resolveStudentMediaUrls(stuPayload),
                    aa.getGradingStatus(), aa.getAwardedScore(),
                    aa.getAiFeedback(), aa.getAiConfidence(), aa.getTeacherFeedback());
        }).toList();
        return ApiResponse.ok(new GradingDetailView(at.getId(), studentName, at.getStatus(),
                at.getTotalScore(), at.getMaxScore(), at.getViolationCount(), logs, answers));
    }

    /**
     * Teacher manual grading or overriding an AI score -> marks TEACHER_OVERRIDDEN when AI already graded (AGENTS.md §3.4).
     */
    @PutMapping("/attempt-answers/{answerId}/grade")
    @PreAuthorize("hasAnyRole('TEACHER','ADMIN')")
    @Transactional
    public ApiResponse<GradingAnswerView> gradeAnswer(@PathVariable Long answerId,
                                                      @AuthenticationPrincipal CurrentUser user,
                                                      @Valid @RequestBody TeacherGradeAnswerRequest req) {
        AttemptAnswer aa = answerRepo.findById(answerId).orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
        ExamAttempt at = attemptRepo.findById(aa.getAttemptId()).orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
        if (at.getAssignmentId() != null) {
            ClassroomAssignment a = assignmentRepo.findById(at.getAssignmentId()).orElse(null);
            if (a != null) ownershipGuard.requireTeachingClassroom(a.getClassroomId(), user);
        } else if (!user.isAdmin()) {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }

        JsonNode snap = jsonHelper.readTree(aa.getQuestionSnapshot());
        BigDecimal maxScore = snap.path("maxScore").decimalValue();
        if (maxScore.compareTo(BigDecimal.ZERO) <= 0) maxScore = BigDecimal.ONE;
        BigDecimal clamped = req.awardedScore().max(BigDecimal.ZERO).min(maxScore).setScale(2, RoundingMode.HALF_UP);

        boolean wasAiGraded = aa.getGradingStatus() == GradingStatus.AI_GRADED || aa.getAiConfidence() != null;
        aa.setAwardedScore(clamped);
        aa.setIsCorrect(clamped.compareTo(maxScore.multiply(BigDecimal.valueOf(0.8))) >= 0);
        aa.setTeacherFeedback(req.teacherFeedback());
        aa.setGradingStatus(wasAiGraded ? GradingStatus.TEACHER_OVERRIDDEN : GradingStatus.TEACHER_GRADED);
        aa.setGradedBy(user.id());
        aa.setGradedAt(Instant.now());
        answerRepo.save(aa);

        aiWorker.recalculateAttemptTotalsAndMastery(at.getId());

        JsonNode stuPayload = jsonHelper.readTree(aa.getStudentAnswerPayload());
        return ApiResponse.ok(new GradingAnswerView(aa.getId(), aa.getQuestionId(), aa.getOrderIndex(),
                snap.path("questionType").asText(""), snap.path("gradingMode").asText(""),
                maxScore, snap.path("promptText").asText(""), snap.path("referenceAnswer").asText(null),
                stuPayload, resolveStudentMediaUrls(stuPayload), aa.getGradingStatus(), aa.getAwardedScore(),
                aa.getAiFeedback(), aa.getAiConfidence(), aa.getTeacherFeedback()));
    }

    private List<String> resolveStudentMediaUrls(JsonNode stuPayload) {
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

    @GetMapping("/admin/ai-quota")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<AiQuotaConfig> getQuota() {
        AiQuotaConfig q = aiWorker.getOrCreateSystemQuota();
        aiWorker.resetQuotaIfNeeded(q);
        return ApiResponse.ok(q);
    }

    @PutMapping("/admin/ai-quota")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<AiQuotaConfig> updateQuota(@Valid @RequestBody UpdateQuotaRequest req) {
        AiQuotaConfig q = aiWorker.getOrCreateSystemQuota();
        q.setDailyLimit(Math.max(0, req.dailyLimit()));
        q.setMonthlyLimit(Math.max(0, req.monthlyLimit()));
        return ApiResponse.ok(quotaRepo.save(q));
    }

    @GetMapping("/assignments/{assignmentId}/export-csv")
    @PreAuthorize("hasAnyRole('TEACHER','ADMIN')")
    @Transactional(readOnly = true)
    public ResponseEntity<byte[]> exportSubmissionsCsv(@PathVariable Long assignmentId,
                                                       @AuthenticationPrincipal CurrentUser user) {
        ClassroomAssignment a = assignmentRepo.findById(assignmentId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
        ownershipGuard.requireTeachingClassroom(a.getClassroomId(), user);

        List<ExamAttempt> attempts = attemptRepo.findByAssignmentIdOrderBySubmittedAtDesc(assignmentId);
        Map<Long, User> userMap = new HashMap<>();
        userRepo.findAllById(attempts.stream().map(ExamAttempt::getStudentId).distinct().toList())
                .forEach(u -> userMap.put(u.getId(), u));

        StringBuilder sb = new StringBuilder("\uFEFF");
        sb.append("STT,Username,HoTen,TrangThai,DiemTuCham,DiemAiGv,TongDiem,DiemToiDa,SoLanRoiTab,ThoiDiemNop\n");
        int idx = 1;
        for (ExamAttempt at : attempts) {
            User u = userMap.get(at.getStudentId());
            String username = u != null ? csvEscape(u.getUsername()) : "";
            String fullName = u != null ? csvEscape(u.getFullName()) : "";
            sb.append(idx++).append(',')
              .append(username).append(',')
              .append(fullName).append(',')
              .append(at.getStatus()).append(',')
              .append(at.getAutoScore()).append(',')
              .append(at.getManualOrAiScore()).append(',')
              .append(at.getTotalScore()).append(',')
              .append(at.getMaxScore()).append(',')
              .append(at.getViolationCount()).append(',')
              .append(at.getSubmittedAt() != null ? at.getSubmittedAt().toString() : "")
              .append('\n');
        }
        byte[] bytes = sb.toString().getBytes(StandardCharsets.UTF_8);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"bang-diem-" + assignmentId + ".csv\"")
                .contentType(MediaType.parseMediaType("text/csv; charset=UTF-8"))
                .body(bytes);
    }

    @GetMapping("/admin/ai-jobs")
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional(readOnly = true)
    public ApiResponse<AiJobsMonitorView> listAiJobs() {
        List<AiGradingJob> jobs = aiJobRepo.findTop50ByOrderByCreatedAtDesc();
        long totalTokens = jobs.stream().mapToLong(AiGradingJob::getTokensUsed).sum();
        List<AiJobItemView> items = jobs.stream().map(j -> new AiJobItemView(
                j.getId(), j.getAttemptAnswerId(), j.getStatus(), j.getRetryCount(),
                j.getProviderName(), j.getTokensUsed(), j.getErrorMessage(),
                j.getCreatedAt(), j.getUpdatedAt()
        )).toList();
        return ApiResponse.ok(new AiJobsMonitorView(
                aiJobRepo.countByStatus("PENDING"),
                aiJobRepo.countByStatus("SUCCEEDED"),
                aiJobRepo.countByStatus("FALLBACK_MANUAL"),
                aiJobRepo.countByStatus("FAILED"),
                totalTokens,
                items
        ));
    }

    @PostMapping("/admin/ai-jobs/{jobId}/retry")
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public ApiResponse<AiJobItemView> retryAiJob(@PathVariable Long jobId) {
        AiGradingJob job = aiJobRepo.findById(jobId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
        job.setStatus("PENDING");
        job.setRetryCount(0);
        job.setNextRetryAt(Instant.now());
        job.setErrorMessage(null);
        job = aiJobRepo.save(job);
        aiWorker.processSingleJob(job.getId());
        job = aiJobRepo.findById(jobId).orElse(job);
        return ApiResponse.ok(new AiJobItemView(
                job.getId(), job.getAttemptAnswerId(), job.getStatus(), job.getRetryCount(),
                job.getProviderName(), job.getTokensUsed(), job.getErrorMessage(),
                job.getCreatedAt(), job.getUpdatedAt()
        ));
    }

    private String csvEscape(String value) {
        if (value == null) return "";
        String escaped = value.replace("\"", "\"\"");
        if (escaped.contains(",") || escaped.contains("\"") || escaped.contains("\n")) {
            return "\"" + escaped + "\"";
        }
        return escaped;
    }
}
