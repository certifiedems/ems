package com.ems.util;

import java.math.BigDecimal;
import java.time.Instant;

import com.ems.entity.CertificationFeePolicy;
import com.ems.enums.CertificationLevel;

/**
 * What an exam costs at a level, and whether an offer is bringing it down.
 *
 * <p>Kept apart from the service so the payment that charges a candidate and
 * the screen that quotes them read the same rule: an offer price applies only
 * between its start and end, and a quote outside that window is the regular
 * fee.</p>
 */
public final class ExamFee {

    /** Smallest fee Razorpay will open an order for, in rupees. */
    public static final String MIN_FEE = "1";

    /** A sanity ceiling, so a mistyped extra zero is refused rather than billed. */
    public static final String MAX_FEE = "1000000";

    public static final int MAX_OFFER_LABEL_LENGTH = 80;

    private ExamFee() {
    }

    /** Where an offer stands at a given moment. */
    public enum OfferStatus {
        /** No offer price is set. */
        NONE,
        /** Set, but its start is still ahead. */
        SCHEDULED,
        /** Running: the offer price is what candidates pay. */
        ACTIVE,
        /** Its end has passed; candidates pay the regular fee again. */
        EXPIRED
    }

    /** The fee a level is charged when no administrator has saved one. */
    public static BigDecimal defaultFee(CertificationLevel level) {
        return switch (level) {
            case L1 -> BigDecimal.valueOf(999);
            case L2 -> BigDecimal.valueOf(1999);
            case L3 -> BigDecimal.valueOf(2499);
        };
    }

    /** The regular fee: the saved one, or the built-in one when nothing is saved. */
    public static BigDecimal baseFee(CertificationLevel level, CertificationFeePolicy policy) {
        return policy == null || policy.getBaseFee() == null ? defaultFee(level) : policy.getBaseFee();
    }

    public static OfferStatus offerStatus(CertificationFeePolicy policy, Instant now) {
        if (policy == null || policy.getOfferFee() == null) {
            return OfferStatus.NONE;
        }
        if (policy.getOfferStartsAt() != null && now.isBefore(policy.getOfferStartsAt())) {
            return OfferStatus.SCHEDULED;
        }
        // The end is exclusive: an offer "until 23:59" is over at 23:59.
        if (policy.getOfferEndsAt() != null && !now.isBefore(policy.getOfferEndsAt())) {
            return OfferStatus.EXPIRED;
        }
        return OfferStatus.ACTIVE;
    }

    /** The amount a payment opened at {@code now} is charged. */
    public static BigDecimal payable(CertificationLevel level, CertificationFeePolicy policy, Instant now) {
        return offerStatus(policy, now) == OfferStatus.ACTIVE ? policy.getOfferFee() : baseFee(level, policy);
    }
}
