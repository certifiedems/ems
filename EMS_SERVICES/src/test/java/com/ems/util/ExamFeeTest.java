package com.ems.util;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Instant;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.ems.entity.CertificationFeePolicy;
import com.ems.enums.CertificationLevel;
import com.ems.util.ExamFee.OfferStatus;

class ExamFeeTest {

    private static final Instant NOW = Instant.parse("2026-11-17T10:00:00Z");

    @Test
    @DisplayName("with nothing saved, each level keeps the fee it always had")
    void defaultsMatchTheOldConstants() {
        assertThat(ExamFee.payable(CertificationLevel.L1, null, NOW)).isEqualByComparingTo("999");
        assertThat(ExamFee.payable(CertificationLevel.L2, null, NOW)).isEqualByComparingTo("1999");
        assertThat(ExamFee.payable(CertificationLevel.L3, null, NOW)).isEqualByComparingTo("2499");
        assertThat(ExamFee.offerStatus(null, NOW)).isEqualTo(OfferStatus.NONE);
    }

    @Test
    @DisplayName("a saved fee with no offer is charged as is")
    void savedBaseFee() {
        CertificationFeePolicy policy = policy("1499.00", null, null, null);
        assertThat(ExamFee.payable(CertificationLevel.L2, policy, NOW)).isEqualByComparingTo("1499.00");
        assertThat(ExamFee.offerStatus(policy, NOW)).isEqualTo(OfferStatus.NONE);
    }

    @Test
    @DisplayName("an open-ended offer applies straight away")
    void openEndedOffer() {
        CertificationFeePolicy policy = policy("1999.00", "1499.00", null, null);
        assertThat(ExamFee.offerStatus(policy, NOW)).isEqualTo(OfferStatus.ACTIVE);
        assertThat(ExamFee.payable(CertificationLevel.L2, policy, NOW)).isEqualByComparingTo("1499.00");
    }

    @Test
    @DisplayName("an offer that has not started yet charges the regular fee")
    void scheduledOffer() {
        CertificationFeePolicy policy = policy("1999.00", "1499.00", NOW.plusSeconds(60), null);
        assertThat(ExamFee.offerStatus(policy, NOW)).isEqualTo(OfferStatus.SCHEDULED);
        assertThat(ExamFee.payable(CertificationLevel.L2, policy, NOW)).isEqualByComparingTo("1999.00");
    }

    @Test
    @DisplayName("the offer applies from its start, inclusive")
    void startIsInclusive() {
        CertificationFeePolicy policy = policy("1999.00", "1499.00", NOW, NOW.plusSeconds(3600));
        assertThat(ExamFee.offerStatus(policy, NOW)).isEqualTo(OfferStatus.ACTIVE);
    }

    @Test
    @DisplayName("the offer stops at its end, exclusive, and the regular fee returns")
    void endIsExclusive() {
        CertificationFeePolicy policy = policy("1999.00", "1499.00", null, NOW);
        assertThat(ExamFee.offerStatus(policy, NOW)).isEqualTo(OfferStatus.EXPIRED);
        assertThat(ExamFee.payable(CertificationLevel.L2, policy, NOW)).isEqualByComparingTo("1999.00");
        assertThat(ExamFee.offerStatus(policy, NOW.minusSeconds(1))).isEqualTo(OfferStatus.ACTIVE);
    }

    private static CertificationFeePolicy policy(String base, String offer, Instant startsAt, Instant endsAt) {
        return CertificationFeePolicy.builder()
                .certificationLevel(CertificationLevel.L2)
                .baseFee(new BigDecimal(base))
                .offerFee(offer == null ? null : new BigDecimal(offer))
                .offerStartsAt(startsAt)
                .offerEndsAt(endsAt)
                .build();
    }
}
