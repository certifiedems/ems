package com.ems.dto.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.ems.enums.CertificationLevel;
import com.ems.enums.QuestionType;

/**
 * The score of a submitted demo, with every question and its correct answer.
 *
 * <p>Answers are only ever revealed here, after the sitting is submitted, and
 * only for demo questions: the demo pool shares nothing with the real bank.</p>
 *
 * @param review one entry per question in paper order; null in history listings
 */
public record DemoExamResultResponse(
        UUID sessionToken,
        CertificationLevel certificationLevel,
        Instant startedAt,
        Instant submittedAt,
        int totalQuestions,
        int attemptedQuestions,
        int correctAnswers,
        BigDecimal obtainedMarks,
        BigDecimal totalMarks,
        BigDecimal percentage,
        BigDecimal passingPercentage,
        boolean passed,
        List<ReviewItem> review) {

    public record ReviewItem(
            int questionNumber,
            Long questionId,
            String questionText,
            QuestionType questionType,
            List<String> options,
            List<String> selectedOptions,
            List<String> correctOptions,
            boolean answered,
            boolean correct) {
    }
}
