package com.eduplatform.backend.classroom;

import com.eduplatform.backend.attempt.ExamAttemptRepository;
import com.eduplatform.backend.auth.User;
import com.eduplatform.backend.auth.UserRepository;
import com.eduplatform.backend.auth.UserRole;
import com.eduplatform.backend.common.exception.BusinessException;
import com.eduplatform.backend.common.exception.ErrorCode;
import com.eduplatform.backend.common.security.CurrentUser;
import com.eduplatform.backend.common.security.OwnershipGuard;
import com.eduplatform.backend.exam.BankType;
import com.eduplatform.backend.exam.Exam;
import com.eduplatform.backend.exam.ExamMode;
import com.eduplatform.backend.exam.ExamRepository;
import com.eduplatform.backend.exam.ExamStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.*;

@Service
public class ClassroomService {
    private static final String CODE_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private final SecureRandom random = new SecureRandom();

    private final ClassroomRepository classroomRepo;
    private final ClassroomMemberRepository memberRepo;
    private final ClassroomAssignmentRepository assignmentRepo;
    private final ExamAttemptRepository attemptRepo;
    private final ExamRepository examRepo;
    private final UserRepository userRepo;
    private final OwnershipGuard ownershipGuard;

    public ClassroomService(ClassroomRepository classroomRepo,
                            ClassroomMemberRepository memberRepo,
                            ClassroomAssignmentRepository assignmentRepo,
                            ExamAttemptRepository attemptRepo,
                            ExamRepository examRepo,
                            UserRepository userRepo,
                            OwnershipGuard ownershipGuard) {
        this.classroomRepo = classroomRepo;
        this.memberRepo = memberRepo;
        this.assignmentRepo = assignmentRepo;
        this.attemptRepo = attemptRepo;
        this.examRepo = examRepo;
        this.userRepo = userRepo;
        this.ownershipGuard = ownershipGuard;
    }

    public record CreateClassroomRequest(@NotNull Long gradeSubjectId, @NotBlank String name, String schoolYear) {}
    public record UpdateClassroomRequest(String name, String schoolYear, String status) {}
    public record JoinClassroomRequest(@NotBlank String joinCode) {}
    public record AddMemberRequest(@NotBlank String usernameOrEmail) {}
    public record CreateAssignmentRequest(
            @NotNull Long examId,
            @NotBlank String title,
            @NotNull ExamMode examMode,
            Integer durationMinutes,
            Instant openAt,
            Instant dueAt,
            Integer maxAttempts,
            String solutionReleasePolicy
    ) {}

    public record ClassroomView(Long id, Long teacherId, String teacherName, Long gradeSubjectId, String name,
                                String schoolYear, String joinCode, String status, long memberCount, Instant createdAt) {}
    public record MemberView(Long studentId, String username, String fullName, String email, String status, Instant joinedAt) {}
    public record AssignmentView(Long id, Long classroomId, Long examId, String examTitle, String title,
                                 ExamMode examMode, Integer durationMinutes, Instant openAt, Instant dueAt,
                                 Integer maxAttempts, String solutionReleasePolicy, Instant createdAt) {}

    @Transactional
    public ClassroomView create(CurrentUser teacher, CreateClassroomRequest req) {
        Classroom c = new Classroom();
        c.setTeacherId(teacher.id());
        c.setGradeSubjectId(req.gradeSubjectId());
        c.setName(req.name().trim());
        c.setSchoolYear(req.schoolYear() != null && !req.schoolYear().isBlank() ? req.schoolYear().trim() : "2026-2027");
        c.setJoinCode(generateUniqueCode());
        c.setStatus("ACTIVE");
        c = classroomRepo.save(c);
        return toView(c);
    }

    @Transactional(readOnly = true)
    public List<ClassroomView> listTeaching(CurrentUser teacher) {
        return classroomRepo.findByTeacherIdOrderByCreatedAtDesc(teacher.id()).stream().map(this::toView).toList();
    }

    @Transactional(readOnly = true)
    public List<ClassroomView> listEnrolled(CurrentUser student) {
        List<ClassroomMember> memberships = memberRepo.findByStudentIdAndStatus(student.id(), "ACTIVE");
        if (memberships.isEmpty()) return List.of();
        List<Long> ids = memberships.stream().map(ClassroomMember::getClassroomId).toList();
        return classroomRepo.findAllById(ids).stream().map(this::toView).toList();
    }

    @Transactional
    public ClassroomView update(Long classroomId, CurrentUser teacher, UpdateClassroomRequest req) {
        Classroom c = ownershipGuard.requireTeachingClassroom(classroomId, teacher);
        if (req.name() != null && !req.name().isBlank()) c.setName(req.name().trim());
        if (req.schoolYear() != null && !req.schoolYear().isBlank()) c.setSchoolYear(req.schoolYear().trim());
        if (req.status() != null && (req.status().equals("ACTIVE") || req.status().equals("ARCHIVED"))) {
            c.setStatus(req.status());
        }
        return toView(classroomRepo.save(c));
    }

    @Transactional
    public void deleteAssignment(Long classroomId, Long assignmentId, CurrentUser teacher) {
        ownershipGuard.requireTeachingClassroom(classroomId, teacher);
        ClassroomAssignment a = assignmentRepo.findById(assignmentId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Không tìm thấy bài giao."));
        if (!a.getClassroomId().equals(classroomId)) {
            throw new BusinessException(ErrorCode.NOT_FOUND);
        }
        if (!attemptRepo.findByAssignmentIdOrderBySubmittedAtDesc(assignmentId).isEmpty()) {
            throw new BusinessException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Không thể xóa bài giao đã có học sinh làm bài.");
        }
        assignmentRepo.delete(a);
    }

    @Transactional
    public ClassroomView rotateCode(Long classroomId, CurrentUser teacher) {
        Classroom c = ownershipGuard.requireTeachingClassroom(classroomId, teacher);
        c.setJoinCode(generateUniqueCode());
        return toView(classroomRepo.save(c));
    }

    @Transactional
    public ClassroomView joinByCode(CurrentUser student, String joinCode) {
        Classroom c = classroomRepo.findByJoinCode(joinCode.trim().toUpperCase())
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Mã lớp không tồn tại."));
        if (!"ACTIVE".equals(c.getStatus())) {
            throw new BusinessException(ErrorCode.INVALID_STATE_TRANSITION, "Lớp học đã đóng.");
        }
        upsertActiveMember(c.getId(), student.id());
        return toView(c);
    }

    @Transactional
    public MemberView addMember(Long classroomId, CurrentUser teacher, String usernameOrEmail) {
        ownershipGuard.requireTeachingClassroom(classroomId, teacher);
        String key = usernameOrEmail.trim().toLowerCase();
        User student = userRepo.findByUsername(key)
                .or(() -> userRepo.findByEmail(key))
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Không tìm thấy học sinh."));
        if (student.getRole() != UserRole.STUDENT) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "Tài khoản này không phải Học sinh.");
        }
        ClassroomMember m = upsertActiveMember(classroomId, student.getId());
        return new MemberView(student.getId(), student.getUsername(), student.getFullName(), student.getEmail(), m.getStatus(), m.getJoinedAt());
    }

    @Transactional
    public void removeMember(Long classroomId, Long studentId, CurrentUser teacher) {
        ownershipGuard.requireTeachingClassroom(classroomId, teacher);
        ClassroomMember m = memberRepo.findByClassroomIdAndStudentId(classroomId, studentId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Học sinh không có trong lớp."));
        m.setStatus("REMOVED");
        memberRepo.save(m);
    }

    @Transactional(readOnly = true)
    public List<MemberView> listMembers(Long classroomId, CurrentUser teacher) {
        ownershipGuard.requireTeachingClassroom(classroomId, teacher);
        List<ClassroomMember> members = memberRepo.findByClassroomIdAndStatus(classroomId, "ACTIVE");
        Map<Long, User> userMap = new HashMap<>();
        userRepo.findAllById(members.stream().map(ClassroomMember::getStudentId).toList())
                .forEach(u -> userMap.put(u.getId(), u));
        return members.stream().map(m -> {
            User u = userMap.get(m.getStudentId());
            return new MemberView(m.getStudentId(),
                    u != null ? u.getUsername() : "",
                    u != null ? u.getFullName() : "",
                    u != null ? u.getEmail() : "",
                    m.getStatus(), m.getJoinedAt());
        }).toList();
    }

    @Transactional
    public AssignmentView createAssignment(Long classroomId, CurrentUser teacher, CreateAssignmentRequest req) {
        ownershipGuard.requireTeachingClassroom(classroomId, teacher);
        if (req.examMode() == ExamMode.CLOSED && (req.durationMinutes() == null || req.durationMinutes() <= 0)) {
            throw new BusinessException(ErrorCode.CLOSED_MODE_DURATION_REQUIRED);
        }
        Exam exam = examRepo.findById(req.examId())
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Không tìm thấy đề thi."));
        if (exam.getBankType() == BankType.CLASS_BANK && !exam.getAuthorId().equals(teacher.id()) && !teacher.isAdmin()) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "Bạn không thể giao đề lớp của giáo viên khác.");
        }
        if (exam.getBankType() == BankType.PUBLIC_BANK && exam.getStatus() != ExamStatus.PUBLISHED) {
            throw new BusinessException(ErrorCode.INVALID_STATE_TRANSITION, "Đề Kho chung phải được duyệt trước khi giao.");
        }
        if (exam.getBankType() == BankType.CLASS_BANK && exam.getStatus() == ExamStatus.DRAFT) {
            // Teachers have full control over CLASS_BANK exams (FR-EXM-04)
            exam.setStatus(ExamStatus.PUBLISHED);
            exam.setPublishedAt(Instant.now());
            examRepo.save(exam);
        }
        ClassroomAssignment a = new ClassroomAssignment();
        a.setClassroomId(classroomId);
        a.setExamId(exam.getId());
        a.setTitle(req.title().trim());
        a.setExamMode(req.examMode());
        a.setDurationMinutes(req.durationMinutes());
        a.setOpenAt(req.openAt());
        a.setDueAt(req.dueAt());
        a.setMaxAttempts(req.maxAttempts() != null ? req.maxAttempts() : 1);
        a.setSolutionReleasePolicy(req.solutionReleasePolicy() != null ? req.solutionReleasePolicy() : "IMMEDIATE");
        a = assignmentRepo.save(a);
        return toAssignmentView(a, exam.getTitle());
    }

    @Transactional(readOnly = true)
    public List<AssignmentView> listAssignments(Long classroomId, CurrentUser user) {
        ownershipGuard.requireEnrolledOrTeacher(classroomId, user);
        List<ClassroomAssignment> list = assignmentRepo.findByClassroomIdOrderByCreatedAtDesc(classroomId);
        Map<Long, String> examTitles = new HashMap<>();
        examRepo.findAllById(list.stream().map(ClassroomAssignment::getExamId).distinct().toList())
                .forEach(e -> examTitles.put(e.getId(), e.getTitle()));
        return list.stream().map(a -> toAssignmentView(a, examTitles.getOrDefault(a.getExamId(), ""))).toList();
    }

    private ClassroomMember upsertActiveMember(Long classroomId, Long studentId) {
        ClassroomMember m = memberRepo.findByClassroomIdAndStudentId(classroomId, studentId).orElse(null);
        if (m == null) {
            m = new ClassroomMember();
            m.setClassroomId(classroomId);
            m.setStudentId(studentId);
        }
        m.setStatus("ACTIVE");
        return memberRepo.save(m);
    }

    private String generateUniqueCode() {
        for (int attempt = 0; attempt < 20; attempt++) {
            StringBuilder sb = new StringBuilder(6);
            for (int i = 0; i < 6; i++) {
                sb.append(CODE_CHARS.charAt(random.nextInt(CODE_CHARS.length())));
            }
            String code = sb.toString();
            if (!classroomRepo.existsByJoinCode(code)) return code;
        }
        throw new IllegalStateException("Could not generate unique classroom code");
    }

    private ClassroomView toView(Classroom c) {
        String teacherName = userRepo.findById(c.getTeacherId()).map(User::getFullName).orElse("");
        long count = memberRepo.countByClassroomIdAndStatus(c.getId(), "ACTIVE");
        return new ClassroomView(c.getId(), c.getTeacherId(), teacherName, c.getGradeSubjectId(),
                c.getName(), c.getSchoolYear(), c.getJoinCode(), c.getStatus(), count, c.getCreatedAt());
    }

    private AssignmentView toAssignmentView(ClassroomAssignment a, String examTitle) {
        return new AssignmentView(a.getId(), a.getClassroomId(), a.getExamId(), examTitle, a.getTitle(),
                a.getExamMode(), a.getDurationMinutes(), a.getOpenAt(), a.getDueAt(),
                a.getMaxAttempts(), a.getSolutionReleasePolicy(), a.getCreatedAt());
    }
}
