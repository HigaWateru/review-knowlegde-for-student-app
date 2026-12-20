package com.eduplatform.backend.grading;

import com.eduplatform.backend.analytics.TopicMasteryService;
import com.eduplatform.backend.attempt.*;
import com.eduplatform.backend.common.config.AppProperties;
import com.eduplatform.backend.common.config.JsonHelper;
import com.eduplatform.backend.storage.ObjectStorageService;
import com.fasterxml.jackson.databind.JsonNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Asynchronous AI grading worker with quota enforcement, retry backoff,
 * score clamping, and safe fallback to PENDING_MANUAL_REVIEW (AGENTS.md §3.4, SPEC §6.2).
 */
@Service
public class AiGradingWorker {
    private static final Logger log = LoggerFactory.getLogger(AiGradingWorker.class);

    private final AiGradingJobRepository jobRepo;
    private final AiQuotaConfigRepository quotaRepo;
    private final AttemptAnswerRepository answerRepo;
    private final ExamAttemptRepository attemptRepo;
    private final AiGradingGateway gateway;
    private final ObjectStorageService storageService;
    private final TopicMasteryService topicMasteryService;
    private final JsonHelper jsonHelper;
    private final AppProperties properties;

    public AiGradingWorker(AiGradingJobRepository jobRepo, AiQuotaConfigRepository quotaRepo,
                           AttemptAnswerRepository answerRepo, ExamAttemptRepository attemptRepo,
                           AiGradingGateway gateway, ObjectStorageService storageService,
                           TopicMasteryService topicMasteryService, JsonHelper jsonHelper,
                           AppProperties properties) {
        this.jobRepo = jobRepo;
        this.quotaRepo = quotaRepo;
        this.answerRepo = answerRepo;
        this.attemptRepo = attemptRepo;
        this.gateway = gateway;
        this.storageService = storageService;
        this.topicMasteryService = topicMasteryService;
        this.jsonHelper = jsonHelper;
        this.properties = properties;
    }

    @Scheduled(fixedDelayString = "${app.ai.worker-poll-ms:3000}")
    public void pollAndProcess() {
        List<AiGradingJob> jobs = jobRepo.findTop20ByStatusAndNextRetryAtLessThanEqualOrderByCreatedAtAsc("PENDING", Instant.now());
        for (AiGradingJob job : jobs) {
            try {
                processSingleJob(job.getId());
            } catch (Exception ex) {
                log.warn("Error processing AI job {}: {}", job.getId(), ex.getMessage());
            }
        }
    }

    @Transactional
    public void processSingleJob(Long jobId) {
        AiGradingJob job = jobRepo.findById(jobId).orElse(null);
        if (job == null || !"PENDING".equals(job.getStatus())) return;

        AttemptAnswer answer = answerRepo.findById(job.getAttemptAnswerId()).orElse(null);
        if (answer == null) {
            job.setStatus("FAILED");
            job.setErrorMessage("AttemptAnswer not found");
            jobRepo.save(job);
            return;
        }
        // Teacher already graded or overrode before AI finished
        if (answer.getGradingStatus() == GradingStatus.TEACHER_GRADED
                || answer.getGradingStatus() == GradingStatus.TEACHER_OVERRIDDEN) {
            job.setStatus("SUCCEEDED");
            jobRepo.save(job);
            return;
        }

        // Check system AI quota
        AiQuotaConfig quota = getOrCreateSystemQuota();
        resetQuotaIfNeeded(quota);
        if (quota.getUsedToday() >= quota.getDailyLimit() || quota.getUsedMonth() >= quota.getMonthlyLimit()) {
            fallbackToManual(job, answer, "Đã hết hạn mức AI chấm bài (Quota exceeded) — chuyển Giáo viên chấm tay.");
            return;
        }

        job.setStatus("PROCESSING");
        jobRepo.save(job);

        try {
            JsonNode snap = jsonHelper.readTree(answer.getQuestionSnapshot());
            JsonNode stuPayload = jsonHelper.readTree(answer.getStudentAnswerPayload());
            BigDecimal maxScore = snap.path("maxScore").decimalValue();
            if (maxScore.compareTo(BigDecimal.ZERO) <= 0) maxScore = BigDecimal.ONE;

            String studentText = stuPayload.has("textLatex") ? stuPayload.get("textLatex").asText("")
                    : stuPayload.path("text").asText("");
            List<AiGradingGateway.MediaAttachment> images = loadStudentImages(stuPayload);

            AiGradingGateway.AiGradingOutput out = gateway.grade(new AiGradingGateway.AiGradingInput(
                    snap.path("promptText").asText(""),
                    snap.path("referenceAnswer").asText(""),
                    snap.has("gradingRubric") && !snap.get("gradingRubric").isNull() ? snap.get("gradingRubric").toString() : null,
                    maxScore,
                    studentText,
                    images
            ));

            // Increment quota usage
            quota.setUsedToday(quota.getUsedToday() + 1);
            quota.setUsedMonth(quota.getUsedMonth() + 1);
            quotaRepo.save(quota);

            job.setProviderName(out.providerName());
            job.setTokensUsed(out.tokensUsed());

            double threshold = properties.ai() != null ? properties.ai().confidenceThreshold() : 0.50;
            if (out.confidence() < threshold) {
                answer.setAiConfidence(BigDecimal.valueOf(out.confidence()).setScale(3, RoundingMode.HALF_UP));
                fallbackToManual(job, answer, out.feedback() + " (Độ tin cậy AI thấp: " + Math.round(out.confidence() * 100) + "% — cần Giáo viên xem lại)");
                return;
            }

            // Clamp score to [0, maxScore]
            BigDecimal clamped = out.awardedScore().max(BigDecimal.ZERO).min(maxScore).setScale(2, RoundingMode.HALF_UP);
            answer.setAwardedScore(clamped);
            answer.setIsCorrect(clamped.compareTo(maxScore.multiply(BigDecimal.valueOf(0.8))) >= 0);
            answer.setAiFeedback(out.feedback());
            answer.setAiConfidence(BigDecimal.valueOf(out.confidence()).setScale(3, RoundingMode.HALF_UP));
            answer.setGradingStatus(GradingStatus.AI_GRADED);
            answer.setGradedAt(Instant.now());
            answerRepo.save(answer);

            job.setStatus("SUCCEEDED");
            jobRepo.save(job);

            recalculateAttemptTotalsAndMastery(answer.getAttemptId());
        } catch (Exception ex) {
            int retries = job.getRetryCount() + 1;
            job.setRetryCount(retries);
            job.setErrorMessage(ex.getMessage());
            int maxRetries = properties.ai() != null ? properties.ai().maxRetries() : 3;
            if (retries >= maxRetries) {
                fallbackToManual(job, answer, "AI tạm thời lỗi sau " + retries + " lần thử — chuyển Giáo viên chấm tay.");
            } else {
                job.setStatus("PENDING");
                job.setNextRetryAt(Instant.now().plusSeconds(10L * retries));
                jobRepo.save(job);
            }
        }
    }

    private void fallbackToManual(AiGradingJob job, AttemptAnswer answer, String reason) {
        job.setStatus("FALLBACK_MANUAL");
        job.setErrorMessage(reason);
        jobRepo.save(job);

        answer.setGradingStatus(GradingStatus.PENDING_MANUAL_REVIEW);
        answer.setAiFeedback(reason);
        answerRepo.save(answer);
        recalculateAttemptTotalsAndMastery(answer.getAttemptId());
    }

    private List<AiGradingGateway.MediaAttachment> loadStudentImages(JsonNode stuPayload) {
        List<AiGradingGateway.MediaAttachment> list = new ArrayList<>();
        if (stuPayload.has("canvasImageKey") && !stuPayload.get("canvasImageKey").asText("").isBlank()) {
            tryLoad(list, stuPayload.get("canvasImageKey").asText(), "image/png");
        }
        if (stuPayload.has("uploadedImageKeys") && stuPayload.get("uploadedImageKeys").isArray()) {
            for (JsonNode n : stuPayload.get("uploadedImageKeys")) {
                String key = n.asText("");
                if (!key.isBlank()) {
                    String mime = key.endsWith(".png") ? "image/png" : key.endsWith(".webp") ? "image/webp" : "image/jpeg";
                    tryLoad(list, key, mime);
                }
            }
        }
        return list;
    }

    private void tryLoad(List<AiGradingGateway.MediaAttachment> target, String key, String mime) {
        byte[] data = storageService.downloadBytes(key);
        if (data != null && data.length > 0) {
            target.add(new AiGradingGateway.MediaAttachment(mime, data));
        }
    }

    public AiQuotaConfig getOrCreateSystemQuota() {
        return quotaRepo.findByScopeTypeAndScopeId("SYSTEM", 0L).orElseGet(() -> {
            AiQuotaConfig q = new AiQuotaConfig();
            q.setScopeType("SYSTEM");
            q.setScopeId(0L);
            q.setDailyLimit(500);
            q.setMonthlyLimit(10000);
            q.setLastResetDate(LocalDate.now());
            return quotaRepo.save(q);
        });
    }

    public void resetQuotaIfNeeded(AiQuotaConfig quota) {
        LocalDate today = LocalDate.now();
        if (quota.getLastResetDate() == null || !quota.getLastResetDate().equals(today)) {
            if (quota.getLastResetDate() != null && quota.getLastResetDate().getMonthValue() != today.getMonthValue()) {
                quota.setUsedMonth(0);
            }
            quota.setUsedToday(0);
            quota.setLastResetDate(today);
            quotaRepo.save(quota);
        }
    }

    public void recalculateAttemptTotalsAndMastery(Long attemptId) {
        ExamAttempt attempt = attemptRepo.findById(attemptId).orElse(null);
        if (attempt == null) return;
        List<AttemptAnswer> answers = answerRepo.findByAttemptIdOrderByOrderIndexAsc(attemptId);
        BigDecimal autoScore = BigDecimal.ZERO;
        BigDecimal manualAiScore = BigDecimal.ZERO;
        boolean stillPending = false;
        for (AttemptAnswer aa : answers) {
            if (aa.getGradingStatus() == GradingStatus.AUTO_GRADED) {
                autoScore = autoScore.add(aa.getAwardedScore() != null ? aa.getAwardedScore() : BigDecimal.ZERO);
            } else if (aa.getGradingStatus() == GradingStatus.AI_GRADED
                    || aa.getGradingStatus() == GradingStatus.TEACHER_GRADED
                    || aa.getGradingStatus() == GradingStatus.TEACHER_OVERRIDDEN) {
                manualAiScore = manualAiScore.add(aa.getAwardedScore() != null ? aa.getAwardedScore() : BigDecimal.ZERO);
            } else {
                stillPending = true;
            }
        }
        attempt.setAutoScore(autoScore.setScale(2, RoundingMode.HALF_UP));
        attempt.setManualOrAiScore(manualAiScore.setScale(2, RoundingMode.HALF_UP));
        attempt.setTotalScore(autoScore.add(manualAiScore).setScale(2, RoundingMode.HALF_UP));
        if (attempt.getStatus() != AttemptStatus.IN_PROGRESS) {
            attempt.setStatus(stillPending ? AttemptStatus.GRADING : AttemptStatus.GRADED);
        }
        attemptRepo.save(attempt);
        topicMasteryService.recomputeForStudent(attempt.getStudentId());
    }
}
