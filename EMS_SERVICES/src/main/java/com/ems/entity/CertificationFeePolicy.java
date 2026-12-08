package com.ems.entity;

import java.math.BigDecimal;
import java.time.Instant;

import com.ems.enums.CertificationLevel;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * The exam fee at a certification level, with an optional offer price.
 *
 * <p>One row per level, saved from the admin console. A level with no row is
 * charged its built-in fee — see {@link com.ems.util.ExamFee#defaultFee}.</p>
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = true, of = "id")
@Entity
@Table(name = "certification_fee_policies")
public class CertificationFeePolicy extends BaseAuditEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(name = "certification_level", nullable = false, unique = true, length = 10)
    private CertificationLevel certificationLevel;

    /** The regular fee, charged whenever no offer is running. */
    @Column(name = "base_fee", nullable = false, precision = 12, scale = 2)
    private BigDecimal baseFee;

    /** The offer price; null when there is no offer. */
    @Column(name = "offer_fee", precision = 12, scale = 2)
    private BigDecimal offerFee;

    /** What candidates see the offer called, e.g. "Diwali offer". */
    @Column(name = "offer_label", length = 80)
    private String offerLabel;

    /** Null means the offer runs from the moment it is saved. */
    @Column(name = "offer_starts_at")
    private Instant offerStartsAt;

    /** Null means the offer runs until an administrator removes it. */
    @Column(name = "offer_ends_at")
    private Instant offerEndsAt;

    /** Guards against two administrators overwriting each other. */
    @Version
    @Column(name = "version", nullable = false)
    private Long version;
}
