package com.eduplatform.backend.curriculum;

import com.eduplatform.backend.common.web.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1")
public class CurriculumController {
    private final CurriculumService curriculumService;

    public CurriculumController(CurriculumService curriculumService) {
        this.curriculumService = curriculumService;
    }

    @GetMapping("/curriculum/grades")
    public ApiResponse<List<CurriculumService.GradeView>> listActiveGrades() {
        return ApiResponse.ok(curriculumService.listGrades(false));
    }

    @GetMapping("/curriculum/grade-subjects/{gradeSubjectId}/tree")
    public ApiResponse<List<CurriculumService.ChapterTreeView>> getTree(@PathVariable Long gradeSubjectId) {
        return ApiResponse.ok(curriculumService.getTree(gradeSubjectId));
    }

    @GetMapping("/curriculum/exam-templates")
    public ApiResponse<List<CurriculumService.ExamTemplateView>> listTemplates(
            @RequestParam(required = false) Long gradeSubjectId) {
        return ApiResponse.ok(curriculumService.listTemplates(gradeSubjectId));
    }

    @GetMapping("/admin/curriculum/grades")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<List<CurriculumService.GradeView>> listAllGrades() {
        return ApiResponse.ok(curriculumService.listGrades(true));
    }

    @PatchMapping("/admin/curriculum/grades/{gradeId}")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<CurriculumService.GradeView> toggleGrade(@PathVariable Long gradeId,
                                                                @Valid @RequestBody CurriculumService.ToggleActiveRequest req) {
        return ApiResponse.ok(curriculumService.toggleGrade(gradeId, req.active()));
    }

    @PostMapping("/admin/curriculum/chapters")
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<CurriculumService.ChapterTreeView> createChapter(
            @Valid @RequestBody CurriculumService.CreateChapterRequest req) {
        return ApiResponse.ok(curriculumService.createChapter(req));
    }

    @PostMapping("/admin/curriculum/topics")
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<CurriculumService.TopicView> createTopic(
            @Valid @RequestBody CurriculumService.CreateTopicRequest req) {
        return ApiResponse.ok(curriculumService.createTopic(req));
    }

    @PostMapping("/admin/curriculum/exam-templates")
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<CurriculumService.ExamTemplateView> createTemplate(
            @Valid @RequestBody CurriculumService.CreateTemplateRequest req) {
        return ApiResponse.ok(curriculumService.createTemplate(req));
    }
}
