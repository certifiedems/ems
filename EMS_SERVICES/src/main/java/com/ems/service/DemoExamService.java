package com.ems.service;

import java.util.List;
import java.util.UUID;

import com.ems.dto.request.ExamProgressSaveRequest;
import com.ems.dto.request.ExamResultSubmissionRequest;
import com.ems.dto.response.CandidateProctoringPolicyResponse;
import com.ems.dto.response.DemoExamLevelResponse;
import com.ems.dto.response.DemoExamResultResponse;
import com.ems.dto.response.DemoExamStartResponse;
import com.ems.dto.response.ExamProgressResponse;
import com.ems.dto.response.ExamSessionQuestionResponse;
import com.ems.enums.CertificationLevel;

/**
 * The free demo exam: a short paper from the demo question pool, sat on the
 * real exam screen, scored and reviewed, and recorded nowhere a real exam is.
 */
public interface DemoExamService {

    /** Every level, and whether the caller can sit a demo at it now. */
    List<DemoExamLevelResponse> getLevels(String email);

    /**
     * The proctoring rules a demo runs under (the default rules), so the
     * pre-start screen asks for the same permissions the real exam will.
     */
    CandidateProctoringPolicyResponse getPolicy();

    /** Starts a demo at a level, or rejoins the one already running there. */
    DemoExamStartResponse start(String email, CertificationLevel level);

    ExamSessionQuestionResponse getQuestion(String email, UUID sessionToken, int questionNumber);

    ExamProgressResponse saveProgress(String email, UUID sessionToken, ExamProgressSaveRequest request);

    ExamProgressResponse getProgress(String email, UUID sessionToken);

    /** Scores the sitting. Idempotent: a repeat submit returns the stored result. */
    DemoExamResultResponse submit(String email, UUID sessionToken, ExamResultSubmissionRequest request);

    /** The result and answer review of a submitted sitting. */
    DemoExamResultResponse getResult(String email, UUID sessionToken);

    /** The caller's recent demo sittings, newest first, without the review. */
    List<DemoExamResultResponse> getHistory(String email);
}
