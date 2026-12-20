package com.eduplatform.backend.attempt;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "attempt_answers")
public class AttemptAnswer {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "attempt_id", nullable = false)
    private Long attemptId;

    @Column(name = "question_id", nullable = false)
    private Long questionId;

    @Column(name = "topic_id", nullable = false)
    private Long topicId;

    @Column(name = "order_index", nullable = false)
    private Integer orderIndex = 1;

    @Column(name = "question_snapshot", columnDefinition = "JSON", nullable = false)
    private String questionSnapshot;

    @Column(name = "student_answer_payload", columnDefinition = "JSON")
    private String studentAnswerPayload;

    @Enumerated(EnumType.STRING)
    @Column(name = "grading_status", nullable = false, columnDefinition = "ENUM('PENDING','AUTO_GRADED','AI_QUEUED','AI_GRADED','PENDING_MANUAL_REVIEW','TEACHER_GRADED','TEACHER_OVERRIDDEN')")
    private GradingStatus gradingStatus = GradingStatus.PENDING;

    @Column(name = "awarded_score", precision = 5, scale = 2)
    private BigDecimal awardedScore;

    @Column(name = "is_correct")
    private Boolean isCorrect;

    @Column(name = "ai_feedback", columnDefinition = "TEXT")
    private String aiFeedback;

    @Column(name = "ai_confidence", precision = 4, scale = 3)
    private BigDecimal aiConfidence;

    @Column(name = "teacher_feedback", columnDefinition = "TEXT")
    private String teacherFeedback;

    @Column(name = "graded_by")
    private Long gradedBy;

    @Column(name = "graded_at")
    private Instant gradedAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist void onCreate() { updatedAt = Instant.now(); }
    @PreUpdate void onUpdate() { updatedAt = Instant.now(); }

    public Long getId() { return id; }
    public Long getAttemptId() { return attemptId; }
    public void setAttemptId(Long attemptId) { this.attemptId = attemptId; }
    public Long getQuestionId() { return questionId; }
    public void setQuestionId(Long questionId) { this.questionId = questionId; }
    public Long getTopicId() { return topicId; }
    public void setTopicId(Long topicId) { this.topicId = topicId; }
    public Integer getOrderIndex() { return orderIndex; }
    public void setOrderIndex(Integer orderIndex) { this.orderIndex = orderIndex; }
    public String getQuestionSnapshot() { return questionSnapshot; }
    public void setQuestionSnapshot(String questionSnapshot) { this.questionSnapshot = questionSnapshot; }
    public String getStudentAnswerPayload() { return studentAnswerPayload; }
    public void setStudentAnswerPayload(String studentAnswerPayload) { this.studentAnswerPayload = studentAnswerPayload; }
    public GradingStatus getGradingStatus() { return gradingStatus; }
    public void setGradingStatus(GradingStatus gradingStatus) { this.gradingStatus = gradingStatus; }
    public BigDecimal getAwardedScore() { return awardedScore; }
    public void setAwardedScore(BigDecimal awardedScore) { this.awardedScore = awardedScore; }
    public Boolean getIsCorrect() { return isCorrect; }
    public void setIsCorrect(Boolean isCorrect) { this.isCorrect = isCorrect; }
    public String getAiFeedback() { return aiFeedback; }
    public void setAiFeedback(String aiFeedback) { this.aiFeedback = aiFeedback; }
    public BigDecimal getAiConfidence() { return aiConfidence; }
    public void setAiConfidence(BigDecimal aiConfidence) { this.aiConfidence = aiConfidence; }
    public String getTeacherFeedback() { return teacherFeedback; }
    public void setTeacherFeedback(String teacherFeedback) { this.teacherFeedback = teacherFeedback; }
    public Long getGradedBy() { return gradedBy; }
    public void setGradedBy(Long gradedBy) { this.gradedBy = gradedBy; }
    public Instant getGradedAt() { return gradedAt; }
    public void setGradedAt(Instant gradedAt) { this.gradedAt = gradedAt; }
}
