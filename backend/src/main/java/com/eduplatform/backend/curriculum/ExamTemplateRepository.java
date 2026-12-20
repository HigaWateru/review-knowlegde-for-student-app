package com.eduplatform.backend.curriculum;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface ExamTemplateRepository extends JpaRepository<ExamTemplate, Long> {
    List<ExamTemplate> findByGradeSubjectId(Long gradeSubjectId);
}
