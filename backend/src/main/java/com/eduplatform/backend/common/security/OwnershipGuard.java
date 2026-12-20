package com.eduplatform.backend.common.security;

import com.eduplatform.backend.classroom.Classroom;
import com.eduplatform.backend.classroom.ClassroomMemberRepository;
import com.eduplatform.backend.classroom.ClassroomRepository;
import com.eduplatform.backend.common.exception.BusinessException;
import com.eduplatform.backend.common.exception.ErrorCode;
import com.eduplatform.backend.exam.Exam;
import org.springframework.stereotype.Component;

/**
 * Enforces resource-level ownership invariants (AGENTS.md §3.3, SPEC §2.3)
 * in addition to @PreAuthorize role checks.
 */
@Component
public class OwnershipGuard {
    private final ClassroomRepository classroomRepo;
    private final ClassroomMemberRepository memberRepo;

    public OwnershipGuard(ClassroomRepository classroomRepo, ClassroomMemberRepository memberRepo) {
        this.classroomRepo = classroomRepo;
        this.memberRepo = memberRepo;
    }

    public Classroom requireTeachingClassroom(Long classroomId, CurrentUser user) {
        Classroom c = classroomRepo.findById(classroomId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Không tìm thấy lớp học."));
        if (!user.isAdmin() && !c.getTeacherId().equals(user.id())) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "Bạn không phải giáo viên quản lý lớp học này.");
        }
        return c;
    }

    public void requireEnrolledOrTeacher(Long classroomId, CurrentUser user) {
        Classroom c = classroomRepo.findById(classroomId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Không tìm thấy lớp học."));
        if (user.isAdmin() || c.getTeacherId().equals(user.id())) return;
        boolean enrolled = memberRepo.existsByClassroomIdAndStudentIdAndStatus(classroomId, user.id(), "ACTIVE");
        if (!enrolled) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "Bạn không thuộc lớp học này.");
        }
    }

    public void requireExamEditable(Exam exam, CurrentUser user) {
        if (user.isAdmin()) return;
        if (!exam.getAuthorId().equals(user.id())) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "Bạn không phải người tạo đề thi này.");
        }
    }
}
