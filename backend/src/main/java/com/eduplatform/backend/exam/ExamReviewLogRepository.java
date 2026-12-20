package com.eduplatform.backend.exam;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface ExamReviewLogRepository extends JpaRepository<ExamReviewLog, Long> {
    List<ExamReviewLog> findByExamIdOrderByCreatedAtDesc(Long examId);
}
