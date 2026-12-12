package com.ems.service.impl;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ems.audit.AuditEvent;
import com.ems.audit.AuditEventType;
import com.ems.audit.AuditOutcome;
import com.ems.dto.request.ExamFeePolicyRequest;
import com.ems.dto.response.ExamFeePolicyResponse;
import com.ems.dto.response.ExamFeeQuoteResponse;
import com.ems.entity.CertificationFeePolicy;
import com.ems.enums.CertificationLevel;
import com.ems.exception.BusinessException;
import com.ems.repository.CertificationFeePolicyRepository;
import com.ems.service.AuditService;
import com.ems.service.ExamFeePolicyService;
import com.ems.util.ExamFee;
import com.ems.util.ExamFee.OfferStatus;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.data.mode", havingValue = "sql", matchIfMissing = true)
@Transactional
public class ExamFeePolicyServiceImpl implements ExamFeePolicyService {

	static final String STALE_EDIT_MESSAGE =
			"This level's exam fee was changed by someone else while you were editing. Reload to see the latest value.";

	/** Fees are billed in INR only; Razorpay orders and receipts assume it. */
	static final String CURRENCY = "INR";

	private final CertificationFeePolicyRepository certificationFeePolicyRepository;
	private final AuditService auditService;

	@Override
	@Transactional(readOnly = true)
	public ExamFeeQuoteResponse currentFee(CertificationLevel level) {
		CertificationFeePolicy policy = certificationFeePolicyRepository.findByCertificationLevel(level).orElse(null);
		Instant now = Instant.now();
		boolean offerActive = ExamFee.offerStatus(policy, now) == OfferStatus.ACTIVE;
		return new ExamFeeQuoteResponse(
				level,
				ExamFee.payable(level, policy, now),
				ExamFee.baseFee(level, policy),
				CURRENCY,
				offerActive,
				offerActive ? policy.getOfferLabel() : null,
				offerActive ? policy.getOfferEndsAt() : null);
	}

	@Override
	@Transactional(readOnly = true)
	public List<ExamFeePolicyResponse> listPolicies() {
		Map<CertificationLevel, CertificationFeePolicy> saved = new EnumMap<>(CertificationLevel.class);
		certificationFeePolicyRepository.findAll()
				.forEach(policy -> saved.put(policy.getCertificationLevel(), policy));
		Instant now = Instant.now();
		return Arrays.stream(CertificationLevel.values())
				.map(level -> toResponse(level, saved.get(level), now))
				.toList();
	}

	@Override
	public ExamFeePolicyResponse updatePolicy(CertificationLevel level, ExamFeePolicyRequest request) {
		BigDecimal baseFee = money(request.baseFee());
		BigDecimal offerFee = request.offerFee() == null ? null : money(request.offerFee());
		validateOffer(baseFee, offerFee, request.offerStartsAt(), request.offerEndsAt());

		CertificationFeePolicy policy = certificationFeePolicyRepository.findByCertificationLevel(level)
				.orElseGet(() -> CertificationFeePolicy.builder().certificationLevel(level).build());
		if (policy.getId() != null && request.version() != null && !request.version().equals(policy.getVersion())) {
			throw new BusinessException(STALE_EDIT_MESSAGE, HttpStatus.CONFLICT);
		}

		String previous = describe(level, policy.getId() == null ? null : policy);

		policy.setBaseFee(baseFee);
		policy.setOfferFee(offerFee);
		// The label and window belong to the offer: removing the price removes them,
		// so a stale "Diwali offer" can never reappear when a new offer is added.
		policy.setOfferLabel(offerFee == null ? null : blankToNull(request.offerLabel()));
		policy.setOfferStartsAt(offerFee == null ? null : request.offerStartsAt());
		policy.setOfferEndsAt(offerFee == null ? null : request.offerEndsAt());

		CertificationFeePolicy saved;
		try {
			saved = certificationFeePolicyRepository.saveAndFlush(policy);
		} catch (ObjectOptimisticLockingFailureException | DataIntegrityViolationException ex) {
			// Another admin saved this level first, or created its first row a
			// moment earlier: the version and the unique level each let exactly
			// one of the two through.
			throw new BusinessException(STALE_EDIT_MESSAGE, HttpStatus.CONFLICT);
		}

		String now = describe(level, saved);
		log.info("Exam fee saved: level={} {} (was {})", level, now, previous);
		auditService.record(AuditEvent.builder()
				.eventType(AuditEventType.ADMIN_ACTION)
				.outcome(AuditOutcome.SUCCESS)
				.targetType("FEE_POLICY")
				.targetId(level.name())
				.description("Set " + level + " exam fee to " + now + " (was " + previous + ")")
				.build());
		return toResponse(level, saved, Instant.now());
	}

	/**
	 * The rules the bean annotations cannot express, because they relate one
	 * field to another. The database checks the same ones as a backstop.
	 */
	private static void validateOffer(BigDecimal baseFee, BigDecimal offerFee, Instant startsAt, Instant endsAt) {
		if (offerFee == null) {
			return;
		}
		if (offerFee.compareTo(baseFee) >= 0) {
			throw new BusinessException("The offer price must be lower than the regular fee", HttpStatus.BAD_REQUEST);
		}
		if (startsAt != null && endsAt != null && !endsAt.isAfter(startsAt)) {
			throw new BusinessException("The offer must end after it starts", HttpStatus.BAD_REQUEST);
		}
		if (endsAt != null && !endsAt.isAfter(Instant.now())) {
			throw new BusinessException("The offer end time is already in the past", HttpStatus.BAD_REQUEST);
		}
	}

	/** Rupees and paise, exactly as the payment row and Razorpay will hold them. */
	private static BigDecimal money(BigDecimal amount) {
		return amount.setScale(2, RoundingMode.HALF_UP);
	}

	private static String blankToNull(String value) {
		return value == null || value.isBlank() ? null : value.trim();
	}

	/** A one-line summary for the audit log, e.g. "1999.00 INR, offer 1499.00 INR until 2026-11-30T18:29:00Z". */
	private static String describe(CertificationLevel level, CertificationFeePolicy policy) {
		StringBuilder line = new StringBuilder()
				.append(ExamFee.baseFee(level, policy).toPlainString()).append(' ').append(CURRENCY);
		if (policy != null && policy.getOfferFee() != null) {
			line.append(", offer ").append(policy.getOfferFee().toPlainString()).append(' ').append(CURRENCY);
			if (policy.getOfferLabel() != null) {
				line.append(" \"").append(policy.getOfferLabel()).append('"');
			}
			if (policy.getOfferStartsAt() != null) {
				line.append(" from ").append(policy.getOfferStartsAt());
			}
			if (policy.getOfferEndsAt() != null) {
				line.append(" until ").append(policy.getOfferEndsAt());
			}
		}
		return line.toString();
	}

	/**
	 * @param saved the level's own row, or null while it still has the built-in fee
	 */
	private static ExamFeePolicyResponse toResponse(CertificationLevel level, CertificationFeePolicy saved, Instant now) {
		return new ExamFeePolicyResponse(
				level,
				ExamFee.baseFee(level, saved),
				saved == null ? null : saved.getOfferFee(),
				saved == null ? null : saved.getOfferLabel(),
				saved == null ? null : saved.getOfferStartsAt(),
				saved == null ? null : saved.getOfferEndsAt(),
				ExamFee.offerStatus(saved, now),
				ExamFee.payable(level, saved, now),
				saved == null ? null : saved.getVersion(),
				saved == null ? null : lastEditedBy(saved),
				saved == null ? null : lastEditedAt(saved));
	}

	private static String lastEditedBy(CertificationFeePolicy policy) {
		return policy.getUpdatedBy() != null ? policy.getUpdatedBy() : policy.getCreatedBy();
	}

	/** Spring Data's default auditing clock stamps local time in the JVM's zone. */
	private static Instant lastEditedAt(CertificationFeePolicy policy) {
		LocalDateTime editedAt = policy.getUpdatedDate() != null ? policy.getUpdatedDate() : policy.getCreatedDate();
		return editedAt == null ? null : editedAt.atZone(ZoneId.systemDefault()).toInstant();
	}
}
