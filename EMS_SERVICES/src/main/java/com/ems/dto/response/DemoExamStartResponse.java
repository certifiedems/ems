package com.ems.dto.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.ems.enums.CertificationLevel;

/**
 * A demo sitting, started or rejoined.
 *
 * <p>Shaped after {@link ExamStartResponse} so the exam screen can run a demo
 * with the same code it runs a real exam with. The proctoring rules travel with
 * it because a demo has no application to look them up by; they are the
 * default rules, so the candidate rehearses against what the real exam checks.
 * The server records nothing a demo's proctoring detects.</p>
 *
 * @param remainingSeconds seconds left, measured on the server from when the sitting began
 * @param resumed          true when this call rejoined a sitting already running
 * @param savedProgress    the autosaved draft on a resume; null on a fresh start
 */
public record DemoExamStartResponse(
        UUID sessionToken,
        CertificationLevel certificationLevel,
        Instant startedAt,
        Instant expiresAt,
        int questionCount,
        List<Long> questionIds,
        ExamQuestionPayloadResponse firstQuestion,
        long remainingSeconds,
        boolean resumed,
        ExamProgressResponse savedProgress,
        int durationMinutes,
        BigDecimal passingPercentage,
        CandidateProctoringPolicyResponse proctoringPolicy) {
}
