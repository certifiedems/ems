package com.ems.dto.request;

import java.math.BigDecimal;
import java.time.Instant;

import com.ems.util.ExamFee;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * A level's exam fee and offer, as saved from the admin console.
 *
 * @param baseFee       the regular fee in INR
 * @param offerFee      the offer price in INR, below {@code baseFee}; null removes the offer
 *                      and with it the label and window
 * @param offerLabel    what candidates see the offer called; optional
 * @param offerStartsAt when the offer price starts to apply; null means immediately
 * @param offerEndsAt   when it stops; null means until removed
 * @param version       the version the admin loaded; a stale one is refused so a second
 *                      admin's save is not silently overwritten. Null skips the check.
 */
public record ExamFeePolicyRequest(

        @NotNull(message = "baseFee is required")
        @DecimalMin(value = ExamFee.MIN_FEE, message = "baseFee must be at least {value}")
        @DecimalMax(value = ExamFee.MAX_FEE, message = "baseFee must not exceed {value}")
        @Digits(integer = 10, fraction = 2, message = "baseFee can have at most 2 decimal places")
        BigDecimal baseFee,

        @DecimalMin(value = ExamFee.MIN_FEE, message = "offerFee must be at least {value}")
        @DecimalMax(value = ExamFee.MAX_FEE, message = "offerFee must not exceed {value}")
        @Digits(integer = 10, fraction = 2, message = "offerFee can have at most 2 decimal places")
        BigDecimal offerFee,

        @Size(max = ExamFee.MAX_OFFER_LABEL_LENGTH, message = "offerLabel must be at most {max} characters")
        String offerLabel,

        Instant offerStartsAt,

        Instant offerEndsAt,

        Long version) {
}
