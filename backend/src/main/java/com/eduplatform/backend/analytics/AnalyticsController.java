package com.eduplatform.backend.analytics;

import com.eduplatform.backend.attempt.*;
import com.eduplatform.backend.auth.UserRepository;
import com.eduplatform.backend.auth.UserRole;
import com.eduplatform.backend.auth.UserStatus;
import com.eduplatform.backend.classroom.ClassroomAssignment;
import com.eduplatform.backend.classroom.ClassroomAssignmentRepository;
import com.eduplatform.backend.classroom.ClassroomMemberRepository;
import com.eduplatform.backend.common.config.JsonHelper;
import com.eduplatform.backend.common.security.CurrentUser;
import com.eduplatform.backend.common.security.OwnershipGuard;
import com.eduplatform.backend.common.web.ApiResponse;
import com.eduplatform.backend.curriculum.Topic;
import com.eduplatform.backend.curriculum.TopicRepository;
import com.eduplatform.backend.exam.BankType;
import com.eduplatform.backend.exam.ExamRepository;
import com.eduplatform.backend.exam.ExamStatus;
import com.eduplatform.backend.grading.AiGradingJobRepository;
import com.eduplatform.backend.grading.AiGradingWorker;
import com.eduplatform.backend.grading.AiQuotaConfig;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/v1")
public class AnalyticsController {
    private final TopicMasteryService masteryService;
    private final OwnershipGuard ownershipGuard;
    private final ClassroomMemberRepository memberRepo;
    private final ClassroomAssignmentRepository assignmentRepo;
    private final ExamAttemptRepository attemptRepo;
    private final AttemptAnswerRepository answerRepo;
    private final TopicRepository topicRepo;
    private final UserRepository userRepo;
    private final ExamRepository examRepo;
    private final AiGradingJobRepository aiJobRepo;
    private final AiGradingWorker aiWorker;
    private final JsonHelper jsonHelper;

    public AnalyticsController(TopicMasteryService masteryService, OwnershipGuard ownershipGuard,
                               ClassroomMemberRepository memberRepo, ClassroomAssignmentRepository assignmentRepo,
                               ExamAttemptRepository attemptRepo, AttemptAnswerRepository answerRepo,
                               TopicRepository topicRepo, UserRepository userRepo,
                               ExamRepository examRepo, AiGradingJobRepository aiJobRepo,
                               AiGradingWorker aiWorker, JsonHelper jsonHelper) {
        this.masteryService = masteryService;
        this.ownershipGuard = ownershipGuard;
        this.memberRepo = memberRepo;
        this.assignmentRepo = assignmentRepo;
        this.attemptRepo = attemptRepo;
        this.answerRepo = answerRepo;
        this.topicRepo = topicRepo;
        this.userRepo = userRepo;
        this.examRepo = examRepo;
        this.aiJobRepo = aiJobRepo;
        this.aiWorker = aiWorker;
        this.jsonHelper = jsonHelper;
    }

    public record ScoreBucket(String label, long count) {}
    public record WeakTopicStat(Long topicId, String topicName, double averageCorrectPercent) {}
    public record MissedQuestionStat(Long questionId, String promptPreview, long totalAnswers, double correctPercent) {}
    public record AssignmentCompletionStat(Long assignmentId, String title, long submittedStudents, long totalStudents, double completionPercent) {}
    public record ClassroomAnalyticsView(Long classroomId, long studentCount, long assignmentCount,
                                         long submittedAttemptCount, BigDecimal averageScore,
                                         List<ScoreBucket> scoreDistribution, List<WeakTopicStat> weakTopics,
                                         List<MissedQuestionStat> mostMissedQuestions,
                                         List<AssignmentCompletionStat> assignmentCompletionRates) {}
    public record AdminOverviewView(long totalStudents, long totalTeachers, long pendingTeachers,
                                    long pendingReviewExams, long publishedPublicExams,
                                    long pendingAiJobs, int aiUsedToday, int aiDailyLimit,
                                    int aiUsedMonth, int aiMonthlyLimit) {}

    @GetMapping("/students/me/weaknesses")
    @PreAuthorize("hasRole('STUDENT')")
    public ApiResponse<TopicMasteryService.WeaknessReportView> myWeaknesses(@AuthenticationPrincipal CurrentUser student) {
        return ApiResponse.ok(masteryService.getWeaknessReport(student.id()));
    }

    @GetMapping("/classrooms/{id}/analytics")
    @PreAuthorize("hasAnyRole('TEACHER','ADMIN')")
    public ApiResponse<ClassroomAnalyticsView> classroomAnalytics(@PathVariable Long id,
                                                                  @AuthenticationPrincipal CurrentUser user) {
        ownershipGuard.requireTeachingClassroom(id, user);
        long students = memberRepo.countByClassroomIdAndStatus(id, "ACTIVE");
        List<ClassroomAssignment> assignments = assignmentRepo.findByClassroomIdOrderByCreatedAtDesc(id);
        List<ExamAttempt> attempts = new ArrayList<>();
        for (ClassroomAssignment a : assignments) {
            attempts.addAll(attemptRepo.findByAssignmentIdOrderBySubmittedAtDesc(a.getId()).stream()
                    .filter(at -> at.getStatus() != AttemptStatus.IN_PROGRESS).toList());
        }
        BigDecimal avg = BigDecimal.ZERO;
        long b0 = 0, b5 = 0, b65 = 0, b8 = 0;
        for (ExamAttempt a : attempts) {
            BigDecimal norm10 = a.getMaxScore().compareTo(BigDecimal.ZERO) > 0
                    ? a.getTotalScore().multiply(BigDecimal.TEN).divide(a.getMaxScore(), 2, RoundingMode.HALF_UP)
                    : a.getTotalScore();
            avg = avg.add(norm10);
            double v = norm10.doubleValue();
            if (v < 5.0) b0++;
            else if (v < 6.5) b5++;
            else if (v < 8.0) b65++;
            else b8++;
        }
        if (!attempts.isEmpty()) {
            avg = avg.divide(BigDecimal.valueOf(attempts.size()), 2, RoundingMode.HALF_UP);
        }
        List<ScoreBucket> buckets = List.of(
                new ScoreBucket("< 5.0", b0),
                new ScoreBucket("5.0 - 6.4", b5),
                new ScoreBucket("6.5 - 7.9", b65),
                new ScoreBucket("8.0 - 10.0", b8)
        );
        List<WeakTopicStat> weakTopics = new ArrayList<>();
        List<MissedQuestionStat> mostMissed = new ArrayList<>();
        if (!attempts.isEmpty()) {
            List<AttemptAnswer> allAns = answerRepo.findByAttemptIdIn(attempts.stream().map(ExamAttempt::getId).toList());
            Map<Long, List<AttemptAnswer>> byTopic = allAns.stream()
                    .filter(aa -> aa.getIsCorrect() != null)
                    .collect(Collectors.groupingBy(AttemptAnswer::getTopicId));
            Map<Long, String> topicNames = topicRepo.findAllById(byTopic.keySet()).stream()
                    .collect(Collectors.toMap(Topic::getId, Topic::getName));
            weakTopics = byTopic.entrySet().stream()
                    .map(e -> {
                        double pct = e.getValue().stream().filter(a -> Boolean.TRUE.equals(a.getIsCorrect())).count() * 100.0
                                / e.getValue().size();
                        return new WeakTopicStat(e.getKey(), topicNames.getOrDefault(e.getKey(), "Chuyên đề #" + e.getKey()),
                                Math.round(pct * 10.0) / 10.0);
                    })
                    .sorted(Comparator.comparingDouble(WeakTopicStat::averageCorrectPercent))
                    .limit(5)
                    .toList();

            Map<Long, List<AttemptAnswer>> byQuestion = allAns.stream()
                    .filter(aa -> aa.getIsCorrect() != null)
                    .collect(Collectors.groupingBy(AttemptAnswer::getQuestionId));
            mostMissed = byQuestion.entrySet().stream()
                    .map(e -> {
                        long total = e.getValue().size();
                        long ok = e.getValue().stream().filter(a -> Boolean.TRUE.equals(a.getIsCorrect())).count();
                        double pct = total > 0 ? Math.round((ok * 1000.0) / total) / 10.0 : 0.0;
                        String prompt = jsonHelper.readTree(e.getValue().get(0).getQuestionSnapshot()).path("promptText").asText("");
                        if (prompt.length() > 90) prompt = prompt.substring(0, 90) + "...";
                        return new MissedQuestionStat(e.getKey(), prompt, total, pct);
                    })
                    .sorted(Comparator.comparingDouble(MissedQuestionStat::correctPercent))
                    .limit(5)
                    .toList();
        }

        List<AssignmentCompletionStat> completionStats = assignments.stream().map(a -> {
            long uniqueSubmitted = attemptRepo.findByAssignmentIdOrderBySubmittedAtDesc(a.getId()).stream()
                    .filter(at -> at.getStatus() != AttemptStatus.IN_PROGRESS)
                    .map(ExamAttempt::getStudentId).distinct().count();
            double pct = students > 0 ? Math.round((uniqueSubmitted * 1000.0) / students) / 10.0 : 0.0;
            return new AssignmentCompletionStat(a.getId(), a.getTitle(), uniqueSubmitted, students, pct);
        }).toList();

        return ApiResponse.ok(new ClassroomAnalyticsView(id, students, assignments.size(), attempts.size(), avg,
                buckets, weakTopics, mostMissed, completionStats));
    }

    @GetMapping("/admin/analytics/overview")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<AdminOverviewView> adminOverview() {
        AiQuotaConfig quota = aiWorker.getOrCreateSystemQuota();
        aiWorker.resetQuotaIfNeeded(quota);
        return ApiResponse.ok(new AdminOverviewView(
                userRepo.countByRole(UserRole.STUDENT),
                userRepo.countByRole(UserRole.TEACHER),
                userRepo.countByStatus(UserStatus.PENDING_APPROVAL),
                examRepo.countByBankTypeAndStatus(BankType.PUBLIC_BANK, ExamStatus.PENDING_REVIEW),
                examRepo.countByBankTypeAndStatus(BankType.PUBLIC_BANK, ExamStatus.PUBLISHED),
                aiJobRepo.countByStatus("PENDING"),
                quota.getUsedToday(),
                quota.getDailyLimit(),
                quota.getUsedMonth(),
                quota.getMonthlyLimit()
        ));
    }
}
