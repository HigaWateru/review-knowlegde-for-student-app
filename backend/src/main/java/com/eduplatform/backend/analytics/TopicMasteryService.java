package com.eduplatform.backend.analytics;

import com.eduplatform.backend.attempt.*;
import com.eduplatform.backend.common.config.JsonHelper;
import com.eduplatform.backend.curriculum.Topic;
import com.eduplatform.backend.curriculum.TopicRepository;
import com.eduplatform.backend.exam.*;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class TopicMasteryService {
    private static final BigDecimal WEAK_THRESHOLD = BigDecimal.valueOf(60.0);
    private static final int MIN_QUESTIONS_FOR_WEAK = 3;

    private final StudentTopicMasteryRepository masteryRepo;
    private final ExamAttemptRepository attemptRepo;
    private final AttemptAnswerRepository answerRepo;
    private final TopicRepository topicRepo;
    private final ExamQuestionRepository questionRepo;
    private final ExamRepository examRepo;
    private final JsonHelper jsonHelper;

    public TopicMasteryService(StudentTopicMasteryRepository masteryRepo, ExamAttemptRepository attemptRepo,
                               AttemptAnswerRepository answerRepo, TopicRepository topicRepo,
                               ExamQuestionRepository questionRepo, ExamRepository examRepo,
                               JsonHelper jsonHelper) {
        this.masteryRepo = masteryRepo;
        this.attemptRepo = attemptRepo;
        this.answerRepo = answerRepo;
        this.topicRepo = topicRepo;
        this.questionRepo = questionRepo;
        this.examRepo = examRepo;
        this.jsonHelper = jsonHelper;
    }

    public record TopicMasteryView(Long topicId, String topicName, int totalQuestionsAnswered,
                                   int correctCount, BigDecimal masteryPercent, boolean isWeak, Instant lastPracticedAt) {}
    public record RecommendedExamView(Long examId, String title, Long gradeSubjectId, Integer defaultDurationMinutes, BigDecimal totalScore) {}
    public record WeaknessReportView(List<TopicMasteryView> allTopics, List<TopicMasteryView> weakTopics,
                                     List<RecommendedExamView> recommendedExams) {}

    @Transactional
    public void recomputeForStudent(Long studentId) {
        List<ExamAttempt> attempts = attemptRepo.findByStudentIdOrderByServerStartedAtDesc(studentId).stream()
                .filter(a -> a.getStatus() != AttemptStatus.IN_PROGRESS)
                .toList();
        if (attempts.isEmpty()) return;

        List<AttemptAnswer> allAnswers = answerRepo.findByAttemptIdIn(attempts.stream().map(ExamAttempt::getId).toList());
        Map<Long, List<AttemptAnswer>> byTopic = allAnswers.stream()
                .filter(aa -> aa.getAwardedScore() != null && aa.getGradingStatus() != GradingStatus.PENDING
                        && aa.getGradingStatus() != GradingStatus.AI_QUEUED
                        && aa.getGradingStatus() != GradingStatus.PENDING_MANUAL_REVIEW)
                .collect(Collectors.groupingBy(AttemptAnswer::getTopicId));

        for (Map.Entry<Long, List<AttemptAnswer>> entry : byTopic.entrySet()) {
            Long topicId = entry.getKey();
            List<AttemptAnswer> answers = entry.getValue();
            int total = answers.size();
            int correct = (int) answers.stream().filter(a -> Boolean.TRUE.equals(a.getIsCorrect())).count();
            BigDecimal earned = BigDecimal.ZERO;
            BigDecimal maxSum = BigDecimal.ZERO;
            for (AttemptAnswer aa : answers) {
                earned = earned.add(aa.getAwardedScore());
                JsonNode snap = jsonHelper.readTree(aa.getQuestionSnapshot());
                BigDecimal m = snap.path("maxScore").decimalValue();
                maxSum = maxSum.add(m.compareTo(BigDecimal.ZERO) > 0 ? m : BigDecimal.ONE);
            }
            BigDecimal pct = maxSum.compareTo(BigDecimal.ZERO) > 0
                    ? earned.multiply(BigDecimal.valueOf(100)).divide(maxSum, 2, RoundingMode.HALF_UP)
                    : BigDecimal.ZERO;
            boolean weak = total >= MIN_QUESTIONS_FOR_WEAK && pct.compareTo(WEAK_THRESHOLD) < 0;

            StudentTopicMastery stm = masteryRepo.findByStudentIdAndTopicId(studentId, topicId).orElseGet(() -> {
                StudentTopicMastery n = new StudentTopicMastery();
                n.setStudentId(studentId);
                n.setTopicId(topicId);
                return n;
            });
            stm.setTotalQuestionsAnswered(total);
            stm.setCorrectCount(correct);
            stm.setEarnedScoreSum(earned.setScale(2, RoundingMode.HALF_UP));
            stm.setMaxScoreSum(maxSum.setScale(2, RoundingMode.HALF_UP));
            stm.setMasteryPercent(pct);
            stm.setWeak(weak);
            stm.setLastPracticedAt(Instant.now());
            masteryRepo.save(stm);
        }
    }

    @Transactional(readOnly = true)
    public WeaknessReportView getWeaknessReport(Long studentId) {
        List<StudentTopicMastery> rows = masteryRepo.findByStudentIdOrderByMasteryPercentAsc(studentId);
        Map<Long, String> topicNames = topicRepo.findAllById(rows.stream().map(StudentTopicMastery::getTopicId).toList())
                .stream().collect(Collectors.toMap(Topic::getId, Topic::getName));

        List<TopicMasteryView> allViews = rows.stream().map(r -> new TopicMasteryView(
                r.getTopicId(), topicNames.getOrDefault(r.getTopicId(), "Chuyên đề #" + r.getTopicId()),
                r.getTotalQuestionsAnswered(), r.getCorrectCount(), r.getMasteryPercent(),
                Boolean.TRUE.equals(r.getWeak()), r.getLastPracticedAt()
        )).toList();

        List<TopicMasteryView> weakViews = allViews.stream().filter(TopicMasteryView::isWeak).toList();

        // Recommend up to 3 PUBLISHED PUBLIC_BANK exams containing questions from weak topics
        Map<Long, Long> examHitCount = new HashMap<>();
        for (TopicMasteryView w : weakViews) {
            for (ExamQuestion q : questionRepo.findByTopicId(w.topicId())) {
                examHitCount.merge(q.getExamId(), 1L, Long::sum);
            }
        }
        List<Long> sortedExamIds = examHitCount.entrySet().stream()
                .sorted(Map.Entry.<Long, Long>comparingByValue().reversed())
                .map(Map.Entry::getKey)
                .toList();
        List<RecommendedExamView> recommended = examRepo.findAllById(sortedExamIds).stream()
                .filter(e -> e.getBankType() == BankType.PUBLIC_BANK && e.getStatus() == ExamStatus.PUBLISHED)
                .limit(3)
                .map(e -> new RecommendedExamView(e.getId(), e.getTitle(), e.getGradeSubjectId(),
                        e.getDefaultDurationMinutes(), e.getTotalScore()))
                .toList();

        return new WeaknessReportView(allViews, weakViews, recommended);
    }
}
