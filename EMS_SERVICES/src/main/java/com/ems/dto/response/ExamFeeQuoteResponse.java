package com.ems.dto.response;

import java.math.BigDecimal;
import java.time.Instant;

import com.ems.enums.CertificationLevel;

/**
 * What a payment opened now costs at a level, for the candidate about to make it.
 *
 * @param amount       what the candidate will be charged
 * @param regularFee   the fee without any offer; equal to {@code amount} when none is running
 * @param currency     always INR today
 * @param offerActive  whether an offer is bringing the fee down right now
 * @param offerLabel   the offer's name, when one is running and has a name
 * @param offerEndsAt  when the running offer ends; null when it has no end or none is running
 */
public record ExamFeeQuoteResponse(
        CertificationLevel certificationLevel,
        BigDecimal amount,
        BigDecimal regularFee,
        String currency,
        boolean offerActive,
        String offerLabel,
        Instant offerEndsAt) {
}
