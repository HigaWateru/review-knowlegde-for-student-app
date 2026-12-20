package com.eduplatform.backend.exam;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface ExamRepository extends JpaRepository<Exam, Long> {
    List<Exam> findByBankTypeAndStatusOrderByPublishedAtDesc(BankType bankType, ExamStatus status);
    List<Exam> findByBankTypeAndStatusAndGradeSubjectIdOrderByPublishedAtDesc(BankType bankType, ExamStatus status, Long gradeSubjectId);
    List<Exam> findByAuthorIdOrderByUpdatedAtDesc(Long authorId);
    List<Exam> findByClassroomIdOrderByUpdatedAtDesc(Long classroomId);
    long countByBankTypeAndStatus(BankType bankType, ExamStatus status);
}
