package com.eduplatform.backend.classroom;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface ClassroomMemberRepository extends JpaRepository<ClassroomMember, Long> {
    List<ClassroomMember> findByClassroomIdAndStatus(Long classroomId, String status);
    List<ClassroomMember> findByStudentIdAndStatus(Long studentId, String status);
    Optional<ClassroomMember> findByClassroomIdAndStudentId(Long classroomId, Long studentId);
    boolean existsByClassroomIdAndStudentIdAndStatus(Long classroomId, Long studentId, String status);
    long countByClassroomIdAndStatus(Long classroomId, String status);
}
