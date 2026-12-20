package com.eduplatform.backend.exam;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "exam_questions")
public class ExamQuestion {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "exam_id", nullable = false)
    private Long examId;

    @Column(name = "topic_id", nullable = false)
    private Long topicId;

    @Column(name = "order_index", nullable = false)
    private Integer orderIndex = 1;

    @Enumerated(EnumType.STRING)
    @Column(name = "question_type", nullable = false, columnDefinition = "ENUM('SINGLE_CHOICE','TRUE_FALSE','MATCHING','FILL_IN_BLANK','SHORT_ANSWER','ESSAY')")
    private QuestionType questionType;

    @Column(nullable = false, columnDefinition = "ENUM('EASY','MEDIUM','HARD','ADVANCED')")
    private String difficulty = "EASY";

    @Column(name = "max_score", nullable = false, precision = 5, scale = 2)
    private BigDecimal maxScore = BigDecimal.ONE;

    @Enumerated(EnumType.STRING)
    @Column(name = "grading_mode", nullable = false, columnDefinition = "ENUM('AUTO_RULE','MANUAL','AI_ASSISTED')")
    private GradingMode gradingMode = GradingMode.AUTO_RULE;

    @Column(name = "prompt_text", columnDefinition = "TEXT", nullable = false)
    private String promptText;

    @Column(name = "prompt_media_urls", columnDefinition = "JSON")
    private String promptMediaUrls;

    @Column(name = "question_payload", columnDefinition = "JSON")
    private String questionPayload;

    @Column(name = "answer_key", columnDefinition = "JSON")
    private String answerKey;

    @Column(name = "reference_answer", columnDefinition = "TEXT")
    private String referenceAnswer;

    @Column(name = "reference_media_urls", columnDefinition = "JSON")
    private String referenceMediaUrls;

    @Column(name = "grading_rubric", columnDefinition = "JSON")
    private String gradingRubric;

    @Column(name = "solution_explanation", columnDefinition = "TEXT")
    private String solutionExplanation;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist void onCreate() { Instant now = Instant.now(); createdAt = now; updatedAt = now; }
    @PreUpdate void onUpdate() { updatedAt = Instant.now(); }

    public Long getId() { return id; }
    public Long getExamId() { return examId; }
    public void setExamId(Long examId) { this.examId = examId; }
    public Long getTopicId() { return topicId; }
    public void setTopicId(Long topicId) { this.topicId = topicId; }
    public Integer getOrderIndex() { return orderIndex; }
    public void setOrderIndex(Integer orderIndex) { this.orderIndex = orderIndex; }
    public QuestionType getQuestionType() { return questionType; }
    public void setQuestionType(QuestionType questionType) { this.questionType = questionType; }
    public String getDifficulty() { return difficulty; }
    public void setDifficulty(String difficulty) { this.difficulty = difficulty; }
    public BigDecimal getMaxScore() { return maxScore; }
    public void setMaxScore(BigDecimal maxScore) { this.maxScore = maxScore; }
    public GradingMode getGradingMode() { return gradingMode; }
    public void setGradingMode(GradingMode gradingMode) { this.gradingMode = gradingMode; }
    public String getPromptText() { return promptText; }
    public void setPromptText(String promptText) { this.promptText = promptText; }
    public String getPromptMediaUrls() { return promptMediaUrls; }
    public void setPromptMediaUrls(String promptMediaUrls) { this.promptMediaUrls = promptMediaUrls; }
    public String getQuestionPayload() { return questionPayload; }
    public void setQuestionPayload(String questionPayload) { this.questionPayload = questionPayload; }
    public String getAnswerKey() { return answerKey; }
    public void setAnswerKey(String answerKey) { this.answerKey = answerKey; }
    public String getReferenceAnswer() { return referenceAnswer; }
    public void setReferenceAnswer(String referenceAnswer) { this.referenceAnswer = referenceAnswer; }
    public String getReferenceMediaUrls() { return referenceMediaUrls; }
    public void setReferenceMediaUrls(String referenceMediaUrls) { this.referenceMediaUrls = referenceMediaUrls; }
    public String getGradingRubric() { return gradingRubric; }
    public void setGradingRubric(String gradingRubric) { this.gradingRubric = gradingRubric; }
    public String getSolutionExplanation() { return solutionExplanation; }
    public void setSolutionExplanation(String solutionExplanation) { this.solutionExplanation = solutionExplanation; }
}
