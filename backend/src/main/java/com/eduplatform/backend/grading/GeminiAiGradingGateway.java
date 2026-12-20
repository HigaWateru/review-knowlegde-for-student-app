package com.eduplatform.backend.grading;

import com.eduplatform.backend.common.config.AppProperties;
import com.eduplatform.backend.common.config.JsonHelper;
import com.fasterxml.jackson.databind.JsonNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;

/**
 * Default AiGradingGateway implementation (SPEC §6.2):
 * - Uses Gemini Multimodal REST API when GEMINI_API_KEY is configured.
 * - Falls back cleanly to a deterministic reference-answer comparator in local dev/test without API key.
 * Invariant: AI ONLY compares the student answer against the provided reference_answer & rubric.
 */
@Component
public class GeminiAiGradingGateway implements AiGradingGateway {
    private static final Logger log = LoggerFactory.getLogger(GeminiAiGradingGateway.class);

    private static final String SYSTEM_PROMPT = """
            Bạn là trợ lý chấm bài Toán học cho học sinh phổ thông Việt Nam.
            Nhiệm vụ DUY NHẤT của bạn là đối chiếu câu trả lời của học sinh (văn bản LaTeX và/hoặc ảnh viết tay)
            với Đáp án mẫu (referenceAnswer) và Thang điểm (gradingRubric) cho trước.
            TUYỆT ĐỐI KHÔNG tự giải bài hay bịa thêm tiêu chí ngoài đáp án mẫu.
            Nếu ảnh mờ không đọc được hoặc thiếu dữ liệu, trả confidence < 0.40.
            Chỉ trả về JSON thuần đúng schema:
            {"awardedScore": number, "confidence": number, "matchedPoints": [string], "missingOrWrongPoints": [string], "feedback": string}
            """;

    private final AppProperties properties;
    private final JsonHelper jsonHelper;
    private final RestClient restClient;

    public GeminiAiGradingGateway(AppProperties properties, JsonHelper jsonHelper) {
        this.properties = properties;
        this.jsonHelper = jsonHelper;
        this.restClient = RestClient.create();
    }

    @Override
    public AiGradingOutput grade(AiGradingInput input) {
        String apiKey = properties.ai() != null ? properties.ai().geminiApiKey() : null;
        if (apiKey == null || apiKey.isBlank()) {
            return deterministicCompare(input);
        }
        return callGeminiApi(apiKey, input);
    }

    private AiGradingOutput callGeminiApi(String apiKey, AiGradingInput input) {
        String model = properties.ai().geminiModel();
        String baseUrl = properties.ai().geminiBaseUrl();
        String url = baseUrl + "/v1beta/models/" + model + ":generateContent?key=" + apiKey;

        List<Map<String, Object>> parts = new ArrayList<>();
        String userText = "Đề bài: " + input.questionPrompt()
                + "\nĐiểm tối đa: " + input.maxScore()
                + "\nĐáp án mẫu (bắt buộc đối chiếu): " + input.referenceAnswer()
                + (input.gradingRubricJson() != null ? "\nThang điểm: " + input.gradingRubricJson() : "")
                + "\nBài làm học sinh (text/LaTeX): " + (input.studentTextLatex() != null ? input.studentTextLatex() : "(Chỉ có ảnh)");
        parts.add(Map.of("text", userText));

        if (input.studentImages() != null) {
            for (MediaAttachment media : input.studentImages()) {
                parts.add(Map.of("inline_data", Map.of(
                        "mime_type", media.mimeType(),
                        "data", Base64.getEncoder().encodeToString(media.bytes())
                )));
            }
        }

        Map<String, Object> body = Map.of(
                "system_instruction", Map.of("parts", List.of(Map.of("text", SYSTEM_PROMPT))),
                "contents", List.of(Map.of("role", "user", "parts", parts)),
                "generationConfig", Map.of("responseMimeType", "application/json", "temperature", 0.1)
        );

        String rawResponse = restClient.post()
                .uri(url)
                .body(body)
                .retrieve()
                .body(String.class);

        JsonNode root = jsonHelper.readTree(rawResponse);
        int tokens = root.path("usageMetadata").path("totalTokenCount").asInt(0);
        String textJson = root.path("candidates").path(0).path("content").path("parts").path(0).path("text").asText("{}");
        JsonNode parsed = jsonHelper.readTree(textJson);

        BigDecimal score = BigDecimal.valueOf(parsed.path("awardedScore").asDouble(0.0)).setScale(2, RoundingMode.HALF_UP);
        double confidence = parsed.path("confidence").asDouble(0.0);
        String feedback = parsed.path("feedback").asText("Đã đối chiếu với đáp án mẫu.");
        return new AiGradingOutput(score, confidence, feedback, "gemini:" + model, tokens);
    }

    /**
     * Local dev / CI fallback comparator when GEMINI_API_KEY is absent.
     * Compares normalized tokens between referenceAnswer and studentTextLatex.
     */
    private AiGradingOutput deterministicCompare(AiGradingInput input) {
        log.debug("Using deterministic local comparator (no GEMINI_API_KEY configured)");
        String ref = normalize(input.referenceAnswer());
        String student = normalize(input.studentTextLatex());
        boolean hasImages = input.studentImages() != null && !input.studentImages().isEmpty();

        if (student.isEmpty() && hasImages) {
            // Cannot OCR handwritten image without live Gemini API -> low confidence triggers PENDING_MANUAL_REVIEW
            return new AiGradingOutput(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP), 0.30,
                    "Bài làm có ảnh viết tay nhưng môi trường hiện tại chưa cấu hình GEMINI_API_KEY — chuyển Giáo viên chấm tay.",
                    "local-fallback", 0);
        }
        if (student.isEmpty()) {
            return new AiGradingOutput(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP), 0.95,
                    "Học sinh chưa nhập câu trả lời.", "local-fallback", 0);
        }
        if (student.equals(ref) || student.contains(ref)) {
            return new AiGradingOutput(input.maxScore().setScale(2, RoundingMode.HALF_UP), 0.90,
                    "Câu trả lời khớp với đáp án mẫu cho trước (đối chiếu cục bộ dev).", "local-fallback", 12);
        }
        Set<String> refTokens = new HashSet<>(Arrays.asList(ref.split("\\s+")));
        refTokens.removeIf(String::isBlank);
        Set<String> stuTokens = new HashSet<>(Arrays.asList(student.split("\\s+")));
        stuTokens.removeIf(String::isBlank);

        long matched = refTokens.stream().filter(stuTokens::contains).count();
        double ratio = refTokens.isEmpty() ? 0.0 : (double) matched / refTokens.size();
        if (ratio >= 0.7) {
            BigDecimal score = input.maxScore().multiply(BigDecimal.valueOf(0.8)).setScale(2, RoundingMode.HALF_UP);
            return new AiGradingOutput(score, 0.78,
                    "Khớp phần lớn ý chính trong đáp án mẫu (đối chiếu cục bộ dev).", "local-fallback", 15);
        }
        if (ratio >= 0.35) {
            BigDecimal score = input.maxScore().multiply(BigDecimal.valueOf(0.5)).setScale(2, RoundingMode.HALF_UP);
            return new AiGradingOutput(score, 0.62,
                    "Khớp một phần đáp án mẫu, cần bổ sung bước giải chi tiết (đối chiếu cục bộ dev).", "local-fallback", 15);
        }
        return new AiGradingOutput(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP), 0.70,
                "Câu trả lời chưa khớp với đáp án mẫu cho trước (đối chiếu cục bộ dev).", "local-fallback", 12);
    }

    private String normalize(String raw) {
        if (raw == null) return "";
        return raw.toLowerCase()
                .replace("$", "")
                .replaceAll("[,.;:()]", " ")
                .replaceAll("\\s+", " ")
                .trim();
    }
}
