package com.eduplatform.backend.exam;

import com.eduplatform.backend.common.security.CurrentUser;
import com.eduplatform.backend.common.web.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1")
public class ExamController {
    private final ExamService examService;

    public ExamController(ExamService examService) {
        this.examService = examService;
    }

    @GetMapping("/exams/public")
    public ApiResponse<List<ExamService.ExamSummaryView>> listPublic(
            @RequestParam(required = false) Long gradeSubjectId) {
        return ApiResponse.ok(examService.listPublicPublished(gradeSubjectId));
    }

    @GetMapping("/exams/mine")
    @PreAuthorize("hasAnyRole('TEACHER','ADMIN')")
    public ApiResponse<List<ExamService.ExamSummaryView>> listMine(@AuthenticationPrincipal CurrentUser user) {
        return ApiResponse.ok(examService.listMine(user));
    }

    @GetMapping("/exams/{id}")
    @PreAuthorize("hasAnyRole('TEACHER','ADMIN')")
    public ApiResponse<ExamService.ExamDetailView> getDetail(@PathVariable Long id,
                                                             @AuthenticationPrincipal CurrentUser user) {
        return ApiResponse.ok(examService.getExamDetailForAuthorOrAdmin(id, user));
    }

    @PostMapping("/exams")
    @PreAuthorize("hasAnyRole('TEACHER','ADMIN')")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<ExamService.ExamSummaryView> create(@AuthenticationPrincipal CurrentUser user,
                                                           @Valid @RequestBody ExamService.CreateExamRequest req) {
        return ApiResponse.ok(examService.createExam(user, req));
    }

    @PostMapping("/exams/{id}/questions")
    @PreAuthorize("hasAnyRole('TEACHER','ADMIN')")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<ExamService.QuestionDetailView> addQuestion(@PathVariable Long id,
                                                                   @AuthenticationPrincipal CurrentUser user,
                                                                   @Valid @RequestBody ExamService.UpsertQuestionRequest req) {
        return ApiResponse.ok(examService.addQuestion(id, user, req));
    }

    @PutMapping("/exams/{id}/questions/{questionId}")
    @PreAuthorize("hasAnyRole('TEACHER','ADMIN')")
    public ApiResponse<ExamService.QuestionDetailView> updateQuestion(@PathVariable Long id,
                                                                      @PathVariable Long questionId,
                                                                      @AuthenticationPrincipal CurrentUser user,
                                                                      @Valid @RequestBody ExamService.UpsertQuestionRequest req) {
        return ApiResponse.ok(examService.updateQuestion(id, questionId, user, req));
    }

    @DeleteMapping("/exams/{id}/questions/{questionId}")
    @PreAuthorize("hasAnyRole('TEACHER','ADMIN')")
    public ApiResponse<Void> deleteQuestion(@PathVariable Long id,
                                            @PathVariable Long questionId,
                                            @AuthenticationPrincipal CurrentUser user) {
        examService.deleteQuestion(id, questionId, user);
        return ApiResponse.ok();
    }

    @PostMapping("/exams/{id}/publish-class")
    @PreAuthorize("hasAnyRole('TEACHER','ADMIN')")
    public ApiResponse<ExamService.ExamSummaryView> publishClass(@PathVariable Long id,
                                                                 @AuthenticationPrincipal CurrentUser user) {
        return ApiResponse.ok(examService.publishClassExam(id, user));
    }

    @PostMapping("/exams/{id}/submit-review")
    @PreAuthorize("hasAnyRole('TEACHER','ADMIN')")
    public ApiResponse<ExamService.ExamSummaryView> submitReview(@PathVariable Long id,
                                                                 @AuthenticationPrincipal CurrentUser user) {
        return ApiResponse.ok(examService.submitForReview(id, user));
    }

    @PostMapping("/exams/{id}/clone-to-class")
    @PreAuthorize("hasAnyRole('TEACHER','ADMIN')")
    public ApiResponse<ExamService.ExamSummaryView> cloneToClass(@PathVariable Long id,
                                                                 @RequestParam Long classroomId,
                                                                 @AuthenticationPrincipal CurrentUser user) {
        return ApiResponse.ok(examService.cloneToClass(id, classroomId, user));
    }

    @GetMapping("/admin/exams/review-queue")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<List<ExamService.ExamSummaryView>> reviewQueue() {
        return ApiResponse.ok(examService.listReviewQueue());
    }

    @PostMapping("/admin/exams/{id}/approve")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<ExamService.ExamSummaryView> approve(@PathVariable Long id,
                                                            @AuthenticationPrincipal CurrentUser admin,
                                                            @RequestBody(required = false) ExamService.ReviewDecisionRequest req) {
        return ApiResponse.ok(examService.approvePublicExam(id, admin, req != null ? req.comment() : null));
    }

    @PostMapping("/admin/exams/{id}/reject")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<ExamService.ExamSummaryView> reject(@PathVariable Long id,
                                                           @AuthenticationPrincipal CurrentUser admin,
                                                           @RequestBody ExamService.ReviewDecisionRequest req) {
        return ApiResponse.ok(examService.rejectPublicExam(id, admin, req != null ? req.comment() : null));
    }

    @PostMapping("/exams/{id}/withdraw-review")
    @PreAuthorize("hasAnyRole('TEACHER','ADMIN')")
    public ApiResponse<ExamService.ExamSummaryView> withdrawReview(@PathVariable Long id,
                                                                   @AuthenticationPrincipal CurrentUser user) {
        return ApiResponse.ok(examService.withdrawReview(id, user));
    }

    @PostMapping("/admin/exams/{id}/archive")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<ExamService.ExamSummaryView> archive(@PathVariable Long id,
                                                            @AuthenticationPrincipal CurrentUser admin,
                                                            @RequestBody(required = false) ExamService.ReviewDecisionRequest req) {
        return ApiResponse.ok(examService.archivePublicExam(id, admin, req != null ? req.comment() : null));
    }
}
