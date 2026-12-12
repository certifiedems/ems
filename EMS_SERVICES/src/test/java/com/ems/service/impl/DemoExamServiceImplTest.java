package com.ems.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyIterable;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.http.HttpStatus;

import com.ems.config.DemoExamProperties;
import com.ems.dto.request.ExamProgressSaveRequest;
import com.ems.dto.request.ExamResultSubmissionRequest;
import com.ems.dto.request.QuestionAnswerSubmissionRequest;
import com.ems.dto.response.DemoExamLevelResponse;
import com.ems.dto.response.DemoExamResultResponse;
import com.ems.dto.response.DemoExamStartResponse;
import com.ems.entity.DemoExamSession;
import com.ems.entity.Question;
import com.ems.entity.User;
import com.ems.enums.CertificationLevel;
import com.ems.enums.DemoExamStatus;
import com.ems.enums.QuestionSeverity;
import com.ems.exception.BusinessException;
import com.ems.exception.ResourceNotFoundException;
import com.ems.repository.DemoExamSessionRepository;
import com.ems.repository.QuestionRepository;
import com.ems.repository.UserRepository;
import com.ems.service.EffectiveProctoringPolicy;
import com.ems.service.ProctoringPolicyService;
import com.fasterxml.jackson.databind.ObjectMapper;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class DemoExamServiceImplTest {

	private static final String EMAIL = "candidate@example.com";

	@Mock
	private DemoExamSessionRepository demoExamSessionRepository;

	@Mock
	private QuestionRepository questionRepository;

	@Mock
	private UserRepository userRepository;

	@Mock
	private ProctoringPolicyService proctoringPolicyService;

	private final ObjectMapper objectMapper = new ObjectMapper();
	private DemoExamProperties properties;
	private DemoExamServiceImpl service;
	private User user;

	@BeforeEach
	void setUp() {
		properties = new DemoExamProperties();
		properties.setQuestionCount(3);
		properties.setDailyLimitPerLevel(2);
		service = new DemoExamServiceImpl(demoExamSessionRepository, questionRepository, userRepository,
				proctoringPolicyService, properties, objectMapper);

		user = new User();
		user.setId(7L);
		user.setEmail(EMAIL);
		when(userRepository.findByEmailIgnoreCase(EMAIL)).thenReturn(Optional.of(user));
		when(proctoringPolicyService.resolveForExam(null)).thenReturn(EffectiveProctoringPolicy.builtIn());
		when(demoExamSessionRepository.findFirstByUserAndCertificationLevelAndStatusOrderByStartedAtDesc(
				any(), any(), any())).thenReturn(Optional.empty());
		when(demoExamSessionRepository.saveAndFlush(any(DemoExamSession.class)))
				.thenAnswer(invocation -> invocation.getArgument(0));
		when(demoExamSessionRepository.save(any(DemoExamSession.class)))
				.thenAnswer(invocation -> invocation.getArgument(0));
	}

	// ── start ──────────────────────────────────────────────────────────────

	@Test
	void startDrawsOnlyFromTheDemoPoolCappedAtTheConfiguredCount() {
		List<Question> pool = List.of(question(1), question(2), question(3), question(4), question(5));
		when(questionRepository.findByCertificationLevelAndDemoTrueAndActiveTrue(CertificationLevel.L1))
				.thenReturn(pool);
		stubFindById(pool);

		DemoExamStartResponse response = service.start(EMAIL, CertificationLevel.L1);

		assertThat(response.resumed()).isFalse();
		assertThat(response.questionCount()).isEqualTo(3);
		assertThat(response.questionIds()).hasSize(3).doesNotHaveDuplicates()
				.allMatch(id -> id >= 1 && id <= 5);
		assertThat(response.remainingSeconds()).isBetween(14 * 60L, 15 * 60L);
		assertThat(response.firstQuestion().questionId()).isEqualTo(response.questionIds().get(0));
		assertThat(response.proctoringPolicy()).isNotNull();
		// The real bank is never asked for questions.
		verify(questionRepository, never()).findByCertificationLevelAndSeverityInAndActiveTrueAndDemoFalse(any(), any());
	}

	@Test
	void startUsesTheWholePoolWhenItIsSmallerThanTheConfiguredCount() {
		List<Question> pool = List.of(question(1), question(2));
		when(questionRepository.findByCertificationLevelAndDemoTrueAndActiveTrue(CertificationLevel.L1))
				.thenReturn(pool);
		stubFindById(pool);

		assertThat(service.start(EMAIL, CertificationLevel.L1).questionCount()).isEqualTo(2);
	}

	@Test
	void startIsRefusedWhenTheLevelHasNoDemoQuestions() {
		when(questionRepository.findByCertificationLevelAndDemoTrueAndActiveTrue(CertificationLevel.L2))
				.thenReturn(List.of());

		assertThatThrownBy(() -> service.start(EMAIL, CertificationLevel.L2))
				.isInstanceOf(BusinessException.class)
				.hasMessageContaining("isn't available");
	}

	@Test
	void startResumesTheRunningDemoInsteadOfOpeningAnother() {
		Question q1 = question(1);
		stubFindById(List.of(q1));
		DemoExamSession running = session(List.of(1L), Instant.now().plus(10, ChronoUnit.MINUTES));
		when(demoExamSessionRepository.findFirstByUserAndCertificationLevelAndStatusOrderByStartedAtDesc(
				user, CertificationLevel.L1, DemoExamStatus.IN_PROGRESS)).thenReturn(Optional.of(running));

		DemoExamStartResponse response = service.start(EMAIL, CertificationLevel.L1);

		assertThat(response.resumed()).isTrue();
		assertThat(response.sessionToken()).isEqualTo(running.getSessionToken());
		verify(demoExamSessionRepository, never()).saveAndFlush(any());
	}

	@Test
	void startScoresAnExpiredRunningDemoAndOpensAFreshOne() {
		Question q1 = question(1);
		stubFindById(List.of(q1));
		when(questionRepository.findByCertificationLevelAndDemoTrueAndActiveTrue(CertificationLevel.L1))
				.thenReturn(List.of(q1));
		DemoExamSession expired = session(List.of(1L), Instant.now().minus(5, ChronoUnit.MINUTES));
		when(demoExamSessionRepository.findFirstByUserAndCertificationLevelAndStatusOrderByStartedAtDesc(
				user, CertificationLevel.L1, DemoExamStatus.IN_PROGRESS)).thenReturn(Optional.of(expired));

		DemoExamStartResponse response = service.start(EMAIL, CertificationLevel.L1);

		assertThat(expired.getStatus()).isEqualTo(DemoExamStatus.SUBMITTED);
		assertThat(response.resumed()).isFalse();
		assertThat(response.sessionToken()).isNotEqualTo(expired.getSessionToken());
	}

	@Test
	void startIsRefusedOnceTheDailyLimitIsUsed() {
		when(demoExamSessionRepository.countByUserAndCertificationLevelAndStartedAtGreaterThanEqual(
				eq(user), eq(CertificationLevel.L1), any())).thenReturn(2L);

		assertThatThrownBy(() -> service.start(EMAIL, CertificationLevel.L1))
				.isInstanceOf(BusinessException.class)
				.satisfies(ex -> assertThat(((BusinessException) ex).getStatus()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS));
		verify(questionRepository, never()).findByCertificationLevelAndDemoTrueAndActiveTrue(any());
	}

	@Test
	void startIsRefusedWhenTheDemoIsSwitchedOff() {
		properties.setEnabled(false);

		assertThatThrownBy(() -> service.start(EMAIL, CertificationLevel.L1))
				.isInstanceOf(BusinessException.class)
				.satisfies(ex -> assertThat(((BusinessException) ex).getStatus()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE));
	}

	// ── submit and scoring ─────────────────────────────────────────────────

	@Test
	void submitScoresWithExactMatchMarking() {
		Question single = question(1, List.of("A"));
		Question multi = question(2, List.of("B", "C"));
		Question skipped = question(3, List.of("D"));
		when(questionRepository.findAllById(anyIterable())).thenReturn(List.of(single, multi, skipped));
		DemoExamSession running = session(List.of(1L, 2L, 3L), Instant.now().plus(5, ChronoUnit.MINUTES));
		stubSession(running);

		DemoExamResultResponse result = service.submit(EMAIL, running.getSessionToken(), submission(Map.of(
				1L, List.of("a"),          // right, case ignored
				2L, List.of("B"))));       // half of a multiple choice is wrong

		assertThat(result.correctAnswers()).isEqualTo(1);
		assertThat(result.attemptedQuestions()).isEqualTo(2);
		assertThat(result.totalQuestions()).isEqualTo(3);
		assertThat(result.percentage()).isEqualByComparingTo("33.33");
		assertThat(result.passed()).isFalse();
		assertThat(result.review()).hasSize(3);
		assertThat(result.review().get(0).correct()).isTrue();
		assertThat(result.review().get(1).correctOptions()).containsExactly("B", "C");
		assertThat(result.review().get(2).answered()).isFalse();
		assertThat(running.getStatus()).isEqualTo(DemoExamStatus.SUBMITTED);
	}

	@Test
	void submitPassesAtExactlyThePassMark() {
		properties.setPassingPercentage(new BigDecimal("50"));
		Question q1 = question(1, List.of("A"));
		Question q2 = question(2, List.of("A"));
		when(questionRepository.findAllById(anyIterable())).thenReturn(List.of(q1, q2));
		DemoExamSession running = session(List.of(1L, 2L), Instant.now().plus(5, ChronoUnit.MINUTES));
		running.setPassingPercentage(new BigDecimal("50"));
		stubSession(running);

		DemoExamResultResponse result = service.submit(EMAIL, running.getSessionToken(),
				submission(Map.of(1L, List.of("A"))));

		assertThat(result.passed()).isTrue();
	}

	@Test
	void submitAfterTheClockScoresTheAutosaveNotTheRequest() throws Exception {
		Question q1 = question(1, List.of("A"));
		Question q2 = question(2, List.of("A"));
		when(questionRepository.findAllById(anyIterable())).thenReturn(List.of(q1, q2));
		DemoExamSession expired = session(List.of(1L, 2L), Instant.now().minus(2, ChronoUnit.MINUTES));
		expired.setAnswersJson(objectMapper.writeValueAsString(Map.of("1", List.of("A"))));
		stubSession(expired);

		DemoExamResultResponse result = service.submit(EMAIL, expired.getSessionToken(),
				submission(Map.of(1L, List.of("A"), 2L, List.of("A"))));

		assertThat(result.correctAnswers()).isEqualTo(1);
		assertThat(result.submittedAt()).isEqualTo(expired.getExpiresAt());
	}

	@Test
	void submitIsIdempotent() {
		Question q1 = question(1, List.of("A"));
		when(questionRepository.findAllById(anyIterable())).thenReturn(List.of(q1));
		DemoExamSession running = session(List.of(1L), Instant.now().plus(5, ChronoUnit.MINUTES));
		stubSession(running);

		service.submit(EMAIL, running.getSessionToken(), submission(Map.of(1L, List.of("A"))));
		DemoExamResultResponse second = service.submit(EMAIL, running.getSessionToken(),
				submission(Map.of(1L, List.of("B"))));

		assertThat(second.correctAnswers()).isEqualTo(1);
	}

	@Test
	void submitDropsAnswersForQuestionsNotOnThePaper() throws Exception {
		Question q1 = question(1, List.of("A"));
		when(questionRepository.findAllById(anyIterable())).thenReturn(List.of(q1));
		DemoExamSession running = session(List.of(1L), Instant.now().plus(5, ChronoUnit.MINUTES));
		stubSession(running);

		service.submit(EMAIL, running.getSessionToken(), submission(Map.of(1L, List.of("A"), 99L, List.of("A"))));

		assertThat(objectMapper.readTree(running.getAnswersJson()).has("99")).isFalse();
	}

	// ── ownership, result and progress ─────────────────────────────────────

	@Test
	void anotherCandidatesTokenReadsAsNotFound() {
		UUID token = UUID.randomUUID();
		when(demoExamSessionRepository.findBySessionTokenAndUserEmailIgnoreCase(token, EMAIL))
				.thenReturn(Optional.empty());

		assertThatThrownBy(() -> service.getResult(EMAIL, token)).isInstanceOf(ResourceNotFoundException.class);
		assertThatThrownBy(() -> service.submit(EMAIL, token, submission(Map.of())))
				.isInstanceOf(ResourceNotFoundException.class);
	}

	@Test
	void resultIsHiddenUntilTheDemoIsSubmitted() {
		DemoExamSession running = session(List.of(1L), Instant.now().plus(5, ChronoUnit.MINUTES));
		stubSession(running);

		assertThatThrownBy(() -> service.getResult(EMAIL, running.getSessionToken()))
				.isInstanceOf(BusinessException.class)
				.hasMessageContaining("Submit");
	}

	@Test
	void progressIsRefusedOnceTimeIsUp() {
		DemoExamSession expired = session(List.of(1L), Instant.now().minus(5, ChronoUnit.MINUTES));
		stubSession(expired);

		assertThatThrownBy(() -> service.saveProgress(EMAIL, expired.getSessionToken(),
				new ExamProgressSaveRequest(List.of(), List.of(), 1)))
				.isInstanceOf(BusinessException.class)
				.hasMessageContaining("Time is up");
	}

	@Test
	void progressKeepsOnlyAnswersOnThePaper() throws Exception {
		DemoExamSession running = session(List.of(1L, 2L), Instant.now().plus(5, ChronoUnit.MINUTES));
		stubSession(running);

		service.saveProgress(EMAIL, running.getSessionToken(), new ExamProgressSaveRequest(
				List.of(new QuestionAnswerSubmissionRequest(1L, List.of("A")),
						new QuestionAnswerSubmissionRequest(42L, List.of("A"))),
				List.of(2L, 42L),
				9));

		assertThat(objectMapper.readTree(running.getAnswersJson()).has("42")).isFalse();
		assertThat(running.getMarkedForReviewJson()).isEqualTo("[2]");
		assertThat(running.getLastQuestionNumber()).isEqualTo(2);
	}

	@Test
	void levelsReportPoolSizeAndRemainingStarts() {
		when(questionRepository.countByCertificationLevelAndDemoTrueAndActiveTrue(CertificationLevel.L1)).thenReturn(8L);
		when(questionRepository.countByCertificationLevelAndDemoTrueAndActiveTrue(CertificationLevel.L2)).thenReturn(0L);
		when(questionRepository.countByCertificationLevelAndDemoTrueAndActiveTrue(CertificationLevel.L3)).thenReturn(2L);
		when(demoExamSessionRepository.countByUserAndCertificationLevelAndStartedAtGreaterThanEqual(
				eq(user), eq(CertificationLevel.L1), any())).thenReturn(1L);

		List<DemoExamLevelResponse> levels = service.getLevels(EMAIL);

		assertThat(levels).extracting(DemoExamLevelResponse::available).containsExactly(true, false, true);
		assertThat(levels).extracting(DemoExamLevelResponse::questionCount).containsExactly(3, 0, 2);
		assertThat(levels.get(0).startsLeftToday()).isEqualTo(1);
	}

	@Test
	void newSessionCapturesThePassMarkInForce() {
		Question q1 = question(1);
		stubFindById(List.of(q1));
		when(questionRepository.findByCertificationLevelAndDemoTrueAndActiveTrue(CertificationLevel.L1))
				.thenReturn(List.of(q1));
		properties.setPassingPercentage(new BigDecimal("70"));

		service.start(EMAIL, CertificationLevel.L1);

		ArgumentCaptor<DemoExamSession> saved = ArgumentCaptor.forClass(DemoExamSession.class);
		verify(demoExamSessionRepository).saveAndFlush(saved.capture());
		assertThat(saved.getValue().getPassingPercentage()).isEqualByComparingTo("70");
		assertThat(saved.getValue().getUser()).isSameAs(user);
	}

	// ── fixtures ───────────────────────────────────────────────────────────

	private Question question(long id) {
		return question(id, List.of("A"));
	}

	private Question question(long id, List<String> correct) {
		try {
			return Question.builder()
					.id(id)
					.questionCode("Q" + id)
					.certificationLevel(CertificationLevel.L1)
					.questionCategory("General")
					.questionType(correct.size() > 1 ? "Multiple Choice" : "Single Choice")
					.questionText("Question " + id)
					.optionsJson(objectMapper.writeValueAsString(List.of("A", "B", "C", "D")))
					.correctOptionsJson(objectMapper.writeValueAsString(correct))
					.severity(QuestionSeverity.LOW)
					.marks(BigDecimal.ONE)
					.demo(true)
					.build();
		} catch (Exception ex) {
			throw new IllegalStateException(ex);
		}
	}

	private void stubFindById(List<Question> questions) {
		for (Question question : questions) {
			when(questionRepository.findById(question.getId())).thenReturn(Optional.of(question));
		}
	}

	private DemoExamSession session(List<Long> paper, Instant expiresAt) {
		try {
			return DemoExamSession.builder()
					.id(1L)
					.sessionToken(UUID.randomUUID())
					.user(user)
					.certificationLevel(CertificationLevel.L1)
					.status(DemoExamStatus.IN_PROGRESS)
					.startedAt(expiresAt.minus(15, ChronoUnit.MINUTES))
					.expiresAt(expiresAt)
					.selectedQuestionIdsJson(objectMapper.writeValueAsString(paper))
					.totalQuestions(paper.size())
					.passingPercentage(properties.getPassingPercentage())
					.build();
		} catch (Exception ex) {
			throw new IllegalStateException(ex);
		}
	}

	private void stubSession(DemoExamSession session) {
		when(demoExamSessionRepository.findBySessionTokenAndUserEmailIgnoreCase(session.getSessionToken(), EMAIL))
				.thenReturn(Optional.of(session));
	}

	private ExamResultSubmissionRequest submission(Map<Long, List<String>> answers) {
		return new ExamResultSubmissionRequest(answers.entrySet().stream()
				.map(entry -> new QuestionAnswerSubmissionRequest(entry.getKey(), entry.getValue()))
				.toList());
	}
}
