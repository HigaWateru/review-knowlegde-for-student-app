-- V5: Expand-only performance indexes for production queries (AGENTS.md §4.3)
-- Safe for blue/green or auto-rollback deployments: adds indexes only, never drops/renames columns.

CREATE INDEX idx_exams_pub_filter
    ON exams (bank_type, status, grade_subject_id, semester);

CREATE INDEX idx_aa_attempt_status
    ON attempt_answers (attempt_id, grading_status);

CREATE INDEX idx_ai_jobs_status_created
    ON ai_grading_jobs (status, created_at);
