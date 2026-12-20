package com.eduplatform.backend.grading;

import java.math.BigDecimal;
import java.util.List;

/**
 * Port interface separating grading domain logic from AI provider implementation (SPEC §1, §6.2).
 * Can be switched to OpenAI or an external Python FastAPI/Flask service without changing callers.
 */
public interface AiGradingGateway {
    record MediaAttachment(String mimeType, byte[] bytes) {}

    record AiGradingInput(
            String questionPrompt,
            String referenceAnswer,
            String gradingRubricJson,
            BigDecimal maxScore,
            String studentTextLatex,
            List<MediaAttachment> studentImages
    ) {}

    record AiGradingOutput(
            BigDecimal awardedScore,
            double confidence,
            String feedback,
            String providerName,
            int tokensUsed
    ) {}

    AiGradingOutput grade(AiGradingInput input);
}
