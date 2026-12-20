package com.eduplatform.backend.attempt;

public enum GradingStatus {
    PENDING,
    AUTO_GRADED,
    AI_QUEUED,
    AI_GRADED,
    PENDING_MANUAL_REVIEW,
    TEACHER_GRADED,
    TEACHER_OVERRIDDEN
}
