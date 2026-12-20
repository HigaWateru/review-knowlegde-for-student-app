package com.eduplatform.backend.classroom;

import com.eduplatform.backend.common.security.CurrentUser;
import com.eduplatform.backend.common.web.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/classrooms")
public class ClassroomController {
    private final ClassroomService classroomService;

    public ClassroomController(ClassroomService classroomService) {
        this.classroomService = classroomService;
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('TEACHER','ADMIN')")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<ClassroomService.ClassroomView> create(@AuthenticationPrincipal CurrentUser user,
                                                              @Valid @RequestBody ClassroomService.CreateClassroomRequest req) {
        return ApiResponse.ok(classroomService.create(user, req));
    }

    @GetMapping("/teaching")
    @PreAuthorize("hasAnyRole('TEACHER','ADMIN')")
    public ApiResponse<List<ClassroomService.ClassroomView>> listTeaching(@AuthenticationPrincipal CurrentUser user) {
        return ApiResponse.ok(classroomService.listTeaching(user));
    }

    @GetMapping("/enrolled")
    @PreAuthorize("hasRole('STUDENT')")
    public ApiResponse<List<ClassroomService.ClassroomView>> listEnrolled(@AuthenticationPrincipal CurrentUser user) {
        return ApiResponse.ok(classroomService.listEnrolled(user));
    }

    @PatchMapping("/{id}")
    @PreAuthorize("hasAnyRole('TEACHER','ADMIN')")
    public ApiResponse<ClassroomService.ClassroomView> update(@PathVariable Long id,
                                                              @AuthenticationPrincipal CurrentUser user,
                                                              @RequestBody ClassroomService.UpdateClassroomRequest req) {
        return ApiResponse.ok(classroomService.update(id, user, req));
    }

    @PostMapping("/{id}/rotate-code")
    @PreAuthorize("hasAnyRole('TEACHER','ADMIN')")
    public ApiResponse<ClassroomService.ClassroomView> rotateCode(@PathVariable Long id,
                                                                  @AuthenticationPrincipal CurrentUser user) {
        return ApiResponse.ok(classroomService.rotateCode(id, user));
    }

    @PostMapping("/join")
    @PreAuthorize("hasRole('STUDENT')")
    public ApiResponse<ClassroomService.ClassroomView> join(@AuthenticationPrincipal CurrentUser user,
                                                            @Valid @RequestBody ClassroomService.JoinClassroomRequest req) {
        return ApiResponse.ok(classroomService.joinByCode(user, req.joinCode()));
    }

    @GetMapping("/{id}/members")
    @PreAuthorize("hasAnyRole('TEACHER','ADMIN')")
    public ApiResponse<List<ClassroomService.MemberView>> listMembers(@PathVariable Long id,
                                                                      @AuthenticationPrincipal CurrentUser user) {
        return ApiResponse.ok(classroomService.listMembers(id, user));
    }

    @PostMapping("/{id}/members")
    @PreAuthorize("hasAnyRole('TEACHER','ADMIN')")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<ClassroomService.MemberView> addMember(@PathVariable Long id,
                                                              @AuthenticationPrincipal CurrentUser user,
                                                              @Valid @RequestBody ClassroomService.AddMemberRequest req) {
        return ApiResponse.ok(classroomService.addMember(id, user, req.usernameOrEmail()));
    }

    @DeleteMapping("/{id}/members/{studentId}")
    @PreAuthorize("hasAnyRole('TEACHER','ADMIN')")
    public ApiResponse<Void> removeMember(@PathVariable Long id,
                                          @PathVariable Long studentId,
                                          @AuthenticationPrincipal CurrentUser user) {
        classroomService.removeMember(id, studentId, user);
        return ApiResponse.ok();
    }

    @PostMapping("/{id}/assignments")
    @PreAuthorize("hasAnyRole('TEACHER','ADMIN')")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<ClassroomService.AssignmentView> createAssignment(
            @PathVariable Long id,
            @AuthenticationPrincipal CurrentUser user,
            @Valid @RequestBody ClassroomService.CreateAssignmentRequest req) {
        return ApiResponse.ok(classroomService.createAssignment(id, user, req));
    }

    @GetMapping("/{id}/assignments")
    public ApiResponse<List<ClassroomService.AssignmentView>> listAssignments(
            @PathVariable Long id,
            @AuthenticationPrincipal CurrentUser user) {
        return ApiResponse.ok(classroomService.listAssignments(id, user));
    }

    @DeleteMapping("/{id}/assignments/{assignmentId}")
    @PreAuthorize("hasAnyRole('TEACHER','ADMIN')")
    public ApiResponse<Void> deleteAssignment(@PathVariable Long id,
                                              @PathVariable Long assignmentId,
                                              @AuthenticationPrincipal CurrentUser user) {
        classroomService.deleteAssignment(id, assignmentId, user);
        return ApiResponse.ok();
    }
}
