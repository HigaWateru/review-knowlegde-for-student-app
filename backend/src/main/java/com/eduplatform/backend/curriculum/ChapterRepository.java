package com.eduplatform.backend.curriculum;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface ChapterRepository extends JpaRepository<Chapter, Long> {
    List<Chapter> findByGradeSubjectIdOrderBySemesterAscOrderIndexAsc(Long gradeSubjectId);
}
