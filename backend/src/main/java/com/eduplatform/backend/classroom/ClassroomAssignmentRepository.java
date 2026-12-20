package com.eduplatform.backend.classroom;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface ClassroomAssignmentRepository extends JpaRepository<ClassroomAssignment, Long> {
    List<ClassroomAssignment> findByClassroomIdOrderByCreatedAtDesc(Long classroomId);
}
