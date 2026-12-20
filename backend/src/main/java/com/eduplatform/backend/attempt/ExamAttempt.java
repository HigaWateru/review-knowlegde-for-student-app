package com.eduplatform.backend.attempt;

import com.eduplatform.backend.exam.ExamMode;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "exam_attempts")
public class ExamAttempt {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "student_id", nullable = false)
    private Long studentId;

    @Column(name = "exam_id", nullable = false)
    private Long examId;

    @Column(name = "assignment_id")
    private Long assignmentId;

    @Column(name = "exam_version_snapshot", nullable = false)
    private Integer examVersionSnapshot = 1;

    @Enumerated(EnumType.STRING)
    @Column(name = "exam_mode", nullable = false, columnDefinition = "ENUM('OPEN','CLOSED')")
    private ExamMode examMode;

    @Column(name = "duration_minutes")
    private Integer durationMinutes;

    @Column(name = "server_started_at", nullable = false)
    private Instant serverStartedAt;

    @Column(name = "server_deadline_at")
    private Instant serverDeadlineAt;

    @Column(name = "submitted_at")
    private Instant submittedAt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, columnDefinition = "ENUM('IN_PROGRESS','SUBMITTED','AUTO_SUBMITTED','GRADING','GRADED')")
    private AttemptStatus status = AttemptStatus.IN_PROGRESS;

    @Column(name = "auto_score", nullable = false, precision = 5, scale = 2)
    private BigDecimal autoScore = BigDecimal.ZERO;

    @Column(name = "manual_or_ai_score", nullable = false, precision = 5, scale = 2)
    private BigDecimal manualOrAiScore = BigDecimal.ZERO;

    @Column(name = "total_score", nullable = false, precision = 5, scale = 2)
    private BigDecimal totalScore = BigDecimal.ZERO;

    @Column(name = "max_score", nullable = false, precision = 5, scale = 2)
    private BigDecimal maxScore = BigDecimal.ZERO;

    @Column(name = "violation_count", nullable = false)
    private Integer violationCount = 0;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist void onCreate() { createdAt = Instant.now(); }

    public Long getId() { return id; }
    public Long getStudentId() { return studentId; }
    public void setStudentId(Long studentId) { this.studentId = studentId; }
    public Long getExamId() { return examId; }
    public void setExamId(Long examId) { this.examId = examId; }
    public Long getAssignmentId() { return assignmentId; }
    public void setAssignmentId(Long assignmentId) { this.assignmentId = assignmentId; }
    public Integer getExamVersionSnapshot() { return examVersionSnapshot; }
    public void setExamVersionSnapshot(Integer examVersionSnapshot) { this.examVersionSnapshot = examVersionSnapshot; }
    public ExamMode getExamMode() { return examMode; }
    public void setExamMode(ExamMode examMode) { this.examMode = examMode; }
    public Integer getDurationMinutes() { return durationMinutes; }
    public void setDurationMinutes(Integer durationMinutes) { this.durationMinutes = durationMinutes; }
    public Instant getServerStartedAt() { return serverStartedAt; }
    public void setServerStartedAt(Instant serverStartedAt) { this.serverStartedAt = serverStartedAt; }
    public Instant getServerDeadlineAt() { return serverDeadlineAt; }
    public void setServerDeadlineAt(Instant serverDeadlineAt) { this.serverDeadlineAt = serverDeadlineAt; }
    public Instant getSubmittedAt() { return submittedAt; }
    public void setSubmittedAt(Instant submittedAt) { this.submittedAt = submittedAt; }
    public AttemptStatus getStatus() { return status; }
    public void setStatus(AttemptStatus status) { this.status = status; }
    public BigDecimal getAutoScore() { return autoScore; }
    public void setAutoScore(BigDecimal autoScore) { this.autoScore = autoScore; }
    public BigDecimal getManualOrAiScore() { return manualOrAiScore; }
    public void setManualOrAiScore(BigDecimal manualOrAiScore) { this.manualOrAiScore = manualOrAiScore; }
    public BigDecimal getTotalScore() { return totalScore; }
    public void setTotalScore(BigDecimal totalScore) { this.totalScore = totalScore; }
    public BigDecimal getMaxScore() { return maxScore; }
    public void setMaxScore(BigDecimal maxScore) { this.maxScore = maxScore; }
    public Integer getViolationCount() { return violationCount; }
    public void setViolationCount(Integer violationCount) { this.violationCount = violationCount; }
    public Instant getCreatedAt() { return createdAt; }
}
