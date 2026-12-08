package com.ems.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.http.HttpStatus;

import com.ems.audit.AuditEvent;
import com.ems.dto.request.ExamFeePolicyRequest;
import com.ems.dto.response.ExamFeePolicyResponse;
import com.ems.dto.response.ExamFeeQuoteResponse;
import com.ems.entity.CertificationFeePolicy;
import com.ems.enums.CertificationLevel;
import com.ems.exception.BusinessException;
import com.ems.repository.CertificationFeePolicyRepository;
import com.ems.service.AuditService;
import com.ems.util.ExamFee.OfferStatus;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ExamFeePolicyServiceImplTest {

	@Mock
	private CertificationFeePolicyRepository certificationFeePolicyRepository;

	@Mock
	private AuditService auditService;

	private ExamFeePolicyServiceImpl service;

	@BeforeEach
	void setUp() {
		service = new ExamFeePolicyServiceImpl(certificationFeePolicyRepository, auditService);
		when(certificationFeePolicyRepository.findByCertificationLevel(any())).thenReturn(Optional.empty());
		when(certificationFeePolicyRepository.saveAndFlush(any(CertificationFeePolicy.class)))
				.thenAnswer(invocation -> invocation.getArgument(0));
	}

	@Test
	void listShowsBuiltInFeesWhenNothingSaved() {
		when(certificationFeePolicyRepository.findAll()).thenReturn(List.of());

		List<ExamFeePolicyResponse> policies = service.listPolicies();

		assertThat(policies).extracting(ExamFeePolicyResponse::certificationLevel)
				.containsExactly(CertificationLevel.L1, CertificationLevel.L2, CertificationLevel.L3);
		assertThat(policies).extracting(ExamFeePolicyResponse::currentFee)
				.usingElementComparator(BigDecimal::compareTo)
				.containsExactly(new BigDecimal("999"), new BigDecimal("1999"), new BigDecimal("2499"));
		assertThat(policies).allSatisfy(policy -> {
			assertThat(policy.offerStatus()).isEqualTo(OfferStatus.NONE);
			assertThat(policy.version()).isNull();
		});
	}

	@Test
	void quoteReportsRunningOffer() {
		Instant endsAt = Instant.now().plus(2, ChronoUnit.DAYS);
		when(certificationFeePolicyRepository.findByCertificationLevel(CertificationLevel.L2)).thenReturn(Optional.of(
				CertificationFeePolicy.builder()
						.certificationLevel(CertificationLevel.L2)
						.baseFee(new BigDecimal("1999.00"))
						.offerFee(new BigDecimal("1499.00"))
						.offerLabel("Diwali offer")
						.offerEndsAt(endsAt)
						.build()));

		ExamFeeQuoteResponse quote = service.currentFee(CertificationLevel.L2);

		assertThat(quote.amount()).isEqualByComparingTo("1499.00");
		assertThat(quote.regularFee()).isEqualByComparingTo("1999.00");
		assertThat(quote.offerActive()).isTrue();
		assertThat(quote.offerLabel()).isEqualTo("Diwali offer");
		assertThat(quote.offerEndsAt()).isEqualTo(endsAt);
		assertThat(quote.currency()).isEqualTo("INR");
	}

	@Test
	void quoteHidesOfferThatHasNotStarted() {
		when(certificationFeePolicyRepository.findByCertificationLevel(CertificationLevel.L2)).thenReturn(Optional.of(
				CertificationFeePolicy.builder()
						.certificationLevel(CertificationLevel.L2)
						.baseFee(new BigDecimal("1999.00"))
						.offerFee(new BigDecimal("1499.00"))
						.offerLabel("New year offer")
						.offerStartsAt(Instant.now().plus(10, ChronoUnit.DAYS))
						.build()));

		ExamFeeQuoteResponse quote = service.currentFee(CertificationLevel.L2);

		assertThat(quote.amount()).isEqualByComparingTo("1999.00");
		assertThat(quote.offerActive()).isFalse();
		assertThat(quote.offerLabel()).isNull();
	}

	@Test
	void savesFeeAndOfferAndAudits() {
		Instant endsAt = Instant.now().plus(7, ChronoUnit.DAYS);

		ExamFeePolicyResponse saved = service.updatePolicy(CertificationLevel.L1,
				new ExamFeePolicyRequest(new BigDecimal("1200"), new BigDecimal("899.5"), "  Launch offer ", null,
						endsAt, null));

		assertThat(saved.baseFee()).isEqualByComparingTo("1200.00");
		assertThat(saved.offerFee()).isEqualByComparingTo("899.50");
		assertThat(saved.offerFee().scale()).isEqualTo(2);
		assertThat(saved.offerLabel()).isEqualTo("Launch offer");
		assertThat(saved.offerStatus()).isEqualTo(OfferStatus.ACTIVE);
		assertThat(saved.currentFee()).isEqualByComparingTo("899.50");
		verify(auditService).record(any(AuditEvent.class));
	}

	@Test
	void removingOfferPriceClearsLabelAndWindow() {
		CertificationFeePolicy existing = CertificationFeePolicy.builder()
				.id(5L)
				.version(3L)
				.certificationLevel(CertificationLevel.L1)
				.baseFee(new BigDecimal("999.00"))
				.offerFee(new BigDecimal("799.00"))
				.offerLabel("Old offer")
				.offerEndsAt(Instant.now().plus(1, ChronoUnit.DAYS))
				.build();
		when(certificationFeePolicyRepository.findByCertificationLevel(CertificationLevel.L1))
				.thenReturn(Optional.of(existing));

		ExamFeePolicyResponse saved = service.updatePolicy(CertificationLevel.L1,
				new ExamFeePolicyRequest(new BigDecimal("999"), null, "Old offer", null,
						Instant.now().plus(1, ChronoUnit.DAYS), 3L));

		assertThat(saved.offerFee()).isNull();
		assertThat(saved.offerLabel()).isNull();
		assertThat(saved.offerEndsAt()).isNull();
		assertThat(saved.offerStatus()).isEqualTo(OfferStatus.NONE);
	}

	@Test
	void refusesOfferNotBelowRegularFee() {
		assertRefused(new ExamFeePolicyRequest(new BigDecimal("999"), new BigDecimal("999"), null, null, null, null),
				"lower than the regular fee");
	}

	@Test
	void refusesOfferEndingBeforeItStarts() {
		Instant start = Instant.now().plus(5, ChronoUnit.DAYS);
		assertRefused(new ExamFeePolicyRequest(new BigDecimal("999"), new BigDecimal("499"), null, start,
				start.minus(1, ChronoUnit.HOURS), null), "end after it starts");
	}

	@Test
	void refusesOfferAlreadyOver() {
		assertRefused(new ExamFeePolicyRequest(new BigDecimal("999"), new BigDecimal("499"), null, null,
				Instant.now().minus(1, ChronoUnit.HOURS), null), "already in the past");
	}

	@Test
	void refusesStaleVersion() {
		when(certificationFeePolicyRepository.findByCertificationLevel(CertificationLevel.L1)).thenReturn(Optional.of(
				CertificationFeePolicy.builder()
						.id(5L)
						.version(4L)
						.certificationLevel(CertificationLevel.L1)
						.baseFee(new BigDecimal("999.00"))
						.build()));

		assertThatThrownBy(() -> service.updatePolicy(CertificationLevel.L1,
				new ExamFeePolicyRequest(new BigDecimal("1099"), null, null, null, null, 3L)))
				.isInstanceOf(BusinessException.class)
				.hasMessage(ExamFeePolicyServiceImpl.STALE_EDIT_MESSAGE);
		verify(certificationFeePolicyRepository, never()).saveAndFlush(any());
	}

	private void assertRefused(ExamFeePolicyRequest request, String messagePart) {
		assertThatThrownBy(() -> service.updatePolicy(CertificationLevel.L1, request))
				.isInstanceOf(BusinessException.class)
				.hasMessageContaining(messagePart)
				.extracting("status").isEqualTo(HttpStatus.BAD_REQUEST);
		verify(certificationFeePolicyRepository, never()).saveAndFlush(any());
	}
}
