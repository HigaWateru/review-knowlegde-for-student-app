package com.eduplatform.backend.grading;

import com.eduplatform.backend.exam.QuestionType;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Iterator;
import java.util.Map;

/**
 * Deterministic rule-based grader for standardized questions (FR-GRD-01).
 * Handles SINGLE_CHOICE, TRUE_FALSE (partial credit per item), MATCHING, and FILL_IN_BLANK.
 */
@Component
public class RuleBasedGrader {
    public record RuleGradeResult(BigDecimal awardedScore, boolean correct, String feedback) {}

    public RuleGradeResult grade(QuestionType type, JsonNode answerKey, JsonNode studentPayload, BigDecimal maxScore) {
        if (answerKey == null || answerKey.isNull() || answerKey.isMissingNode()
                || studentPayload == null || studentPayload.isNull() || studentPayload.isMissingNode()) {
            return new RuleGradeResult(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP), false, "Chưa trả lời.");
        }
        return switch (type) {
            case SINGLE_CHOICE -> gradeSingleChoice(answerKey, studentPayload, maxScore);
            case TRUE_FALSE -> gradeTrueFalse(answerKey, studentPayload, maxScore);
            case MATCHING -> gradeMatching(answerKey, studentPayload, maxScore);
            case FILL_IN_BLANK -> gradeFillInBlank(answerKey, studentPayload, maxScore);
            default -> new RuleGradeResult(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP), false, "Câu hỏi cần chấm tay hoặc AI.");
        };
    }

    private RuleGradeResult gradeSingleChoice(JsonNode key, JsonNode ans, BigDecimal maxScore) {
        String expected = extractText(key, "correctOption", "value", "correct");
        String actual = extractText(ans, "selectedOption", "value", "selected");
        if (!expected.isEmpty() && expected.equalsIgnoreCase(actual)) {
            return new RuleGradeResult(scale(maxScore), true, "Chính xác!");
        }
        return new RuleGradeResult(scale(BigDecimal.ZERO), false, "Chưa đúng.");
    }

    private RuleGradeResult gradeTrueFalse(JsonNode key, JsonNode ans, BigDecimal maxScore) {
        JsonNode expectedMap = key.has("items") && key.get("items").isObject() ? key.get("items") : key;
        JsonNode actualMap = ans.has("items") && ans.get("items").isObject() ? ans.get("items") : ans;
        int total = 0;
        int correctCount = 0;
        Iterator<Map.Entry<String, JsonNode>> fields = expectedMap.fields();
        while (fields.hasNext()) {
            Map.Entry<String, JsonNode> entry = fields.next();
            if (!entry.getValue().isBoolean()) continue;
            total++;
            JsonNode studentVal = actualMap.get(entry.getKey());
            if (studentVal != null && studentVal.isBoolean()
                    && studentVal.booleanValue() == entry.getValue().booleanValue()) {
                correctCount++;
            }
        }
        if (total == 0) {
            return new RuleGradeResult(scale(BigDecimal.ZERO), false, "Thiếu đáp án chuẩn Đúng/Sai.");
        }
        BigDecimal ratio = BigDecimal.valueOf(correctCount).divide(BigDecimal.valueOf(total), 4, RoundingMode.HALF_UP);
        BigDecimal score = scale(maxScore.multiply(ratio));
        boolean allRight = correctCount == total;
        return new RuleGradeResult(score, allRight, "Đúng " + correctCount + "/" + total + " ý.");
    }

    private RuleGradeResult gradeMatching(JsonNode key, JsonNode ans, BigDecimal maxScore) {
        JsonNode expectedMap = key.has("pairs") && key.get("pairs").isObject() ? key.get("pairs") : key;
        JsonNode actualMap = ans.has("pairs") && ans.get("pairs").isObject() ? ans.get("pairs") : ans;
        int total = 0;
        int matched = 0;
        Iterator<Map.Entry<String, JsonNode>> fields = expectedMap.fields();
        while (fields.hasNext()) {
            Map.Entry<String, JsonNode> entry = fields.next();
            total++;
            String expectedRight = entry.getValue().asText("").trim();
            String actualRight = actualMap.has(entry.getKey()) ? actualMap.get(entry.getKey()).asText("").trim() : "";
            if (!expectedRight.isEmpty() && expectedRight.equalsIgnoreCase(actualRight)) {
                matched++;
            }
        }
        if (total == 0) {
            return new RuleGradeResult(scale(BigDecimal.ZERO), false, "Thiếu cặp nối chuẩn.");
        }
        BigDecimal ratio = BigDecimal.valueOf(matched).divide(BigDecimal.valueOf(total), 4, RoundingMode.HALF_UP);
        BigDecimal score = scale(maxScore.multiply(ratio));
        return new RuleGradeResult(score, matched == total, "Nối đúng " + matched + "/" + total + " cặp.");
    }

    private RuleGradeResult gradeFillInBlank(JsonNode key, JsonNode ans, BigDecimal maxScore) {
        String actual = normalizeValue(extractText(ans, "text", "value", "textLatex"));
        if (actual.isEmpty()) {
            return new RuleGradeResult(scale(BigDecimal.ZERO), false, "Chưa điền đáp án.");
        }
        if (key.has("acceptedValues") && key.get("acceptedValues").isArray()) {
            for (JsonNode node : key.get("acceptedValues")) {
                if (actual.equals(normalizeValue(node.asText("")))) {
                    return new RuleGradeResult(scale(maxScore), true, "Chính xác!");
                }
            }
        }
        String expected = normalizeValue(extractText(key, "value", "text", "correct"));
        if (!expected.isEmpty() && actual.equals(expected)) {
            return new RuleGradeResult(scale(maxScore), true, "Chính xác!");
        }
        return new RuleGradeResult(scale(BigDecimal.ZERO), false, "Đáp án chưa khớp.");
    }

    private String extractText(JsonNode node, String... keys) {
        if (node.isTextual() || node.isNumber()) return node.asText("").trim();
        for (String k : keys) {
            if (node.has(k) && !node.get(k).isNull()) {
                return node.get(k).asText("").trim();
            }
        }
        return "";
    }

    private String normalizeValue(String raw) {
        return raw.trim()
                .replaceAll("\\s+", "")
                .replace(',', '.')
                .replace("$", "")
                .toLowerCase();
    }

    private BigDecimal scale(BigDecimal v) {
        return v.setScale(2, RoundingMode.HALF_UP);
    }
}
