package com.ems.entity;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import com.ems.enums.CertificationLevel;
import com.ems.enums.DemoExamStatus;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * One free demo sitting.
 *
 * <p>Holds its own paper, draft and score, and links to nothing but the user:
 * no exam, application, payment or certificate. That is what guarantees a demo
 * can never count as an attempt, open a certification, or show up in a real
 * result or report.</p>
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = true, of = "id")
@Entity
@Table(name = "demo_exam_sessions")
public class DemoExamSession extends BaseAuditEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "session_token", nullable = false, unique = true)
    private UUID sessionToken;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_ref", nullable = false)
    private User user;

    @Enumerated(EnumType.STRING)
    @Column(name = "certification_level", nullable = false, length = 10)
    private CertificationLevel certificationLevel;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private DemoExamStatus status;

    @Column(name = "started_at", nullable = false)
    private Instant startedAt;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "submitted_at")
    private Instant submittedAt;

    @Column(name = "selected_question_ids_json", nullable = false)
    private String selectedQuestionIdsJson;

    /** The autosaved draft while running; the answers that were scored once submitted. */
    @Column(name = "answers_json")
    private String answersJson;

    @Column(name = "marked_for_review_json")
    private String markedForReviewJson;

    @Column(name = "last_question_number")
    private Integer lastQuestionNumber;

    @Column(name = "progress_saved_at")
    private Instant progressSavedAt;

    @Column(name = "total_questions", nullable = false)
    private int totalQuestions;

    @Column(name = "attempted_questions")
    private Integer attemptedQuestions;

    @Column(name = "correct_answers")
    private Integer correctAnswers;

    @Column(name = "obtained_marks", precision = 10, scale = 2)
    private BigDecimal obtainedMarks;

    @Column(name = "total_marks", precision = 10, scale = 2)
    private BigDecimal totalMarks;

    @Column(name = "percentage", precision = 5, scale = 2)
    private BigDecimal percentage;

    /** The pass mark in force when the sitting started, so a config change never re-grades it. */
    @Column(name = "passing_percentage", nullable = false, precision = 5, scale = 2)
    private BigDecimal passingPercentage;

    @Column(name = "passed")
    private Boolean passed;
}
