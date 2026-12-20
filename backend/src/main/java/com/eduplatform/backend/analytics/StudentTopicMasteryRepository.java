package com.eduplatform.backend.analytics;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface StudentTopicMasteryRepository extends JpaRepository<StudentTopicMastery, Long> {
    List<StudentTopicMastery> findByStudentIdOrderByMasteryPercentAsc(Long studentId);
    List<StudentTopicMastery> findByStudentIdAndWeakTrueOrderByMasteryPercentAsc(Long studentId);
    Optional<StudentTopicMastery> findByStudentIdAndTopicId(Long studentId, Long topicId);
}
