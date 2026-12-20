-- V3: Exam Attempts, Answers, Proctoring, AI Grading Queue, Quota & Topic Mastery (SPEC §4.3)

CREATE TABLE exam_attempts (
    id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
    student_id BIGINT UNSIGNED NOT NULL,
    exam_id BIGINT UNSIGNED NOT NULL,
    assignment_id BIGINT UNSIGNED NULL,
    exam_version_snapshot INT NOT NULL DEFAULT 1,
    exam_mode ENUM('OPEN','CLOSED') NOT NULL,
    duration_minutes INT NULL,
    server_started_at DATETIME(3) NOT NULL,
    server_deadline_at DATETIME(3) NULL,
    submitted_at DATETIME(3) NULL,
    status ENUM('IN_PROGRESS','SUBMITTED','AUTO_SUBMITTED','GRADING','GRADED') NOT NULL DEFAULT 'IN_PROGRESS',
    auto_score DECIMAL(5,2) NOT NULL DEFAULT 0.00,
    manual_or_ai_score DECIMAL(5,2) NOT NULL DEFAULT 0.00,
    total_score DECIMAL(5,2) NOT NULL DEFAULT 0.00,
    max_score DECIMAL(5,2) NOT NULL DEFAULT 0.00,
    violation_count INT NOT NULL DEFAULT 0,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    INDEX idx_attempt_student_exam (student_id, exam_id),
    INDEX idx_attempt_assignment (assignment_id),
    INDEX idx_attempt_deadline (status, server_deadline_at),
    CONSTRAINT fk_attempt_student FOREIGN KEY (student_id) REFERENCES users(id),
    CONSTRAINT fk_attempt_exam FOREIGN KEY (exam_id) REFERENCES exams(id),
    CONSTRAINT fk_attempt_assignment FOREIGN KEY (assignment_id) REFERENCES classroom_assignments(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE attempt_answers (
    id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
    attempt_id BIGINT UNSIGNED NOT NULL,
    question_id BIGINT UNSIGNED NOT NULL,
    topic_id BIGINT UNSIGNED NOT NULL,
    order_index INT NOT NULL DEFAULT 1,
    question_snapshot JSON NOT NULL,
    student_answer_payload JSON NULL,
    grading_status ENUM('PENDING','AUTO_GRADED','AI_QUEUED','AI_GRADED','PENDING_MANUAL_REVIEW','TEACHER_GRADED','TEACHER_OVERRIDDEN') NOT NULL DEFAULT 'PENDING',
    awarded_score DECIMAL(5,2) NULL,
    is_correct BOOLEAN NULL,
    ai_feedback TEXT NULL,
    ai_confidence DECIMAL(4,3) NULL,
    teacher_feedback TEXT NULL,
    graded_by BIGINT UNSIGNED NULL,
    graded_at DATETIME(3) NULL,
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    UNIQUE KEY uk_attempt_question (attempt_id, question_id),
    INDEX idx_aa_grading_status (grading_status),
    CONSTRAINT fk_aa_attempt FOREIGN KEY (attempt_id) REFERENCES exam_attempts(id) ON DELETE CASCADE,
    CONSTRAINT fk_aa_question FOREIGN KEY (question_id) REFERENCES exam_questions(id),
    CONSTRAINT fk_aa_topic FOREIGN KEY (topic_id) REFERENCES topics(id),
    CONSTRAINT fk_aa_grader FOREIGN KEY (graded_by) REFERENCES users(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE proctor_events (
    id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
    attempt_id BIGINT UNSIGNED NOT NULL,
    event_type ENUM('TAB_HIDDEN','WINDOW_BLUR','APP_BACKGROUNDED') NOT NULL,
    occurred_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    duration_ms INT NULL,
    client_platform ENUM('WEB','ANDROID','IOS') NOT NULL DEFAULT 'WEB',
    metadata JSON NULL,
    INDEX idx_proctor_attempt (attempt_id, occurred_at),
    CONSTRAINT fk_proctor_attempt FOREIGN KEY (attempt_id) REFERENCES exam_attempts(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE ai_grading_jobs (
    id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
    attempt_answer_id BIGINT UNSIGNED NOT NULL,
    status ENUM('PENDING','PROCESSING','SUCCEEDED','FAILED','FALLBACK_MANUAL') NOT NULL DEFAULT 'PENDING',
    retry_count TINYINT UNSIGNED NOT NULL DEFAULT 0,
    next_retry_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    provider_name VARCHAR(60) NULL,
    tokens_used INT NOT NULL DEFAULT 0,
    error_message TEXT NULL,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    UNIQUE KEY uk_ai_job_answer (attempt_answer_id),
    INDEX idx_ai_jobs_pending (status, next_retry_at),
    CONSTRAINT fk_ai_job_answer FOREIGN KEY (attempt_answer_id) REFERENCES attempt_answers(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE ai_quota_configs (
    id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
    scope_type ENUM('SYSTEM','TEACHER') NOT NULL,
    scope_id BIGINT UNSIGNED NOT NULL DEFAULT 0,
    daily_limit INT NOT NULL DEFAULT 500,
    monthly_limit INT NOT NULL DEFAULT 10000,
    used_today INT NOT NULL DEFAULT 0,
    used_month INT NOT NULL DEFAULT 0,
    last_reset_date DATE NOT NULL,
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    UNIQUE KEY uk_ai_quota_scope (scope_type, scope_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE student_topic_mastery (
    id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
    student_id BIGINT UNSIGNED NOT NULL,
    topic_id BIGINT UNSIGNED NOT NULL,
    total_questions_answered INT NOT NULL DEFAULT 0,
    correct_count INT NOT NULL DEFAULT 0,
    earned_score_sum DECIMAL(8,2) NOT NULL DEFAULT 0.00,
    max_score_sum DECIMAL(8,2) NOT NULL DEFAULT 0.00,
    mastery_percent DECIMAL(5,2) NOT NULL DEFAULT 0.00,
    is_weak BOOLEAN NOT NULL DEFAULT FALSE,
    last_practiced_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    UNIQUE KEY uk_student_topic (student_id, topic_id),
    INDEX idx_stm_weak (student_id, is_weak),
    CONSTRAINT fk_stm_student FOREIGN KEY (student_id) REFERENCES users(id),
    CONSTRAINT fk_stm_topic FOREIGN KEY (topic_id) REFERENCES topics(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
