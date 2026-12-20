package com.eduplatform.backend.exam;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface ExamQuestionRepository extends JpaRepository<ExamQuestion, Long> {
    List<ExamQuestion> findByExamIdOrderByOrderIndexAsc(Long examId);
    List<ExamQuestion> findByTopicId(Long topicId);
    void deleteByExamId(Long examId);
}
