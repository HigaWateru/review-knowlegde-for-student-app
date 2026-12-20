package com.eduplatform.backend;

import com.eduplatform.backend.attempt.AttemptStatus;
import com.eduplatform.backend.attempt.ExamAttempt;
import com.eduplatform.backend.attempt.ExamAttemptRepository;
import com.eduplatform.backend.auth.User;
import com.eduplatform.backend.auth.UserRepository;
import com.eduplatform.backend.auth.UserRole;
import com.eduplatform.backend.auth.UserStatus;
import com.eduplatform.backend.curriculum.ChapterRepository;
import com.eduplatform.backend.curriculum.GradeRepository;
import com.eduplatform.backend.curriculum.GradeSubjectRepository;
import com.eduplatform.backend.curriculum.SubjectRepository;
import com.eduplatform.backend.curriculum.TopicRepository;
import com.eduplatform.backend.exam.ExamReviewLogRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Security (IDOR, locked users, password change/logout, presigned upload validation)
 * and domain edge cases (OPEN proctoring disabled, CLOSED expired auto-submit,
 * AFTER_DUE_DATE solution masking, resume in-progress session, review withdraw/archive).
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class SecurityAndEdgeCasesIntegrationTest {
    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper om;
    @Autowired UserRepository userRepo;
    @Autowired PasswordEncoder passwordEncoder;
    @Autowired GradeRepository gradeRepo;
    @Autowired SubjectRepository subjectRepo;
    @Autowired GradeSubjectRepository gsRepo;
    @Autowired ChapterRepository chapterRepo;
    @Autowired TopicRepository topicRepo;
    @Autowired ExamAttemptRepository attemptRepo;
    @Autowired ExamReviewLogRepository reviewLogRepo;

    private String adminToken;
    private Long gs6Id;
    private Long topicId;

    @BeforeEach
    void init() throws Exception {
        if (userRepo.findByUsername("sec_admin").isEmpty()) {
            User a = new User();
            a.setUsername("sec_admin");
            a.setEmail("sec_admin@test.local");
            a.setPasswordHash(passwordEncoder.encode("Admin@123"));
            a.setFullName("Sec Admin");
            a.setRole(UserRole.ADMIN);
            a.setStatus(UserStatus.ACTIVE);
            userRepo.save(a);
        }
        adminToken = login("sec_admin", "Admin@123");
        var g6 = gradeRepo.findByLevelNumber(6).orElseThrow();
        var math = subjectRepo.findByCode("MATH").orElseThrow();
        gs6Id = gsRepo.findByGradeIdAndSubjectId(g6.getId(), math.getId()).orElseThrow().getId();
        var ch = chapterRepo.findByGradeSubjectIdOrderBySemesterAscOrderIndexAsc(gs6Id).get(0);
        topicId = topicRepo.findByChapterIdOrderByOrderIndexAsc(ch.getId()).get(0).getId();
    }

    @Test
    void enforcesOwnershipLockedUsersPasswordChangeAndEdgeCases() throws Exception {
        // 1. Admin creates Teacher A, Teacher B, Student A, Student B directly ACTIVE
        long teacherAId = adminCreate("sec_ta", "sec_ta@test.local", "Pass@123", "GV A", "TEACHER");
        adminCreate("sec_tb", "sec_tb@test.local", "Pass@123", "GV B", "TEACHER");
        long studentAId = adminCreate("sec_sa", "sec_sa@test.local", "Pass@123", "HS A", "STUDENT");
        adminCreate("sec_sb", "sec_sb@test.local", "Pass@123", "HS B", "STUDENT");

        String tokenTA = login("sec_ta", "Pass@123");
        String tokenTB = login("sec_tb", "Pass@123");
        String tokenSA = login("sec_sa", "Pass@123");
        String tokenSB = login("sec_sb", "Pass@123");

        // 2. Teacher A creates classroom + exam + CLOSED assignment (AFTER_DUE_DATE)
        JsonNode cls = postJson("/api/v1/classrooms", tokenTA, Map.of(
                "gradeSubjectId", gs6Id, "name", "Sec Class A")).path("data");
        long clsId = cls.path("id").asLong();
        String code = cls.path("joinCode").asText();

        postJson("/api/v1/classrooms/join", tokenSA, Map.of("joinCode", code));

        long examId = postJson("/api/v1/exams", tokenTA, Map.of(
                "gradeSubjectId", gs6Id, "bankType", "CLASS_BANK", "classroomId", clsId,
                "title", "Đề bảo mật A")).path("data").path("id").asLong();
        long q1Id = postJson("/api/v1/exams/" + examId + "/questions", tokenTA, Map.of(
                "topicId", topicId, "orderIndex", 1, "questionType", "SINGLE_CHOICE",
                "maxScore", 10.0, "promptText", "1+1=?",
                "answerKey", Map.of("correctOption", "B"),
                "solutionExplanation", "Lời giải sau hạn nộp")).path("data").path("id").asLong();

        // IDOR: Teacher B cannot view/modify Teacher A's classroom or exam
        mockMvc.perform(get("/api/v1/classrooms/" + clsId + "/members")
                        .header("Authorization", "Bearer " + tokenTB))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/exams/" + examId)
                        .header("Authorization", "Bearer " + tokenTB))
                .andExpect(status().isForbidden());

        // Student B (not enrolled) cannot list assignments or start assignment
        long closedAssignId = postJson("/api/v1/classrooms/" + clsId + "/assignments", tokenTA, Map.of(
                "examId", examId, "title", "Kiểm tra sau hạn", "examMode", "CLOSED",
                "durationMinutes", 10, "dueAt", Instant.now().plusSeconds(7200).toString(),
                "maxAttempts", 1, "solutionReleasePolicy", "AFTER_DUE_DATE")).path("data").path("id").asLong();
        mockMvc.perform(get("/api/v1/classrooms/" + clsId + "/assignments")
                        .header("Authorization", "Bearer " + tokenSB))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/attempts/start")
                        .header("Authorization", "Bearer " + tokenSB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(om.writeValueAsString(Map.of("assignmentId", closedAssignId))))
                .andExpect(status().isForbidden());

        // 3. Resume in-progress attempt returns SAME attemptId without consuming maxAttempts=1
        long attemptId = postJson("/api/v1/attempts/start", tokenSA, Map.of("assignmentId", closedAssignId))
                .path("data").path("attemptId").asLong();
        long resumedId = postJson("/api/v1/attempts/start", tokenSA, Map.of("assignmentId", closedAssignId))
                .path("data").path("attemptId").asLong();
        assertThat(resumedId).isEqualTo(attemptId);

        mockMvc.perform(put("/api/v1/attempts/" + attemptId + "/answers/" + q1Id)
                        .header("Authorization", "Bearer " + tokenSA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(om.writeValueAsString(Map.of("studentAnswerPayload", Map.of("selectedOption", "B")))))
                .andExpect(status().isOk());

        // Session GET endpoint restores saved answer & NEVER leaks solution
        MvcResult sessRes = mockMvc.perform(get("/api/v1/attempts/" + attemptId + "/session")
                        .header("Authorization", "Bearer " + tokenSA))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(sessRes.getResponse().getContentAsString()).doesNotContain("Lời giải sau hạn nộp");
        assertThat(sessRes.getResponse().getContentAsString()).contains("\"selectedOption\":\"B\"");

        // Student B cannot submit or inspect Student A's attempt
        mockMvc.perform(post("/api/v1/attempts/" + attemptId + "/submit")
                        .header("Authorization", "Bearer " + tokenSB))
                .andExpect(status().isForbidden());

        // Submit -> AFTER_DUE_DATE hides solution before dueAt
        JsonNode result = postJson("/api/v1/attempts/" + attemptId + "/submit", tokenSA, Map.of()).path("data");
        assertThat(result.path("questions").get(0).path("solutionVisible").asBoolean()).isFalse();
        assertThat(result.path("questions").get(0).path("solutionExplanation").isMissingNode()
                || result.path("questions").get(0).path("solutionExplanation").isNull()).isTrue();

        // 4. Expired CLOSED attempt auto-submits with 409 EXAM_ATTEMPT_EXPIRED on late autosave
        long openAssignId = postJson("/api/v1/classrooms/" + clsId + "/assignments", tokenTA, Map.of(
                "examId", examId, "title", "Ôn mở", "examMode", "OPEN", "maxAttempts", 0)).path("data").path("id").asLong();
        long openAttemptId = postJson("/api/v1/attempts/start", tokenSA, Map.of("assignmentId", openAssignId))
                .path("data").path("attemptId").asLong();

        // OPEN mode does NOT record proctor events
        mockMvc.perform(post("/api/v1/attempts/" + openAttemptId + "/proctor-events")
                        .header("Authorization", "Bearer " + tokenSA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(om.writeValueAsString(Map.of("eventType", "TAB_HIDDEN"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.recorded").value(false));

        // Simulate expired CLOSED attempt
        ExamAttempt expAttempt = attemptRepo.findById(openAttemptId).orElseThrow();
        expAttempt.setExamMode(com.eduplatform.backend.exam.ExamMode.CLOSED);
        expAttempt.setServerDeadlineAt(Instant.now().minusSeconds(60));
        attemptRepo.saveAndFlush(expAttempt);

        mockMvc.perform(put("/api/v1/attempts/" + openAttemptId + "/answers/" + q1Id)
                        .header("Authorization", "Bearer " + tokenSA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(om.writeValueAsString(Map.of("studentAnswerPayload", Map.of("selectedOption", "A")))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("EXAM_ATTEMPT_EXPIRED"));
        // Single-choice auto-grades immediately, so expired CLOSED attempt transitions AUTO_SUBMITTED -> GRADED
        ExamAttempt finalized = attemptRepo.findById(openAttemptId).orElseThrow();
        assertThat(finalized.getStatus()).isIn(AttemptStatus.AUTO_SUBMITTED, AttemptStatus.GRADED);
        assertThat(finalized.getSubmittedAt()).isNotNull();

        // 5. PUBLIC_BANK withdraw-review & Admin archive write review logs
        long pubId = postJson("/api/v1/exams", tokenTA, Map.of(
                "gradeSubjectId", gs6Id, "bankType", "PUBLIC_BANK", "title", "Đề rút duyệt")).path("data").path("id").asLong();
        postJson("/api/v1/exams/" + pubId + "/questions", tokenTA, Map.of(
                "topicId", topicId, "orderIndex", 1, "questionType", "SINGLE_CHOICE",
                "maxScore", 10.0, "promptText", "2+2=?", "answerKey", Map.of("correctOption", "A")));
        postJson("/api/v1/exams/" + pubId + "/submit-review", tokenTA, Map.of());
        mockMvc.perform(post("/api/v1/exams/" + pubId + "/withdraw-review")
                        .header("Authorization", "Bearer " + tokenTA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("DRAFT"));
        postJson("/api/v1/exams/" + pubId + "/submit-review", tokenTA, Map.of());
        postJson("/api/v1/admin/exams/" + pubId + "/approve", adminToken, Map.of("comment", "OK"));
        mockMvc.perform(post("/api/v1/admin/exams/" + pubId + "/archive")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(om.writeValueAsString(Map.of("comment", "Hết hạn học kỳ"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("ARCHIVED"));
        assertThat(reviewLogRepo.findByExamIdOrderByCreatedAtDesc(pubId)).hasSizeGreaterThanOrEqualTo(4);

        // 6. Storage validation rejects bad MIME and oversized files
        mockMvc.perform(post("/api/v1/storage/presigned-upload")
                        .header("Authorization", "Bearer " + tokenSA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(om.writeValueAsString(Map.of("folder", "attempts", "contentType", "application/pdf", "fileSizeBytes", 1000))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("STORAGE_INVALID_FILE"));
        mockMvc.perform(post("/api/v1/storage/presigned-upload")
                        .header("Authorization", "Bearer " + tokenSA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(om.writeValueAsString(Map.of("folder", "attempts", "contentType", "image/png", "fileSizeBytes", 6_000_000))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("STORAGE_INVALID_FILE"));

        // 7. Change password & Logout
        mockMvc.perform(post("/api/v1/auth/change-password")
                        .header("Authorization", "Bearer " + tokenSA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(om.writeValueAsString(Map.of("currentPassword", "Pass@123", "newPassword", "NewPass@456"))))
                .andExpect(status().isOk());
        String newTokenSA = login("sec_sa", "NewPass@456");
        mockMvc.perform(post("/api/v1/auth/logout").header("Authorization", "Bearer " + newTokenSA))
                .andExpect(status().isOk());

        // 8. Admin locks Student A -> existing JWT is immediately rejected (401)
        mockMvc.perform(patch("/api/v1/admin/users/" + studentAId + "/status")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(om.writeValueAsString(Map.of("status", "LOCKED"))))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/me").header("Authorization", "Bearer " + newTokenSA))
                .andExpect(status().isUnauthorized());

        // Ensure teacherAId used properly
        assertThat(teacherAId).isPositive();
    }

    private long adminCreate(String username, String email, String pass, String fullName, String role) throws Exception {
        JsonNode res = postJson("/api/v1/admin/users", adminToken, Map.of(
                "username", username, "email", email, "password", pass, "fullName", fullName, "role", role));
        return res.path("data").path("id").asLong();
    }

    private String login(String user, String pass) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(om.writeValueAsString(Map.of("usernameOrEmail", user, "password", pass))))
                .andExpect(status().isOk())
                .andReturn();
        return om.readTree(res.getResponse().getContentAsString()).path("data").path("accessToken").asText();
    }

    private JsonNode postJson(String url, String token, Object body) throws Exception {
        MvcResult res = mockMvc.perform(post(url)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(om.writeValueAsString(body)))
                .andReturn();
        int status = res.getResponse().getStatus();
        String content = res.getResponse().getContentAsString();
        assertThat(status).as("POST %s returned %d: %s", url, status, content).isBetween(200, 299);
        return om.readTree(content);
    }
}
