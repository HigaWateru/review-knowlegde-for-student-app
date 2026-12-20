package com.eduplatform.backend.analytics;

import com.eduplatform.backend.attempt.*;
import com.eduplatform.backend.common.config.JsonHelper;
import com.eduplatform.backend.curriculum.Topic;
import com.eduplatform.backend.curriculum.TopicRepository;
import com.eduplatform.backend.exam.BankType;
import com.eduplatform.backend.exam.Exam;
import com.eduplatform.backend.exam.ExamQuestion;
import com.eduplatform.backend.exam.ExamQuestionRepository;
import com.eduplatform.backend.exam.ExamRepository;
import com.eduplatform.backend.exam.ExamStatus;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class TopicMasteryServiceTest {
    @Mock StudentTopicMasteryRepository masteryRepo;
    @Mock ExamAttemptRepository attemptRepo;
    @Mock AttemptAnswerRepository answerRepo;
    @Mock TopicRepository topicRepo;
    @Mock ExamQuestionRepository questionRepo;
    @Mock ExamRepository examRepo;

    @Test
    void marksTopicWeakOnlyWhenAtLeast3QuestionsAndBelow60Percent() {
        var service = new TopicMasteryService(masteryRepo, attemptRepo, answerRepo, topicRepo,
                questionRepo, examRepo, new JsonHelper(new ObjectMapper()));

        ExamAttempt att = new ExamAttempt();
        att.setStudentId(1L);
        att.setStatus(AttemptStatus.GRADED);

        // Topic 10: 3 questions, 1/3 correct (33.33%) -> WEAK
        AttemptAnswer a1 = graded(10L, "1.00", "1.00", true);
        AttemptAnswer a2 = graded(10L, "0.00", "1.00", false);
        AttemptAnswer a3 = graded(10L, "0.00", "1.00", false);
        // Topic 20: 2 questions, 0/2 correct (0%) -> NOT weak (< 3 questions)
        AttemptAnswer b1 = graded(20L, "0.00", "1.00", false);
        AttemptAnswer b2 = graded(20L, "0.00", "1.00", false);

        when(attemptRepo.findByStudentIdOrderByServerStartedAtDesc(1L)).thenReturn(List.of(att));
        when(answerRepo.findByAttemptIdIn(any())).thenReturn(List.of(a1, a2, a3, b1, b2));
        when(masteryRepo.findByStudentIdAndTopicId(any(), any())).thenReturn(Optional.empty());

        service.recomputeForStudent(1L);

        ArgumentCaptor<StudentTopicMastery> captor = ArgumentCaptor.forClass(StudentTopicMastery.class);
        verify(masteryRepo, times(2)).save(captor.capture());

        StudentTopicMastery t10 = captor.getAllValues().stream().filter(s -> s.getTopicId().equals(10L)).findFirst().orElseThrow();
        StudentTopicMastery t20 = captor.getAllValues().stream().filter(s -> s.getTopicId().equals(20L)).findFirst().orElseThrow();

        assertThat(t10.getWeak()).isTrue();
        assertThat(t10.getMasteryPercent()).isEqualByComparingTo("33.33");
        assertThat(t20.getWeak()).isFalse();
        assertThat(t20.getMasteryPercent()).isEqualByComparingTo("0.00");
    }

    @Test
    void recommendsPublishedPublicBankExamsForWeakTopics() {
        var service = new TopicMasteryService(masteryRepo, attemptRepo, answerRepo, topicRepo,
                questionRepo, examRepo, new JsonHelper(new ObjectMapper()));

        StudentTopicMastery weakRow = new StudentTopicMastery();
        weakRow.setStudentId(1L);
        weakRow.setTopicId(10L);
        weakRow.setTotalQuestionsAnswered(4);
        weakRow.setCorrectCount(1);
        weakRow.setMasteryPercent(new BigDecimal("25.00"));
        weakRow.setWeak(true);

        Topic topic = new Topic();
        topic.setName("Phân số");

        ExamQuestion q = new ExamQuestion();
        q.setExamId(99L);
        q.setTopicId(10L);

        Exam pubExam = new Exam();
        pubExam.setTitle("Ôn tập Phân số Lớp 6");
        pubExam.setBankType(BankType.PUBLIC_BANK);
        pubExam.setStatus(ExamStatus.PUBLISHED);
        pubExam.setTotalScore(new BigDecimal("10.00"));
        pubExam.setDefaultDurationMinutes(30);

        when(masteryRepo.findByStudentIdOrderByMasteryPercentAsc(1L)).thenReturn(List.of(weakRow));
        when(topicRepo.findAllById(any())).thenReturn(List.of(topic));
        when(questionRepo.findByTopicId(10L)).thenReturn(List.of(q));
        when(examRepo.findAllById(any())).thenReturn(List.of(pubExam));

        var report = service.getWeaknessReport(1L);
        assertThat(report.weakTopics()).hasSize(1);
        assertThat(report.recommendedExams()).hasSize(1);
        assertThat(report.recommendedExams().get(0).title()).isEqualTo("Ôn tập Phân số Lớp 6");
    }

    private AttemptAnswer graded(Long topicId, String awarded, String max, boolean correct) {
        AttemptAnswer aa = new AttemptAnswer();
        aa.setTopicId(topicId);
        aa.setGradingStatus(GradingStatus.AUTO_GRADED);
        aa.setAwardedScore(new BigDecimal(awarded));
        aa.setIsCorrect(correct);
        aa.setQuestionSnapshot("{\"maxScore\":" + max + "}");
        return aa;
    }
}
