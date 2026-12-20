package com.eduplatform.backend.grading;

import org.springframework.data.jpa.repository.JpaRepository;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface AiGradingJobRepository extends JpaRepository<AiGradingJob, Long> {
    Optional<AiGradingJob> findByAttemptAnswerId(Long attemptAnswerId);
    List<AiGradingJob> findTop20ByStatusAndNextRetryAtLessThanEqualOrderByCreatedAtAsc(String status, Instant now);
    List<AiGradingJob> findTop50ByOrderByCreatedAtDesc();
    long countByStatus(String status);
}
