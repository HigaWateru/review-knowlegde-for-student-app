package com.eduplatform.backend.grading;

import com.eduplatform.backend.analytics.TopicMasteryService;
import com.eduplatform.backend.attempt.*;
import com.eduplatform.backend.common.config.AppProperties;
import com.eduplatform.backend.common.config.JsonHelper;
import com.eduplatform.backend.storage.ObjectStorageService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AiGradingWorkerTest {
    @Mock AiGradingJobRepository jobRepo;
    @Mock AiQuotaConfigRepository quotaRepo;
    @Mock AttemptAnswerRepository answerRepo;
    @Mock ExamAttemptRepository attemptRepo;
    @Mock AiGradingGateway gateway;
    @Mock ObjectStorageService storageService;
    @Mock TopicMasteryService topicMasteryService;

    private AiGradingWorker worker;
    private AiQuotaConfig quota;
    private AttemptAnswer answer;
    private AiGradingJob job;
    private ExamAttempt attempt;

    @BeforeEach
    void setUp() {
        var props = new AppProperties(false,
                new AppProperties.JwtProps("12345678901234567890123456789012", 900000, 604800000),
                new AppProperties.CorsProps("*"),
                new AppProperties.StorageProps("local", "./tmp", "http://localhost:8080", "b", "r", "k", "s", "http://localhost:9000", "http://localhost:9000", 5242880, 10),
                new AppProperties.ExamProps(15, 60000),
                new AppProperties.AiProps("", "gemini-2.0-flash", "https://example.com", 0.50, 3000, 3));
        worker = new AiGradingWorker(jobRepo, quotaRepo, answerRepo, attemptRepo, gateway,
                storageService, topicMasteryService, new JsonHelper(new ObjectMapper()), props);

        quota = new AiQuotaConfig();
        quota.setScopeType("SYSTEM");
        quota.setScopeId(0L);
        quota.setDailyLimit(10);
        quota.setMonthlyLimit(100);
        quota.setUsedToday(0);
        quota.setUsedMonth(0);
        quota.setLastResetDate(LocalDate.now());

        answer = new AttemptAnswer();
        answer.setAttemptId(1L);
        answer.setQuestionId(2L);
        answer.setTopicId(3L);
        answer.setGradingStatus(GradingStatus.AI_QUEUED);
        answer.setQuestionSnapshot("{\"promptText\":\"Giai 2x=6\",\"referenceAnswer\":\"x=3\",\"maxScore\":4.00}");
        answer.setStudentAnswerPayload("{\"textLatex\":\"x=3\"}");

        job = new AiGradingJob();
        job.setAttemptAnswerId(10L);
        job.setStatus("PENDING");
        job.setRetryCount(0);
        job.setNextRetryAt(Instant.now());

        attempt = new ExamAttempt();
        attempt.setStudentId(5L);
        attempt.setStatus(AttemptStatus.SUBMITTED);
        attempt.setMaxScore(new BigDecimal("4.00"));
    }

    @Test
    void happyPathClampsScoreAndMarksAiGraded() {
        when(jobRepo.findById(100L)).thenReturn(Optional.of(job));
        when(answerRepo.findById(10L)).thenReturn(Optional.of(answer));
        when(quotaRepo.findByScopeTypeAndScopeId("SYSTEM", 0L)).thenReturn(Optional.of(quota));
        when(attemptRepo.findById(1L)).thenReturn(Optional.of(attempt));
        when(answerRepo.findByAttemptIdOrderByOrderIndexAsc(1L)).thenReturn(List.of(answer));
        when(gateway.grade(any())).thenReturn(new AiGradingGateway.AiGradingOutput(
                new BigDecimal("9.00"), 0.92, "Đúng hoàn toàn", "mock", 20));

        worker.processSingleJob(100L);

        assertThat(answer.getGradingStatus()).isEqualTo(GradingStatus.AI_GRADED);
        assertThat(answer.getAwardedScore()).isEqualByComparingTo("4.00"); // clamped to maxScore
        assertThat(job.getStatus()).isEqualTo("SUCCEEDED");
        assertThat(quota.getUsedToday()).isEqualTo(1);
    }

    @Test
    void lowConfidenceFallsBackToPendingManualReview() {
        when(jobRepo.findById(100L)).thenReturn(Optional.of(job));
        when(answerRepo.findById(10L)).thenReturn(Optional.of(answer));
        when(quotaRepo.findByScopeTypeAndScopeId("SYSTEM", 0L)).thenReturn(Optional.of(quota));
        when(attemptRepo.findById(1L)).thenReturn(Optional.of(attempt));
        when(answerRepo.findByAttemptIdOrderByOrderIndexAsc(1L)).thenReturn(List.of(answer));
        when(gateway.grade(any())).thenReturn(new AiGradingGateway.AiGradingOutput(
                new BigDecimal("2.00"), 0.32, "Ảnh quá mờ", "mock", 10));

        worker.processSingleJob(100L);

        assertThat(answer.getGradingStatus()).isEqualTo(GradingStatus.PENDING_MANUAL_REVIEW);
        assertThat(job.getStatus()).isEqualTo("FALLBACK_MANUAL");
    }

    @Test
    void quotaExceededFallsBackWithoutCallingGateway() {
        quota.setUsedToday(10);
        when(jobRepo.findById(100L)).thenReturn(Optional.of(job));
        when(answerRepo.findById(10L)).thenReturn(Optional.of(answer));
        when(quotaRepo.findByScopeTypeAndScopeId("SYSTEM", 0L)).thenReturn(Optional.of(quota));
        when(attemptRepo.findById(1L)).thenReturn(Optional.of(attempt));
        when(answerRepo.findByAttemptIdOrderByOrderIndexAsc(1L)).thenReturn(List.of(answer));

        worker.processSingleJob(100L);

        verifyNoInteractions(gateway);
        assertThat(answer.getGradingStatus()).isEqualTo(GradingStatus.PENDING_MANUAL_REVIEW);
        assertThat(job.getStatus()).isEqualTo("FALLBACK_MANUAL");
    }

    @Test
    void repeatedFailureFallsBackToManualAfterMaxRetries() {
        job.setRetryCount(2);
        when(jobRepo.findById(100L)).thenReturn(Optional.of(job));
        when(answerRepo.findById(10L)).thenReturn(Optional.of(answer));
        when(quotaRepo.findByScopeTypeAndScopeId("SYSTEM", 0L)).thenReturn(Optional.of(quota));
        when(attemptRepo.findById(1L)).thenReturn(Optional.of(attempt));
        when(answerRepo.findByAttemptIdOrderByOrderIndexAsc(1L)).thenReturn(List.of(answer));
        when(gateway.grade(any())).thenThrow(new RuntimeException("Gemini timeout"));

        worker.processSingleJob(100L);

        assertThat(answer.getGradingStatus()).isEqualTo(GradingStatus.PENDING_MANUAL_REVIEW);
        assertThat(job.getStatus()).isEqualTo("FALLBACK_MANUAL");
        assertThat(job.getRetryCount()).isEqualTo(3);
    }
}
