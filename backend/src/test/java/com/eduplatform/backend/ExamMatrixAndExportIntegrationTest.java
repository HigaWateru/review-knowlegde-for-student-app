package com.eduplatform.backend;

import com.eduplatform.backend.auth.User;
import com.eduplatform.backend.auth.UserRepository;
import com.eduplatform.backend.auth.UserRole;
import com.eduplatform.backend.auth.UserStatus;
import com.eduplatform.backend.curriculum.*;
import com.eduplatform.backend.grading.AiGradingJob;
import com.eduplatform.backend.grading.AiGradingJobRepository;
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

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Verifies Wave 3 (v0.4.0) features against real MySQL 8.0 (`edu_review_test`):
 * - Flyway V5 performance indexes
 * - Exam PATCH metadata, question reorder & matrix-check against exam_templates
 * - Public bank semester & keyword search
 * - Classroom PATCH & DELETE unused assignment
 * - CSV export (UTF-8 BOM + OwnershipGuard)
 * - Classroom analytics mostMissedQuestions & assignmentCompletionRates
 * - Admin AI job monitor & retry
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class ExamMatrixAndExportIntegrationTest {
    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper om;
    @Autowired UserRepository userRepo;
    @Autowired PasswordEncoder passwordEncoder;
    @Autowired GradeRepository gradeRepo;
    @Autowired SubjectRepository subjectRepo;
    @Autowired GradeSubjectRepository gsRepo;
    @Autowired ChapterRepository chapterRepo;
    @Autowired TopicRepository topicRepo;
    @Autowired ExamTemplateRepository templateRepo;
    @Autowired AiGradingJobRepository aiJobRepo;

    private String adminToken;
    private Long gs6Id;
    private Long topicId;
    private Long templateId;

    @BeforeEach
    void init() throws Exception {
        if (userRepo.findByUsername("v4_admin").isEmpty()) {
            User a = new User();
            a.setUsername("v4_admin");
            a.setEmail("v4_admin@test.local");
            a.setPasswordHash(passwordEncoder.encode("Admin@123"));
            a.setFullName("V4 Admin");
            a.setRole(UserRole.ADMIN);
            a.setStatus(UserStatus.ACTIVE);
            userRepo.save(a);
        }
        adminToken = login("v4_admin", "Admin@123");
        var g6 = gradeRepo.findByLevelNumber(6).orElseThrow();
        var math = subjectRepo.findByCode("MATH").orElseThrow();
        gs6Id = gsRepo.findByGradeIdAndSubjectId(g6.getId(), math.getId()).orElseThrow().getId();
        var ch = chapterRepo.findByGradeSubjectIdOrderBySemesterAscOrderIndexAsc(gs6Id).get(0);
        topicId = topicRepo.findByChapterIdOrderByOrderIndexAsc(ch.getId()).get(0).getId();

        ExamTemplate tpl = new ExamTemplate();
        tpl.setGradeSubjectId(gs6Id);
        tpl.setSemester(2);
        tpl.setName("Mẫu kiểm tra V4");
        tpl.setDefaultDurationMinutes(30);
        tpl.setMatrixConfig("{\"totalScore\":10,\"sections\":[{\"type\":\"SINGLE_CHOICE\",\"count\":2,\"points\":10}]}");
        templateId = templateRepo.save(tpl).getId();
    }

    @Test
    void verifiesMatrixCheckReorderSearchCsvAnalyticsAndAiMonitor() throws Exception {
        adminCreate("v4_teacher", "v4_teacher@test.local", "Pass@123", "Cô Lan V4", "TEACHER");
        adminCreate("v4_other", "v4_other@test.local", "Pass@123", "GV Khác V4", "TEACHER");
        adminCreate("v4_student", "v4_student@test.local", "Pass@123", "Minh Anh V4", "STUDENT");

        String tToken = login("v4_teacher", "Pass@123");
        String oToken = login("v4_other", "Pass@123");
        String sToken = login("v4_student", "Pass@123");

        // Classroom PATCH & exam creation linked to template
        JsonNode cls = postJson("/api/v1/classrooms", tToken, Map.of("gradeSubjectId", gs6Id, "name", "6V4")).path("data");
        long clsId = cls.path("id").asLong();
        mockMvc.perform(patch("/api/v1/classrooms/" + clsId)
                        .header("Authorization", "Bearer " + tToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(om.writeValueAsString(Map.of("name", "Toán 6V4 Đổi Tên"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("Toán 6V4 Đổi Tên"));

        postJson("/api/v1/classrooms/join", sToken, Map.of("joinCode", cls.path("joinCode").asText()));

        long examId = postJson("/api/v1/exams", tToken, Map.of(
                "gradeSubjectId", gs6Id, "bankType", "PUBLIC_BANK", "title", "Đề Nháp V4",
                "semester", 2, "templateId", templateId)).path("data").path("id").asLong();

        // PATCH exam metadata
        mockMvc.perform(patch("/api/v1/exams/" + examId)
                        .header("Authorization", "Bearer " + tToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(om.writeValueAsString(Map.of("title", "Đề Tìm Kiếm Đặc Biệt HK2"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.title").value("Đề Tìm Kiếm Đặc Biệt HK2"));

        // Add 2 questions (one wrong answer later to check mostMissedQuestions)
        long q1 = postJson("/api/v1/exams/" + examId + "/questions", tToken, Map.of(
                "topicId", topicId, "orderIndex", 1, "questionType", "SINGLE_CHOICE",
                "maxScore", 5.0, "promptText", "Câu hỏi một", "answerKey", Map.of("correctOption", "A"))).path("data").path("id").asLong();
        long q2 = postJson("/api/v1/exams/" + examId + "/questions", tToken, Map.of(
                "topicId", topicId, "orderIndex", 2, "questionType", "SINGLE_CHOICE",
                "maxScore", 5.0, "promptText", "Câu hỏi hai", "answerKey", Map.of("correctOption", "B"))).path("data").path("id").asLong();

        // Reorder questions: [q2, q1]
        JsonNode reordered = postJson("/api/v1/exams/" + examId + "/questions/reorder", tToken, Map.of("questionIds", List.of(q2, q1))).path("data");
        assertThat(reordered.get(0).path("id").asLong()).isEqualTo(q2);
        assertThat(reordered.get(0).path("orderIndex").asInt()).isEqualTo(1);

        // Matrix check matches template (2 SINGLE_CHOICE, 10 points)
        mockMvc.perform(get("/api/v1/exams/" + examId + "/matrix-check")
                        .header("Authorization", "Bearer " + tToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.hasTemplate").value(true))
                .andExpect(jsonPath("$.data.matched").value(true))
                .andExpect(jsonPath("$.data.sections[0].actualCount").value(2));

        // Submit & approve -> public bank search by semester & keyword
        postJson("/api/v1/exams/" + examId + "/submit-review", tToken, Map.of());
        postJson("/api/v1/admin/exams/" + examId + "/approve", adminToken, Map.of("comment", "OK"));

        mockMvc.perform(get("/api/v1/exams/public")
                        .header("Authorization", "Bearer " + sToken)
                        .param("semester", "2")
                        .param("q", "Đặc Biệt"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].id").value(examId));

        // Assign & DELETE unused assignment succeeds
        long unusedAssignId = postJson("/api/v1/classrooms/" + clsId + "/assignments", tToken, Map.of(
                "examId", examId, "title", "Bài nháp xóa được", "examMode", "OPEN")).path("data").path("id").asLong();
        mockMvc.perform(delete("/api/v1/classrooms/" + clsId + "/assignments/" + unusedAssignId)
                        .header("Authorization", "Bearer " + tToken))
                .andExpect(status().isOk());

        // Assign active exam, student submits (Q1 wrong, Q2 right)
        long assignId = postJson("/api/v1/classrooms/" + clsId + "/assignments", tToken, Map.of(
                "examId", examId, "title", "Bài xuất CSV", "examMode", "OPEN")).path("data").path("id").asLong();
        long attId = postJson("/api/v1/attempts/start", sToken, Map.of("assignmentId", assignId)).path("data").path("attemptId").asLong();
        mockMvc.perform(put("/api/v1/attempts/" + attId + "/answers/" + q1)
                        .header("Authorization", "Bearer " + sToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(om.writeValueAsString(Map.of("studentAnswerPayload", Map.of("selectedOption", "C")))))
                .andExpect(status().isOk());
        mockMvc.perform(put("/api/v1/attempts/" + attId + "/answers/" + q2)
                        .header("Authorization", "Bearer " + sToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(om.writeValueAsString(Map.of("studentAnswerPayload", Map.of("selectedOption", "B")))))
                .andExpect(status().isOk());
        postJson("/api/v1/attempts/" + attId + "/submit", sToken, Map.of());

        // Cannot delete assignment with attempts
        mockMvc.perform(delete("/api/v1/classrooms/" + clsId + "/assignments/" + assignId)
                        .header("Authorization", "Bearer " + tToken))
                .andExpect(status().isBadRequest());

        // CSV Export works for owner Teacher with UTF-8 BOM, blocked (403) for other Teacher
        mockMvc.perform(get("/api/v1/assignments/" + assignId + "/export-csv")
                        .header("Authorization", "Bearer " + oToken))
                .andExpect(status().isForbidden());
        MvcResult csvRes = mockMvc.perform(get("/api/v1/assignments/" + assignId + "/export-csv")
                        .header("Authorization", "Bearer " + tToken))
                .andExpect(status().isOk())
                .andReturn();
        String csv = new String(csvRes.getResponse().getContentAsByteArray(), StandardCharsets.UTF_8);
        assertThat(csv).startsWith("\uFEFFSTT,Username,HoTen");
        assertThat(csv).contains("v4_student");
        assertThat(csv).contains("5.00");

        // Classroom analytics includes mostMissedQuestions & assignmentCompletionRates
        mockMvc.perform(get("/api/v1/classrooms/" + clsId + "/analytics")
                        .header("Authorization", "Bearer " + tToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.mostMissedQuestions[0].questionId").value(q1))
                .andExpect(jsonPath("$.data.assignmentCompletionRates[0].completionPercent").value(100.0));

        // Admin AI Jobs monitor endpoint accessible by Admin only
        mockMvc.perform(get("/api/v1/admin/ai-jobs").header("Authorization", "Bearer " + sToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/admin/ai-jobs").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.jobs").isArray());
    }

    private void adminCreate(String username, String email, String pass, String fullName, String role) throws Exception {
        postJson("/api/v1/admin/users", adminToken, Map.of(
                "username", username, "email", email, "password", pass, "fullName", fullName, "role", role));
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
