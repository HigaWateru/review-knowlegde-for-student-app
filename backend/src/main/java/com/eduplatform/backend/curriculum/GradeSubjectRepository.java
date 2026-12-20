package com.eduplatform.backend.curriculum;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface GradeSubjectRepository extends JpaRepository<GradeSubject, Long> {
    List<GradeSubject> findByActiveTrue();
    Optional<GradeSubject> findByGradeIdAndSubjectId(Long gradeId, Long subjectId);
}
