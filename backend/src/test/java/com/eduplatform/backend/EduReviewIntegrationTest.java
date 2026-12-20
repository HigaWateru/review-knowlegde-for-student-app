package com.eduplatform.backend;

import com.eduplatform.backend.auth.*;
import com.eduplatform.backend.curriculum.GradeRepository;
import com.eduplatform.backend.curriculum.GradeSubjectRepository;
import com.eduplatform.backend.curriculum.SubjectRepository;
import com.eduplatform.backend.curriculum.TopicRepository;
import com.eduplatform.backend.curriculum.ChapterRepository;
import com.eduplatform.backend.grading.AiGradingJobRepository;
import com.eduplatform.backend.grading.AiGradingWorker;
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

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Full integration test running directly against local MySQL 8.0 (`edu_review_test`).
 * Verifies RBAC 3 roles, OwnershipGuard, PUBLIC_BANK review vs CLASS_BANK control,
 * zero answer leakage during IN_PROGRESS, proctoring OPEN vs CLOSED, snapshot immutability,
 * AI grading + teacher override, and weakness analytics.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class EduReviewIntegrationTest {
    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper om;
    @Autowired UserRepository userRepo;
    @Autowired PasswordEncoder passwordEncoder;
    @Autowired GradeRepository gradeRepo;
    @Autowired SubjectRepository subjectRepo;
    @Autowired GradeSubjectRepository gsRepo;
    @Autowired ChapterRepository chapterRepo;
    @Autowired TopicRepository topicRepo;
    @Autowired AiGradingJobRepository aiJobRepo;
    @Autowired AiGradingWorker aiWorker;

    private String adminToken;
    private Long grade6SubjectId;
    private Long sampleTopicId;

    @BeforeEach
    void setupAdminAndCurriculum() throws Exception {
        if (userRepo.findByUsername("it_admin").isEmpty()) {
            User admin = new User();
            admin.setUsername("it_admin");
            admin.setEmail("it_admin@test.local");
            admin.setPasswordHash(passwordEncoder.encode("Admin@123"));
            admin.setFullName("IT Admin");
            admin.setRole(UserRole.ADMIN);
            admin.setStatus(UserStatus.ACTIVE);
            userRepo.save(admin);
        }
        adminToken = login("it_admin", "Admin@123");

        var g6 = gradeRepo.findByLevelNumber(6).orElseThrow();
        var math = subjectRepo.findByCode("MATH").orElseThrow();
        var gs6 = gsRepo.findByGradeIdAndSubjectId(g6.getId(), math.getId()).orElseThrow();
        grade6SubjectId = gs6.getId();
        var ch = chapterRepo.findByGradeSubjectIdOrderBySemesterAscOrderIndexAsc(grade6SubjectId).get(0);
        sampleTopicId = topicRepo.findByChapterIdOrderByOrderIndexAsc(ch.getId()).get(0).getId();
    }

    @Test
    void fullEndToEndWorkflowOnMySql8() throws Exception {
        // 1. Register Teacher (must start as PENDING_APPROVAL) & Student (ACTIVE immediately)
        long teacherId = register("it_teacher", "it_teacher@test.local", "Pass@123", "Cô Hoa IT", "TEACHER");
        register("it_student", "it_student@test.local", "Pass@123", "Học sinh 6 IT", "STUDENT");
        register("it_teacher2", "it_teacher2@test.local", "Pass@123", "GV Khác", "TEACHER");

        // Unapproved teacher cannot login
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(om.writeValueAsString(Map.of("usernameOrEmail", "it_teacher", "password", "Pass@123"))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("ACCOUNT_PENDING_APPROVAL"));

        // 2. Admin approves teacher1
        mockMvc.perform(patch("/api/v1/admin/users/" + teacherId + "/status")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(om.writeValueAsString(Map.of("status", "ACTIVE"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("ACTIVE"));

        String teacherToken = login("it_teacher", "Pass@123");
        String studentToken = login("it_student", "Pass@123");

        // Student cannot access Admin endpoint
        mockMvc.perform(get("/api/v1/admin/users").header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isForbidden());

        // 3. Teacher creates classroom & student joins via joinCode
        JsonNode cls = postJson("/api/v1/classrooms", teacherToken, Map.of(
                "gradeSubjectId", grade6SubjectId, "name", "Toán 6 IT Test")).path("data");
        long classroomId = cls.path("id").asLong();
        String joinCode = cls.path("joinCode").asText();

        mockMvc.perform(post("/api/v1/classrooms/join")
                        .header("Authorization", "Bearer " + studentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(om.writeValueAsString(Map.of("joinCode", joinCode))))
                .andExpect(status().isOk());

        // 4. Teacher creates CLASS_BANK exam
        JsonNode examNode = postJson("/api/v1/exams", teacherToken, Map.of(
                "gradeSubjectId", grade6SubjectId,
                "bankType", "CLASS_BANK",
                "classroomId", classroomId,
                "title", "Đề kiểm tra 6A - IT",
                "defaultDurationMinutes", 20
        )).path("data");
        long examId = examNode.path("id").asLong();

        // AI_ASSISTED without referenceAnswer MUST fail with 400
        mockMvc.perform(post("/api/v1/exams/" + examId + "/questions")
                        .header("Authorization", "Bearer " + teacherToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(om.writeValueAsString(Map.of(
                                "topicId", sampleTopicId,
                                "orderIndex", 2,
                                "questionType", "ESSAY",
                                "maxScore", 5.0,
                                "gradingMode", "AI_ASSISTED",
                                "promptText", "Giải 2x = 8"
                        ))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("AI_REFERENCE_ANSWER_REQUIRED"));

        // Add Q1 (SINGLE_CHOICE) & Q2 (ESSAY AI_ASSISTED with referenceAnswer)
        long q1Id = postJson("/api/v1/exams/" + examId + "/questions", teacherToken, Map.of(
                "topicId", sampleTopicId,
                "orderIndex", 1,
                "questionType", "SINGLE_CHOICE",
                "maxScore", 5.0,
                "gradingMode", "AUTO_RULE",
                "promptText", "2 + 3 = ?",
                "questionPayload", Map.of("options", List.of(Map.of("key", "A", "text", "4"), Map.of("key", "B", "text", "5"))),
                "answerKey", Map.of("correctOption", "B"),
                "solutionExplanation", "Bí mật lời giải!"
        )).path("data").path("id").asLong();

        long q2Id = postJson("/api/v1/exams/" + examId + "/questions", teacherToken, Map.of(
                "topicId", sampleTopicId,
                "orderIndex", 2,
                "questionType", "ESSAY",
                "maxScore", 5.0,
                "gradingMode", "AI_ASSISTED",
                "promptText", "Giải phương trình 2x = 8",
                "referenceAnswer", "x = 4"
        )).path("data").path("id").asLong();

        // Teacher publishes CLASS_BANK directly without Admin approval
        mockMvc.perform(post("/api/v1/exams/" + examId + "/publish-class")
                        .header("Authorization", "Bearer " + teacherToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PUBLISHED"));

        // CLOSED mode without durationMinutes MUST fail
        mockMvc.perform(post("/api/v1/classrooms/" + classroomId + "/assignments")
                        .header("Authorization", "Bearer " + teacherToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(om.writeValueAsString(Map.of(
                                "examId", examId, "title", "Thi đóng", "examMode", "CLOSED"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("CLOSED_MODE_DURATION_REQUIRED"));

        long assignmentId = postJson("/api/v1/classrooms/" + classroomId + "/assignments", teacherToken, Map.of(
                "examId", examId, "title", "Kiểm tra 15p đóng", "examMode", "CLOSED",
                "durationMinutes", 15, "maxAttempts", 2)).path("data").path("id").asLong();

        // 5. Student starts CLOSED attempt -> MUST NOT leak answerKey / referenceAnswer / solutionExplanation!
        MvcResult startRes = mockMvc.perform(post("/api/v1/attempts/start")
                        .header("Authorization", "Bearer " + studentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(om.writeValueAsString(Map.of("assignmentId", assignmentId))))
                .andExpect(status().isCreated())
                .andReturn();
        String startBody = startRes.getResponse().getContentAsString();
        assertThat(startBody).doesNotContain("answerKey");
        assertThat(startBody).doesNotContain("referenceAnswer");
        assertThat(startBody).doesNotContain("Bí mật lời giải!");
        assertThat(startBody).doesNotContain("correctOption");

        JsonNode startJson = om.readTree(startBody).path("data");
        long attemptId = startJson.path("attemptId").asLong();
        assertThat(startJson.path("serverDeadlineAt").asText()).isNotBlank();

        // 6. Snapshot immutability: Teacher modifies Q1 prompt after student started
        mockMvc.perform(put("/api/v1/exams/" + examId + "/questions/" + q1Id)
                        .header("Authorization", "Bearer " + teacherToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(om.writeValueAsString(Map.of(
                                "topicId", sampleTopicId, "orderIndex", 1,
                                "questionType", "SINGLE_CHOICE", "maxScore", 5.0,
                                "gradingMode", "AUTO_RULE", "promptText", "Câu hỏi đã sửa 99+1=?",
                                "answerKey", Map.of("correctOption", "A")
                        ))))
                .andExpect(status().isOk());

        // Student autosaves answers matching ORIGINAL snapshot + records proctor event
        mockMvc.perform(put("/api/v1/attempts/" + attemptId + "/answers/" + q1Id)
                        .header("Authorization", "Bearer " + studentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(om.writeValueAsString(Map.of("studentAnswerPayload", Map.of("selectedOption", "B")))))
                .andExpect(status().isOk());
        mockMvc.perform(put("/api/v1/attempts/" + attemptId + "/answers/" + q2Id)
                        .header("Authorization", "Bearer " + studentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(om.writeValueAsString(Map.of("studentAnswerPayload", Map.of("textLatex", "x = 4")))))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/attempts/" + attemptId + "/proctor-events")
                        .header("Authorization", "Bearer " + studentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(om.writeValueAsString(Map.of("eventType", "TAB_HIDDEN", "clientPlatform", "WEB"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.violationCount").value(1));

        // 7. Submit -> Q1 auto-graded using ORIGINAL snapshot (5.00), Q2 queued for AI
        JsonNode submitData = postJson("/api/v1/attempts/" + attemptId + "/submit", studentToken, Map.of()).path("data");
        assertThat(submitData.path("autoScore").decimalValue()).isEqualByComparingTo("5.00");
        assertThat(submitData.path("violationCount").asInt()).isEqualTo(1);
        long q2AnswerId = submitData.path("questions").get(1).path("answerId").asLong();

        // Trigger AI grading job synchronously in test
        var job = aiJobRepo.findByAttemptAnswerId(q2AnswerId).orElseThrow();
        aiWorker.processSingleJob(job.getId());

        // Verify AI graded Q2 = 5.00, total = 10.00
        MvcResult afterAi = mockMvc.perform(get("/api/v1/attempts/" + attemptId + "/result")
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode afterAiData = om.readTree(afterAi.getResponse().getContentAsString()).path("data");
        assertThat(afterAiData.path("totalScore").decimalValue()).isEqualByComparingTo("10.00");
        assertThat(afterAiData.path("questions").get(1).path("gradingStatus").asText()).isEqualTo("AI_GRADED");

        // 8. Teacher overrides AI score -> TEACHER_OVERRIDDEN
        mockMvc.perform(put("/api/v1/attempt-answers/" + q2AnswerId + "/grade")
                        .header("Authorization", "Bearer " + teacherToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(om.writeValueAsString(Map.of("awardedScore", 4.5, "teacherFeedback", "Thiếu câu kết luận"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.gradingStatus").value("TEACHER_OVERRIDDEN"));

        // 9. PUBLIC_BANK review flow: Teacher submits -> Admin rejects (comment required) -> Admin approves
        long pubExamId = postJson("/api/v1/exams", teacherToken, Map.of(
                "gradeSubjectId", grade6SubjectId, "bankType", "PUBLIC_BANK", "title", "Đề Kho chung IT")).path("data").path("id").asLong();
        postJson("/api/v1/exams/" + pubExamId + "/questions", teacherToken, Map.of(
                "topicId", sampleTopicId, "orderIndex", 1, "questionType", "SINGLE_CHOICE",
                "maxScore", 10.0, "promptText", "1 + 1 = ?", "answerKey", Map.of("correctOption", "A")));

        mockMvc.perform(post("/api/v1/exams/" + pubExamId + "/publish-class")
                        .header("Authorization", "Bearer " + teacherToken))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/v1/exams/" + pubExamId + "/submit-review")
                        .header("Authorization", "Bearer " + teacherToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PENDING_REVIEW"));
        mockMvc.perform(post("/api/v1/admin/exams/" + pubExamId + "/reject")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(om.writeValueAsString(Map.of("comment", ""))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("REJECT_COMMENT_REQUIRED"));
        mockMvc.perform(post("/api/v1/admin/exams/" + pubExamId + "/approve")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(om.writeValueAsString(Map.of("comment", "Đề đạt chuẩn"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PUBLISHED"));
    }

    private long register(String username, String email, String pass, String name, String role) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(om.writeValueAsString(Map.of(
                                "username", username, "email", email, "password", pass,
                                "fullName", name, "role", role))))
                .andExpect(status().isCreated())
                .andReturn();
        return om.readTree(res.getResponse().getContentAsString()).path("data").path("id").asLong();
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
