package com.eduplatform.backend.attempt;

import org.springframework.data.jpa.repository.JpaRepository;
import java.time.Instant;
import java.util.List;

public interface ExamAttemptRepository extends JpaRepository<ExamAttempt, Long> {
    List<ExamAttempt> findByStudentIdOrderByServerStartedAtDesc(Long studentId);
    List<ExamAttempt> findByAssignmentIdOrderBySubmittedAtDesc(Long assignmentId);
    List<ExamAttempt> findByStatusAndServerDeadlineAtBefore(AttemptStatus status, Instant cutoff);
    long countByStudentIdAndAssignmentId(Long studentId, Long assignmentId);
    long countByStudentIdAndExamIdAndAssignmentIdIsNull(Long studentId, Long examId);
    long countByStatus(AttemptStatus status);
    java.util.Optional<ExamAttempt> findFirstByStudentIdAndAssignmentIdAndStatus(Long studentId, Long assignmentId, AttemptStatus status);
}
