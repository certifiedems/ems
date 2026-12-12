package com.ems.service.impl;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ems.config.DemoExamProperties;
import com.ems.dto.request.ExamProgressSaveRequest;
import com.ems.dto.request.ExamResultSubmissionRequest;
import com.ems.dto.request.QuestionAnswerSubmissionRequest;
import com.ems.dto.response.CandidateProctoringPolicyResponse;
import com.ems.dto.response.DemoExamLevelResponse;
import com.ems.dto.response.DemoExamResultResponse;
import com.ems.dto.response.DemoExamStartResponse;
import com.ems.dto.response.ExamProgressResponse;
import com.ems.dto.response.ExamSessionQuestionResponse;
import com.ems.entity.DemoExamSession;
import com.ems.entity.Question;
import com.ems.entity.User;
import com.ems.enums.CertificationLevel;
import com.ems.enums.DemoExamStatus;
import com.ems.exception.BusinessException;
import com.ems.exception.ResourceNotFoundException;
import com.ems.repository.DemoExamSessionRepository;
import com.ems.repository.QuestionRepository;
import com.ems.repository.UserRepository;
import com.ems.service.DemoExamService;
import com.ems.service.EffectiveProctoringPolicy;
import com.ems.service.ProctoringPolicyService;
import com.ems.util.AnswerMarking;
import com.ems.util.QuestionPayloads;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * The free demo exam.
 *
 * <p>Everything here reads and writes {@code demo_exam_sessions} and the demo
 * question pool, and nothing else that belongs to the exam journey: no
 * application, payment, exam session, attempt, violation or certification is
 * ever created or read. A demo therefore cannot spend an attempt, unlock a
 * level, or appear in a real result, report or certificate.</p>
 *
 * <p>The timer is enforced here, not trusted to the browser. A submit that
 * arrives after the clock (plus a short grace) is scored from the last
 * autosave, and a sitting abandoned past its clock is scored the same way the
 * next time the candidate opens the demo.</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.data.mode", havingValue = "sql", matchIfMissing = true)
@Transactional
public class DemoExamServiceImpl implements DemoExamService {

	private static final int HISTORY_LIMIT = 10;
	private static final BigDecimal HUNDRED = new BigDecimal("100");

	private static final TypeReference<List<Long>> LONG_LIST_TYPE = new TypeReference<>() {
	};

	/** Answer drafts are keyed by question id as a string, as on a real session. */
	private static final TypeReference<Map<String, List<String>>> ANSWER_MAP_TYPE = new TypeReference<>() {
	};

	private final DemoExamSessionRepository demoExamSessionRepository;
	private final QuestionRepository questionRepository;
	private final UserRepository userRepository;
	private final ProctoringPolicyService proctoringPolicyService;
	private final DemoExamProperties properties;
	private final ObjectMapper objectMapper;

	@Override
	public List<DemoExamLevelResponse> getLevels(String email) {
		User user = findUser(email);
		Instant now = Instant.now();
		List<DemoExamLevelResponse> levels = new ArrayList<>();
		for (CertificationLevel level : CertificationLevel.values()) {
			long poolSize = questionRepository.countByCertificationLevelAndDemoTrueAndActiveTrue(level);

			// Settles a sitting left past its clock, so it neither shows as
			// rejoinable nor blocks a fresh start.
			UUID running = demoExamSessionRepository
					.findFirstByUserAndCertificationLevelAndStatusOrderByStartedAtDesc(
							user, level, DemoExamStatus.IN_PROGRESS)
					.filter(session -> !finalizeIfExpired(session, now))
					.map(DemoExamSession::getSessionToken)
					.orElse(null);

			levels.add(new DemoExamLevelResponse(
					level,
					properties.isEnabled() && poolSize > 0,
					(int) Math.min(properties.getQuestionCount(), poolSize),
					properties.getDurationMinutes(),
					properties.getPassingPercentage(),
					startsLeftToday(user, level, now),
					running));
		}
		return levels;
	}

	@Override
	@Transactional(readOnly = true)
	public CandidateProctoringPolicyResponse getPolicy() {
		return practicePolicy();
	}

	@Override
	public DemoExamStartResponse start(String email, CertificationLevel level) {
		requireEnabled();
		User user = findUser(email);
		Instant now = Instant.now();

		DemoExamSession running = demoExamSessionRepository
				.findFirstByUserAndCertificationLevelAndStatusOrderByStartedAtDesc(
						user, level, DemoExamStatus.IN_PROGRESS)
				.orElse(null);
		if (running != null && !finalizeIfExpired(running, now)) {
			return toStartResponse(running, true, now);
		}

		if (startsLeftToday(user, level, now) <= 0) {
			throw new BusinessException(
					"You have used today's " + properties.getDailyLimitPerLevel() + " demo attempts for " + level
							+ ". Try again tomorrow.",
					HttpStatus.TOO_MANY_REQUESTS);
		}

		List<Question> pool = new ArrayList<>(
				questionRepository.findByCertificationLevelAndDemoTrueAndActiveTrue(level));
		if (pool.isEmpty()) {
			throw new BusinessException("The " + level + " demo exam isn't available yet.", HttpStatus.BAD_REQUEST);
		}
		Collections.shuffle(pool);
		List<Long> paper = pool.subList(0, Math.min(properties.getQuestionCount(), pool.size())).stream()
				.map(Question::getId)
				.toList();

		DemoExamSession session = DemoExamSession.builder()
				.sessionToken(UUID.randomUUID())
				.user(user)
				.certificationLevel(level)
				.status(DemoExamStatus.IN_PROGRESS)
				.startedAt(now)
				.expiresAt(now.plus(Duration.ofMinutes(properties.getDurationMinutes())))
				.selectedQuestionIdsJson(writeJson(paper))
				.totalQuestions(paper.size())
				.passingPercentage(properties.getPassingPercentage())
				.build();

		DemoExamSession saved;
		try {
			saved = demoExamSessionRepository.saveAndFlush(session);
		} catch (DataIntegrityViolationException ex) {
			// Another tab won the race to start: uq_demo_exam_sessions_in_progress.
			throw new BusinessException("A demo for " + level + " is already starting. Refresh to rejoin it.",
					HttpStatus.CONFLICT);
		}

		log.info("Demo exam started level={} sessionToken={} questionCount={}",
				level, saved.getSessionToken(), paper.size());
		return toStartResponse(saved, false, now);
	}

	@Override
	@Transactional(readOnly = true)
	public ExamSessionQuestionResponse getQuestion(String email, UUID sessionToken, int questionNumber) {
		DemoExamSession session = findSession(email, sessionToken);
		requireRunning(session, Instant.now());

		List<Long> paper = readLongList(session.getSelectedQuestionIdsJson());
		if (questionNumber < 1 || questionNumber > paper.size()) {
			throw new BusinessException(
					String.format("Question number must be between 1 and %d", paper.size()),
					HttpStatus.BAD_REQUEST);
		}

		Question question = questionRepository.findById(paper.get(questionNumber - 1))
				.orElseThrow(() -> new ResourceNotFoundException("Question not found in demo"));
		return new ExamSessionQuestionResponse(
				sessionToken,
				questionNumber,
				paper.size(),
				QuestionPayloads.toPayload(question, objectMapper));
	}

	@Override
	public ExamProgressResponse saveProgress(String email, UUID sessionToken, ExamProgressSaveRequest request) {
		DemoExamSession session = findSession(email, sessionToken);
		Instant now = Instant.now();
		requireRunning(session, now);

		List<Long> paper = readLongList(session.getSelectedQuestionIdsJson());
		Set<Long> onPaper = new HashSet<>(paper);
		List<Long> marked = request.markedForReview() == null
				? List.of()
				: request.markedForReview().stream().filter(onPaper::contains).toList();

		session.setAnswersJson(writeJson(answersOnPaper(request.answers(), onPaper)));
		session.setMarkedForReviewJson(writeJson(marked));
		session.setLastQuestionNumber(request.currentQuestionNumber() == null
				? null
				: Math.min(Math.max(request.currentQuestionNumber(), 1), paper.size()));
		session.setProgressSavedAt(now);

		return toProgressResponse(demoExamSessionRepository.save(session), now);
	}

	@Override
	@Transactional(readOnly = true)
	public ExamProgressResponse getProgress(String email, UUID sessionToken) {
		DemoExamSession session = findSession(email, sessionToken);
		Instant now = Instant.now();
		ExamProgressResponse progress = toProgressResponse(session, now);
		return progress != null
				? progress
				: new ExamProgressResponse(sessionToken, List.of(), List.of(), null, null, remainingSeconds(session, now));
	}

	@Override
	public DemoExamResultResponse submit(String email, UUID sessionToken, ExamResultSubmissionRequest request) {
		DemoExamSession session = findSession(email, sessionToken);
		Instant now = Instant.now();

		if (session.getStatus() == DemoExamStatus.SUBMITTED) {
			return toResultResponse(session, true);
		}

		if (isPastGrace(session, now)) {
			// Too late for the answers in this request to count: what the
			// server holds is what the candidate had in before time ran out.
			finalizeFromDraft(session);
		} else {
			Set<Long> onPaper = new HashSet<>(readLongList(session.getSelectedQuestionIdsJson()));
			score(session, answersOnPaper(request.answers(), onPaper), now);
		}
		return toResultResponse(demoExamSessionRepository.save(session), true);
	}

	@Override
	public DemoExamResultResponse getResult(String email, UUID sessionToken) {
		DemoExamSession session = findSession(email, sessionToken);
		if (session.getStatus() != DemoExamStatus.SUBMITTED && !finalizeIfExpired(session, Instant.now())) {
			throw new BusinessException("Submit the demo to see your result.", HttpStatus.BAD_REQUEST);
		}
		return toResultResponse(session, true);
	}

	@Override
	@Transactional(readOnly = true)
	public List<DemoExamResultResponse> getHistory(String email) {
		User user = findUser(email);
		return demoExamSessionRepository.findByUserOrderByStartedAtDesc(user, PageRequest.of(0, HISTORY_LIMIT))
				.stream()
				.filter(session -> session.getStatus() == DemoExamStatus.SUBMITTED)
				.map(session -> toResultResponse(session, false))
				.toList();
	}

	// ── Scoring ────────────────────────────────────────────────────────────

	/**
	 * Scores a sitting that ran past its clock from its last autosave, if it
	 * did. Returns true when it was finalized, so callers know it is no longer
	 * running.
	 */
	private boolean finalizeIfExpired(DemoExamSession session, Instant now) {
		if (session.getStatus() != DemoExamStatus.IN_PROGRESS || !isPastGrace(session, now)) {
			return false;
		}
		finalizeFromDraft(session);
		demoExamSessionRepository.save(session);
		log.info("Demo exam scored from autosave after time ran out sessionToken={}", session.getSessionToken());
		return true;
	}

	private void finalizeFromDraft(DemoExamSession session) {
		// Stamped with the moment time ran out, which is when it really ended.
		score(session, readAnswerMap(session.getAnswersJson()), session.getExpiresAt());
	}

	private void score(DemoExamSession session, Map<String, List<String>> answers, Instant submittedAt) {
		List<Long> paper = readLongList(session.getSelectedQuestionIdsJson());
		Map<Long, Question> questions = questionsById(paper);

		int attempted = 0;
		int correct = 0;
		BigDecimal obtained = BigDecimal.ZERO;
		BigDecimal total = BigDecimal.ZERO;
		for (Long questionId : paper) {
			Question question = questions.get(questionId);
			if (question == null) {
				// Deleted since the paper was drawn: nothing to mark it against.
				continue;
			}
			List<String> selected = answers.get(String.valueOf(questionId));
			BigDecimal marks = question.getMarks() == null ? BigDecimal.ONE : question.getMarks();
			total = total.add(marks);
			if (AnswerMarking.isAnswered(selected)) {
				attempted++;
			}
			if (AnswerMarking.isCorrect(selected, correctOptions(question))) {
				correct++;
				obtained = obtained.add(marks);
			}
		}

		BigDecimal percentage = total.signum() == 0
				? BigDecimal.ZERO.setScale(2)
				: obtained.multiply(HUNDRED).divide(total, 2, RoundingMode.HALF_UP);

		session.setAnswersJson(writeJson(answers));
		session.setAttemptedQuestions(attempted);
		session.setCorrectAnswers(correct);
		session.setObtainedMarks(obtained);
		session.setTotalMarks(total);
		session.setPercentage(percentage);
		session.setPassed(percentage.compareTo(session.getPassingPercentage()) >= 0);
		session.setStatus(DemoExamStatus.SUBMITTED);
		session.setSubmittedAt(submittedAt);
	}

	// ── Responses ──────────────────────────────────────────────────────────

	private DemoExamStartResponse toStartResponse(DemoExamSession session, boolean resumed, Instant now) {
		List<Long> paper = readLongList(session.getSelectedQuestionIdsJson());
		Question first = questionRepository.findById(paper.get(0))
				.orElseThrow(() -> new ResourceNotFoundException("Question not found in demo"));
		return new DemoExamStartResponse(
				session.getSessionToken(),
				session.getCertificationLevel(),
				session.getStartedAt(),
				session.getExpiresAt(),
				paper.size(),
				paper,
				QuestionPayloads.toPayload(first, objectMapper),
				remainingSeconds(session, now),
				resumed,
				resumed ? toProgressResponse(session, now) : null,
				(int) Duration.between(session.getStartedAt(), session.getExpiresAt()).toMinutes(),
				session.getPassingPercentage(),
				practicePolicy());
	}

	/**
	 * The default proctoring rules, so the demo checks what a real exam checks.
	 * They are only advice to the exam screen here: a demo reports nothing to
	 * the server and is never ended by a strike.
	 */
	private CandidateProctoringPolicyResponse practicePolicy() {
		EffectiveProctoringPolicy policy = proctoringPolicyService.resolveForExam(null);
		return new CandidateProctoringPolicyResponse(
				null,
				policy.strikeLimit(),
				policy.voiceMinDbAboveFloor(),
				policy.backgroundNoiseMinDbAboveFloor(),
				policy.unidentifiedSoundMinDbAboveFloor(),
				policy.configurableRules());
	}

	private ExamProgressResponse toProgressResponse(DemoExamSession session, Instant now) {
		if (session.getProgressSavedAt() == null) {
			return null;
		}
		List<ExamProgressResponse.SavedAnswer> answers = readAnswerMap(session.getAnswersJson()).entrySet().stream()
				.map(entry -> new ExamProgressResponse.SavedAnswer(
						Long.valueOf(entry.getKey()),
						entry.getValue() == null ? List.<String>of() : entry.getValue()))
				.toList();
		return new ExamProgressResponse(
				session.getSessionToken(),
				answers,
				readLongList(session.getMarkedForReviewJson()),
				session.getLastQuestionNumber(),
				session.getProgressSavedAt(),
				remainingSeconds(session, now));
	}

	private DemoExamResultResponse toResultResponse(DemoExamSession session, boolean withReview) {
		return new DemoExamResultResponse(
				session.getSessionToken(),
				session.getCertificationLevel(),
				session.getStartedAt(),
				session.getSubmittedAt(),
				session.getTotalQuestions(),
				valueOrZero(session.getAttemptedQuestions()),
				valueOrZero(session.getCorrectAnswers()),
				session.getObtainedMarks(),
				session.getTotalMarks(),
				session.getPercentage(),
				session.getPassingPercentage(),
				Boolean.TRUE.equals(session.getPassed()),
				withReview ? review(session) : null);
	}

	private List<DemoExamResultResponse.ReviewItem> review(DemoExamSession session) {
		List<Long> paper = readLongList(session.getSelectedQuestionIdsJson());
		Map<Long, Question> questions = questionsById(paper);
		Map<String, List<String>> answers = readAnswerMap(session.getAnswersJson());

		List<DemoExamResultResponse.ReviewItem> items = new ArrayList<>(paper.size());
		for (int index = 0; index < paper.size(); index++) {
			Question question = questions.get(paper.get(index));
			if (question == null) {
				continue;
			}
			List<String> selected = answers.getOrDefault(String.valueOf(question.getId()), List.of());
			List<String> correct = correctOptions(question);
			items.add(new DemoExamResultResponse.ReviewItem(
					index + 1,
					question.getId(),
					question.getQuestionText(),
					QuestionPayloads.parseQuestionType(question.getQuestionType()),
					QuestionPayloads.readStringList(question.getOptionsJson(), objectMapper),
					selected,
					correct,
					AnswerMarking.isAnswered(selected),
					AnswerMarking.isCorrect(selected, correct)));
		}
		return items;
	}

	// ── Helpers ────────────────────────────────────────────────────────────

	private void requireEnabled() {
		if (!properties.isEnabled()) {
			throw new BusinessException("The demo exam is currently unavailable.", HttpStatus.SERVICE_UNAVAILABLE);
		}
	}

	private void requireRunning(DemoExamSession session, Instant now) {
		if (session.getStatus() != DemoExamStatus.IN_PROGRESS) {
			throw new BusinessException("This demo has already been submitted.", HttpStatus.BAD_REQUEST);
		}
		if (isPastGrace(session, now)) {
			throw new BusinessException("Time is up for this demo. Submit it to see your result.",
					HttpStatus.BAD_REQUEST);
		}
	}

	private boolean isPastGrace(DemoExamSession session, Instant now) {
		return now.isAfter(session.getExpiresAt().plusSeconds(properties.getSubmitGraceSeconds()));
	}

	private long remainingSeconds(DemoExamSession session, Instant now) {
		return Math.max(0L, Duration.between(now, session.getExpiresAt()).toSeconds());
	}

	private int startsLeftToday(User user, CertificationLevel level, Instant now) {
		Instant startOfDay = LocalDate.ofInstant(now, ZoneOffset.UTC).atStartOfDay(ZoneOffset.UTC).toInstant();
		long startedToday = demoExamSessionRepository
				.countByUserAndCertificationLevelAndStartedAtGreaterThanEqual(user, level, startOfDay);
		return (int) Math.max(0L, properties.getDailyLimitPerLevel() - startedToday);
	}

	private User findUser(String email) {
		return userRepository.findByEmailIgnoreCase(email)
				.orElseThrow(() -> new ResourceNotFoundException("User not found"));
	}

	private DemoExamSession findSession(String email, UUID sessionToken) {
		return demoExamSessionRepository.findBySessionTokenAndUserEmailIgnoreCase(sessionToken, email)
				.orElseThrow(() -> new ResourceNotFoundException("Demo exam not found"));
	}

	private Map<Long, Question> questionsById(List<Long> ids) {
		return questionRepository.findAllById(ids).stream()
				.collect(Collectors.toMap(Question::getId, Function.identity()));
	}

	private List<String> correctOptions(Question question) {
		return QuestionPayloads.readStringList(question.getCorrectOptionsJson(), objectMapper);
	}

	/** Answers keyed by question id, dropping any for questions not on this paper. */
	private Map<String, List<String>> answersOnPaper(List<QuestionAnswerSubmissionRequest> submitted, Set<Long> onPaper) {
		Map<String, List<String>> answers = new LinkedHashMap<>();
		if (submitted == null) {
			return answers;
		}
		for (QuestionAnswerSubmissionRequest answer : submitted) {
			if (answer == null || answer.questionId() == null || !onPaper.contains(answer.questionId())) {
				continue;
			}
			answers.put(
					String.valueOf(answer.questionId()),
					answer.selectedOptions() == null ? List.of() : List.copyOf(answer.selectedOptions()));
		}
		return answers;
	}

	private static int valueOrZero(Integer value) {
		return value == null ? 0 : value;
	}

	private String writeJson(Object value) {
		try {
			return objectMapper.writeValueAsString(value);
		} catch (JsonProcessingException ex) {
			throw new BusinessException("Failed to save demo exam", HttpStatus.INTERNAL_SERVER_ERROR);
		}
	}

	private List<Long> readLongList(String rawJson) {
		if (rawJson == null || rawJson.isBlank()) {
			return List.of();
		}
		try {
			return objectMapper.readValue(rawJson, LONG_LIST_TYPE);
		} catch (JsonProcessingException ex) {
			throw new BusinessException("Failed to read demo exam paper", HttpStatus.INTERNAL_SERVER_ERROR);
		}
	}

	/** An unreadable draft reads as no answers, rather than locking the candidate out of their result. */
	private Map<String, List<String>> readAnswerMap(String rawJson) {
		if (rawJson == null || rawJson.isBlank()) {
			return new LinkedHashMap<>();
		}
		try {
			return objectMapper.readValue(rawJson, ANSWER_MAP_TYPE);
		} catch (JsonProcessingException ex) {
			log.warn("Unreadable demo answer draft; scoring it as blank: {}", ex.getOriginalMessage());
			return new LinkedHashMap<>();
		}
	}
}
