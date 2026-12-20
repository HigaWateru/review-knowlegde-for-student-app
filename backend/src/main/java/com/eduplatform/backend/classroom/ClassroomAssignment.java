package com.eduplatform.backend.classroom;

import com.eduplatform.backend.exam.ExamMode;
import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import java.time.Instant;

@Entity
@Table(name = "classroom_assignments")
public class ClassroomAssignment {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "classroom_id", nullable = false)
    private Long classroomId;

    @Column(name = "exam_id", nullable = false)
    private Long examId;

    @Column(nullable = false, length = 250)
    private String title;

    @Enumerated(EnumType.STRING)
    @Column(name = "exam_mode", nullable = false, columnDefinition = "ENUM('OPEN','CLOSED')")
    private ExamMode examMode;

    @Column(name = "duration_minutes")
    private Integer durationMinutes;

    @Column(name = "open_at")
    private Instant openAt;

    @Column(name = "due_at")
    private Instant dueAt;

    @JdbcTypeCode(SqlTypes.TINYINT)
    @Column(name = "max_attempts", nullable = false)
    private Integer maxAttempts = 1;

    @Column(name = "solution_release_policy", nullable = false, columnDefinition = "ENUM('IMMEDIATE','AFTER_DUE_DATE')")
    private String solutionReleasePolicy = "IMMEDIATE";

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist void onCreate() { createdAt = Instant.now(); }

    public Long getId() { return id; }
    public Long getClassroomId() { return classroomId; }
    public void setClassroomId(Long classroomId) { this.classroomId = classroomId; }
    public Long getExamId() { return examId; }
    public void setExamId(Long examId) { this.examId = examId; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public ExamMode getExamMode() { return examMode; }
    public void setExamMode(ExamMode examMode) { this.examMode = examMode; }
    public Integer getDurationMinutes() { return durationMinutes; }
    public void setDurationMinutes(Integer durationMinutes) { this.durationMinutes = durationMinutes; }
    public Instant getOpenAt() { return openAt; }
    public void setOpenAt(Instant openAt) { this.openAt = openAt; }
    public Instant getDueAt() { return dueAt; }
    public void setDueAt(Instant dueAt) { this.dueAt = dueAt; }
    public Integer getMaxAttempts() { return maxAttempts; }
    public void setMaxAttempts(Integer maxAttempts) { this.maxAttempts = maxAttempts; }
    public String getSolutionReleasePolicy() { return solutionReleasePolicy; }
    public void setSolutionReleasePolicy(String solutionReleasePolicy) { this.solutionReleasePolicy = solutionReleasePolicy; }
    public Instant getCreatedAt() { return createdAt; }
}
