package com.eduplatform.backend.attempt;

import com.eduplatform.backend.common.security.CurrentUser;
import com.eduplatform.backend.common.web.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/attempts")
public class AttemptController {
    private final AttemptService attemptService;

    public AttemptController(AttemptService attemptService) {
        this.attemptService = attemptService;
    }

    @PostMapping("/start")
    @PreAuthorize("hasRole('STUDENT')")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<AttemptService.AttemptSessionView> start(@AuthenticationPrincipal CurrentUser student,
                                                                @Valid @RequestBody AttemptService.StartAttemptRequest req) {
        return ApiResponse.ok(attemptService.startAttempt(student, req));
    }

    @GetMapping("/{attemptId}/session")
    @PreAuthorize("hasRole('STUDENT')")
    public ApiResponse<AttemptService.AttemptSessionView> resumeSession(@PathVariable Long attemptId,
                                                                        @AuthenticationPrincipal CurrentUser student) {
        return ApiResponse.ok(attemptService.getSession(attemptId, student));
    }

    @PutMapping("/{attemptId}/answers/{questionId}")
    @PreAuthorize("hasRole('STUDENT')")
    public ApiResponse<Void> saveAnswer(@PathVariable Long attemptId,
                                        @PathVariable Long questionId,
                                        @AuthenticationPrincipal CurrentUser student,
                                        @Valid @RequestBody AttemptService.SaveAnswerRequest req) {
        attemptService.saveAnswer(attemptId, questionId, student, req.studentAnswerPayload());
        return ApiResponse.ok();
    }

    @PostMapping("/{attemptId}/proctor-events")
    @PreAuthorize("hasRole('STUDENT')")
    public ApiResponse<Map<String, Object>> proctorEvent(@PathVariable Long attemptId,
                                                         @AuthenticationPrincipal CurrentUser student,
                                                         @Valid @RequestBody AttemptService.ProctorEventRequest req) {
        return ApiResponse.ok(attemptService.recordProctorEvent(attemptId, student, req));
    }

    @PostMapping("/{attemptId}/submit")
    @PreAuthorize("hasRole('STUDENT')")
    public ApiResponse<AttemptService.AttemptResultView> submit(@PathVariable Long attemptId,
                                                                @AuthenticationPrincipal CurrentUser student) {
        return ApiResponse.ok(attemptService.submitAttempt(attemptId, student));
    }

    @GetMapping("/{attemptId}/result")
    public ApiResponse<AttemptService.AttemptResultView> getResult(@PathVariable Long attemptId,
                                                                   @AuthenticationPrincipal CurrentUser user) {
        return ApiResponse.ok(attemptService.getResult(attemptId, user));
    }

    @GetMapping("/my")
    @PreAuthorize("hasRole('STUDENT')")
    public ApiResponse<List<AttemptService.AttemptSummaryView>> myAttempts(@AuthenticationPrincipal CurrentUser student) {
        return ApiResponse.ok(attemptService.listMyAttempts(student));
    }
}
