-- src/main/resources/db/migration/V41__demo_exam.sql
-- A free, unscored-for-certification demo exam a signed-in candidate can sit
-- before paying for the real one.
--
-- Demo questions are a pool of their own. A question is either a demo question
-- or a real one, never both: the demo is free and repeatable, so drawing it
-- from the live bank would hand the real exam's questions to anyone who sat it
-- often enough. Existing questions default to real, so this migration changes
-- nothing about a real paper.
ALTER TABLE questions ADD COLUMN IF NOT EXISTS is_demo BOOLEAN NOT NULL DEFAULT FALSE;

CREATE INDEX IF NOT EXISTS idx_questions_level_demo_active
    ON questions (certification_level, is_demo, active);

-- One row per demo sitting. Deliberately apart from exam_sessions,
-- certification_applications, exam_attempts and violations: a demo never
-- touches a candidate's applications, attempt allowance, results, reports or
-- certificates, and nothing that reads those tables needs to know it exists.
CREATE TABLE IF NOT EXISTS demo_exam_sessions (
    id                         BIGSERIAL PRIMARY KEY,
    session_token              UUID          NOT NULL UNIQUE,
    user_ref                   BIGINT        NOT NULL,
    certification_level        VARCHAR(10)   NOT NULL,
    status                     VARCHAR(20)   NOT NULL DEFAULT 'IN_PROGRESS',
    started_at                 TIMESTAMPTZ   NOT NULL,
    expires_at                 TIMESTAMPTZ   NOT NULL,
    submitted_at               TIMESTAMPTZ,
    selected_question_ids_json TEXT          NOT NULL,
    -- Autosaved draft; on submit, the answers that were scored.
    answers_json               TEXT,
    marked_for_review_json     TEXT,
    last_question_number       INT,
    progress_saved_at          TIMESTAMPTZ,
    total_questions            INT           NOT NULL,
    attempted_questions        INT,
    correct_answers            INT,
    obtained_marks             NUMERIC(10, 2),
    total_marks                NUMERIC(10, 2),
    percentage                 NUMERIC(5, 2),
    passing_percentage         NUMERIC(5, 2) NOT NULL,
    passed                     BOOLEAN,
    created_by                 VARCHAR(100)  NOT NULL,
    created_date               TIMESTAMPTZ   NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_by                 VARCHAR(100),
    updated_date               TIMESTAMPTZ,
    CONSTRAINT fk_demo_exam_sessions_user FOREIGN KEY (user_ref) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT chk_demo_exam_sessions_level CHECK (certification_level IN ('L1', 'L2', 'L3')),
    CONSTRAINT chk_demo_exam_sessions_status CHECK (status IN ('IN_PROGRESS', 'SUBMITTED'))
);

-- At most one demo running per candidate and level, so a second tab or a
-- double-click resumes the first sitting instead of opening another.
CREATE UNIQUE INDEX IF NOT EXISTS uq_demo_exam_sessions_in_progress
    ON demo_exam_sessions (user_ref, certification_level)
    WHERE status = 'IN_PROGRESS';

CREATE INDEX IF NOT EXISTS idx_demo_exam_sessions_user_started
    ON demo_exam_sessions (user_ref, started_at);

COMMENT ON TABLE demo_exam_sessions IS
'Free practice sittings. Never linked to applications, payments, results or certificates.';
