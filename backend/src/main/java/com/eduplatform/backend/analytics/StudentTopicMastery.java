package com.eduplatform.backend.analytics;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "student_topic_mastery")
public class StudentTopicMastery {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "student_id", nullable = false)
    private Long studentId;

    @Column(name = "topic_id", nullable = false)
    private Long topicId;

    @Column(name = "total_questions_answered", nullable = false)
    private Integer totalQuestionsAnswered = 0;

    @Column(name = "correct_count", nullable = false)
    private Integer correctCount = 0;

    @Column(name = "earned_score_sum", nullable = false, precision = 8, scale = 2)
    private BigDecimal earnedScoreSum = BigDecimal.ZERO;

    @Column(name = "max_score_sum", nullable = false, precision = 8, scale = 2)
    private BigDecimal maxScoreSum = BigDecimal.ZERO;

    @Column(name = "mastery_percent", nullable = false, precision = 5, scale = 2)
    private BigDecimal masteryPercent = BigDecimal.ZERO;

    @Column(name = "is_weak", nullable = false)
    private Boolean weak = false;

    @Column(name = "last_practiced_at", nullable = false)
    private Instant lastPracticedAt;

    public Long getId() { return id; }
    public Long getStudentId() { return studentId; }
    public void setStudentId(Long studentId) { this.studentId = studentId; }
    public Long getTopicId() { return topicId; }
    public void setTopicId(Long topicId) { this.topicId = topicId; }
    public Integer getTotalQuestionsAnswered() { return totalQuestionsAnswered; }
    public void setTotalQuestionsAnswered(Integer totalQuestionsAnswered) { this.totalQuestionsAnswered = totalQuestionsAnswered; }
    public Integer getCorrectCount() { return correctCount; }
    public void setCorrectCount(Integer correctCount) { this.correctCount = correctCount; }
    public BigDecimal getEarnedScoreSum() { return earnedScoreSum; }
    public void setEarnedScoreSum(BigDecimal earnedScoreSum) { this.earnedScoreSum = earnedScoreSum; }
    public BigDecimal getMaxScoreSum() { return maxScoreSum; }
    public void setMaxScoreSum(BigDecimal maxScoreSum) { this.maxScoreSum = maxScoreSum; }
    public BigDecimal getMasteryPercent() { return masteryPercent; }
    public void setMasteryPercent(BigDecimal masteryPercent) { this.masteryPercent = masteryPercent; }
    public Boolean getWeak() { return weak; }
    public void setWeak(Boolean weak) { this.weak = weak; }
    public Instant getLastPracticedAt() { return lastPracticedAt; }
    public void setLastPracticedAt(Instant lastPracticedAt) { this.lastPracticedAt = lastPracticedAt; }
}
