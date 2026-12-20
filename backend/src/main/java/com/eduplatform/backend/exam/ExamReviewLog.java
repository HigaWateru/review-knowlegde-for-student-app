package com.eduplatform.backend.exam;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "exam_review_logs")
public class ExamReviewLog {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "exam_id", nullable = false)
    private Long examId;

    @Column(name = "actor_id", nullable = false)
    private Long actorId;

    @Enumerated(EnumType.STRING)
    @Column(name = "from_status", nullable = false, columnDefinition = "ENUM('DRAFT','PENDING_REVIEW','PUBLISHED','REJECTED','ARCHIVED')")
    private ExamStatus fromStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "to_status", nullable = false, columnDefinition = "ENUM('DRAFT','PENDING_REVIEW','PUBLISHED','REJECTED','ARCHIVED')")
    private ExamStatus toStatus;

    @Column(columnDefinition = "TEXT")
    private String comment;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist void onCreate() { createdAt = Instant.now(); }

    public Long getId() { return id; }
    public Long getExamId() { return examId; }
    public void setExamId(Long examId) { this.examId = examId; }
    public Long getActorId() { return actorId; }
    public void setActorId(Long actorId) { this.actorId = actorId; }
    public ExamStatus getFromStatus() { return fromStatus; }
    public void setFromStatus(ExamStatus fromStatus) { this.fromStatus = fromStatus; }
    public ExamStatus getToStatus() { return toStatus; }
    public void setToStatus(ExamStatus toStatus) { this.toStatus = toStatus; }
    public String getComment() { return comment; }
    public void setComment(String comment) { this.comment = comment; }
    public Instant getCreatedAt() { return createdAt; }
}
