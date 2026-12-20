package com.eduplatform.backend.grading;

import com.eduplatform.backend.exam.QuestionType;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

class RuleBasedGraderTest {
    private final RuleBasedGrader grader = new RuleBasedGrader();
    private final ObjectMapper om = new ObjectMapper();

    @Test
    void singleChoiceCorrectAndIncorrect() throws Exception {
        var key = om.readTree("{\"correctOption\":\"B\"}");
        var ok = grader.grade(QuestionType.SINGLE_CHOICE, key, om.readTree("{\"selectedOption\":\"B\"}"), new BigDecimal("2.00"));
        assertThat(ok.correct()).isTrue();
        assertThat(ok.awardedScore()).isEqualByComparingTo("2.00");

        var wrong = grader.grade(QuestionType.SINGLE_CHOICE, key, om.readTree("{\"selectedOption\":\"A\"}"), new BigDecimal("2.00"));
        assertThat(wrong.correct()).isFalse();
        assertThat(wrong.awardedScore()).isEqualByComparingTo("0.00");
    }

    @Test
    void trueFalseSupportsPartialCredit() throws Exception {
        var key = om.readTree("{\"items\":{\"a\":true,\"b\":false,\"c\":true,\"d\":false}}");
        var ans = om.readTree("{\"items\":{\"a\":true,\"b\":false,\"c\":false,\"d\":false}}");
        var res = grader.grade(QuestionType.TRUE_FALSE, key, ans, new BigDecimal("4.00"));
        assertThat(res.correct()).isFalse();
        assertThat(res.awardedScore()).isEqualByComparingTo("3.00");
        assertThat(res.feedback()).contains("3/4");
    }

    @Test
    void matchingGradesPairsProportionally() throws Exception {
        var key = om.readTree("{\"pairs\":{\"L1\":\"R1\",\"L2\":\"R2\"}}");
        var ans = om.readTree("{\"pairs\":{\"L1\":\"R1\",\"L2\":\"R2\"}}");
        var res = grader.grade(QuestionType.MATCHING, key, ans, new BigDecimal("2.00"));
        assertThat(res.correct()).isTrue();
        assertThat(res.awardedScore()).isEqualByComparingTo("2.00");
    }

    @Test
    void fillInBlankNormalizesCommaAndSpaces() throws Exception {
        var key = om.readTree("{\"acceptedValues\":[\"0.75\",\"3/4\"]}");
        var ans = om.readTree("{\"text\":\" 0,75 \"}");
        var res = grader.grade(QuestionType.FILL_IN_BLANK, key, ans, new BigDecimal("1.50"));
        assertThat(res.correct()).isTrue();
        assertThat(res.awardedScore()).isEqualByComparingTo("1.50");
    }
}
