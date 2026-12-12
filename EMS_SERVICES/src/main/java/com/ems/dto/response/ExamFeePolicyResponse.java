package com.ems.dto.response;

import java.math.BigDecimal;
import java.time.Instant;

import com.ems.enums.CertificationLevel;
import com.ems.util.ExamFee.OfferStatus;

/**
 * A level's exam fee and offer, as the admin console edits it.
 */
public record ExamFeePolicyResponse(

        CertificationLevel certificationLevel,

        /** The regular fee; the built-in one until this level is saved. */
        BigDecimal baseFee,

        /** Null when there is no offer. */
        BigDecimal offerFee,

        String offerLabel,

        Instant offerStartsAt,

        Instant offerEndsAt,

        /** Where the offer stands right now. */
        OfferStatus offerStatus,

        /** What a candidate paying right now is charged. */
        BigDecimal currentFee,

        /** Null until this level has been saved. Echo it back on save. */
        Long version,

        /** Who last saved this level; null while it is still the built-in fee. */
        String updatedBy,

        Instant updatedAt) {
}
