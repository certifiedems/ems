package com.ems.dto.response;

import java.math.BigDecimal;
import java.util.UUID;

import com.ems.enums.CertificationLevel;

/**
 * Whether a candidate can sit a demo at one level right now, and what it is.
 *
 * @param available           false when the level has no demo questions yet, or the demo is switched off
 * @param questionCount       questions the paper will have: the configured count, or fewer if the pool is smaller
 * @param startsLeftToday     demo sittings the candidate may still start at this level today (UTC)
 * @param runningSessionToken a demo at this level the candidate can rejoin, or null
 */
public record DemoExamLevelResponse(
        CertificationLevel level,
        boolean available,
        int questionCount,
        int durationMinutes,
        BigDecimal passingPercentage,
        int startsLeftToday,
        UUID runningSessionToken) {
}
