-- V2: Classrooms, Exams, Questions, Review Logs & Assignments (SPEC §4.3)

CREATE TABLE classrooms (
    id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
    teacher_id BIGINT UNSIGNED NOT NULL,
    grade_subject_id BIGINT UNSIGNED NOT NULL,
    name VARCHAR(150) NOT NULL,
    school_year VARCHAR(20) NOT NULL,
    join_code VARCHAR(10) NOT NULL,
    status ENUM('ACTIVE','ARCHIVED') NOT NULL DEFAULT 'ACTIVE',
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    UNIQUE KEY uk_classrooms_join_code (join_code),
    INDEX idx_classrooms_teacher (teacher_id),
    CONSTRAINT fk_classrooms_teacher FOREIGN KEY (teacher_id) REFERENCES users(id),
    CONSTRAINT fk_classrooms_gs FOREIGN KEY (grade_subject_id) REFERENCES grade_subjects(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE classroom_members (
    id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
    classroom_id BIGINT UNSIGNED NOT NULL,
    student_id BIGINT UNSIGNED NOT NULL,
    status ENUM('ACTIVE','REMOVED') NOT NULL DEFAULT 'ACTIVE',
    joined_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    UNIQUE KEY uk_classroom_member (classroom_id, student_id),
    INDEX idx_cm_student (student_id),
    CONSTRAINT fk_cm_classroom FOREIGN KEY (classroom_id) REFERENCES classrooms(id),
    CONSTRAINT fk_cm_student FOREIGN KEY (student_id) REFERENCES users(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE exams (
    id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
    author_id BIGINT UNSIGNED NOT NULL,
    grade_subject_id BIGINT UNSIGNED NOT NULL,
    chapter_id BIGINT UNSIGNED NULL,
    template_id BIGINT UNSIGNED NULL,
    bank_type ENUM('PUBLIC_BANK','CLASS_BANK') NOT NULL,
    classroom_id BIGINT UNSIGNED NULL,
    title VARCHAR(250) NOT NULL,
    description TEXT NULL,
    semester TINYINT UNSIGNED NULL,
    exam_type ENUM('TOPIC_PRACTICE','MIDTERM','FINAL','MOCK_EXAM') NOT NULL DEFAULT 'TOPIC_PRACTICE',
    default_duration_minutes INT NOT NULL DEFAULT 45,
    total_score DECIMAL(5,2) NOT NULL DEFAULT 0.00,
    status ENUM('DRAFT','PENDING_REVIEW','PUBLISHED','REJECTED','ARCHIVED') NOT NULL DEFAULT 'DRAFT',
    version_no INT NOT NULL DEFAULT 1,
    parent_exam_id BIGINT UNSIGNED NULL,
    published_at DATETIME(3) NULL,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    INDEX idx_exams_bank_status (bank_type, status, grade_subject_id),
    INDEX idx_exams_author (author_id),
    INDEX idx_exams_classroom (classroom_id),
    CONSTRAINT fk_exams_author FOREIGN KEY (author_id) REFERENCES users(id),
    CONSTRAINT fk_exams_gs FOREIGN KEY (grade_subject_id) REFERENCES grade_subjects(id),
    CONSTRAINT fk_exams_chapter FOREIGN KEY (chapter_id) REFERENCES chapters(id),
    CONSTRAINT fk_exams_template FOREIGN KEY (template_id) REFERENCES exam_templates(id),
    CONSTRAINT fk_exams_classroom FOREIGN KEY (classroom_id) REFERENCES classrooms(id),
    CONSTRAINT fk_exams_parent FOREIGN KEY (parent_exam_id) REFERENCES exams(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE exam_questions (
    id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
    exam_id BIGINT UNSIGNED NOT NULL,
    topic_id BIGINT UNSIGNED NOT NULL,
    order_index INT NOT NULL DEFAULT 1,
    question_type ENUM('SINGLE_CHOICE','TRUE_FALSE','MATCHING','FILL_IN_BLANK','SHORT_ANSWER','ESSAY') NOT NULL,
    difficulty ENUM('EASY','MEDIUM','HARD','ADVANCED') NOT NULL DEFAULT 'EASY',
    max_score DECIMAL(5,2) NOT NULL DEFAULT 1.00,
    grading_mode ENUM('AUTO_RULE','MANUAL','AI_ASSISTED') NOT NULL DEFAULT 'AUTO_RULE',
    prompt_text TEXT NOT NULL,
    prompt_media_urls JSON NULL,
    question_payload JSON NULL,
    answer_key JSON NULL,
    reference_answer TEXT NULL,
    reference_media_urls JSON NULL,
    grading_rubric JSON NULL,
    solution_explanation TEXT NULL,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    INDEX idx_eq_exam_order (exam_id, order_index),
    INDEX idx_eq_topic (topic_id),
    CONSTRAINT fk_eq_exam FOREIGN KEY (exam_id) REFERENCES exams(id) ON DELETE CASCADE,
    CONSTRAINT fk_eq_topic FOREIGN KEY (topic_id) REFERENCES topics(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE exam_review_logs (
    id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
    exam_id BIGINT UNSIGNED NOT NULL,
    actor_id BIGINT UNSIGNED NOT NULL,
    from_status ENUM('DRAFT','PENDING_REVIEW','PUBLISHED','REJECTED','ARCHIVED') NOT NULL,
    to_status ENUM('DRAFT','PENDING_REVIEW','PUBLISHED','REJECTED','ARCHIVED') NOT NULL,
    comment TEXT NULL,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    INDEX idx_erl_exam (exam_id, created_at),
    CONSTRAINT fk_erl_exam FOREIGN KEY (exam_id) REFERENCES exams(id),
    CONSTRAINT fk_erl_actor FOREIGN KEY (actor_id) REFERENCES users(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE classroom_assignments (
    id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
    classroom_id BIGINT UNSIGNED NOT NULL,
    exam_id BIGINT UNSIGNED NOT NULL,
    title VARCHAR(250) NOT NULL,
    exam_mode ENUM('OPEN','CLOSED') NOT NULL,
    duration_minutes INT NULL,
    open_at DATETIME(3) NULL,
    due_at DATETIME(3) NULL,
    max_attempts TINYINT UNSIGNED NOT NULL DEFAULT 1,
    solution_release_policy ENUM('IMMEDIATE','AFTER_DUE_DATE') NOT NULL DEFAULT 'IMMEDIATE',
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    INDEX idx_ca_classroom (classroom_id),
    CONSTRAINT fk_ca_classroom FOREIGN KEY (classroom_id) REFERENCES classrooms(id),
    CONSTRAINT fk_ca_exam FOREIGN KEY (exam_id) REFERENCES exams(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
