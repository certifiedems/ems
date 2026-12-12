package com.ems.controller;

import java.util.List;
import java.util.UUID;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.ems.dto.request.DemoExamStartRequest;
import com.ems.dto.request.ExamProgressSaveRequest;
import com.ems.dto.request.ExamResultSubmissionRequest;
import com.ems.dto.response.ApiResponse;
import com.ems.dto.response.CandidateProctoringPolicyResponse;
import com.ems.dto.response.DemoExamLevelResponse;
import com.ems.dto.response.DemoExamResultResponse;
import com.ems.dto.response.DemoExamStartResponse;
import com.ems.dto.response.ExamProgressResponse;
import com.ems.dto.response.ExamSessionQuestionResponse;
import com.ems.exception.UnauthorizedException;
import com.ems.service.DemoExamService;
import com.ems.util.CorrelationIdUtil;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/**
 * The free demo exam. Signed-in candidates only (the default for /api/** in
 * SecurityConfig); every session call is scoped to the caller's own sittings.
 */
@RestController
@RequestMapping("/api/demo-exam")
@RequiredArgsConstructor
@Validated
@Tag(name = "Demo Exam", description = "Free practice exam from the demo question pool")
@ConditionalOnProperty(name = "app.data.mode", havingValue = "sql", matchIfMissing = true)
public class DemoExamController {

    private final DemoExamService demoExamService;

    @GetMapping("/levels")
    @Operation(summary = "Demo availability per certification level")
    public ResponseEntity<ApiResponse<List<DemoExamLevelResponse>>> getLevels(Authentication authentication) {
        return ok("Demo levels fetched successfully", demoExamService.getLevels(requireUser(authentication)));
    }

    @GetMapping("/policy")
    @Operation(summary = "Proctoring rules the demo runs under (practice only; nothing is recorded)")
    public ResponseEntity<ApiResponse<CandidateProctoringPolicyResponse>> getPolicy(Authentication authentication) {
        requireUser(authentication);
        return ok("Demo proctoring rules fetched successfully", demoExamService.getPolicy());
    }

    @PostMapping("/start")
    @Operation(summary = "Start a demo exam, or rejoin the one running at that level")
    public ResponseEntity<ApiResponse<DemoExamStartResponse>> start(
            Authentication authentication,
            @Valid @RequestBody DemoExamStartRequest request) {
        return ok("Demo exam started successfully",
                demoExamService.start(requireUser(authentication), request.level()));
    }

    @GetMapping("/sessions/{sessionToken}/questions/{questionNumber}")
    @Operation(summary = "Get a demo question by number (1-indexed)")
    public ResponseEntity<ApiResponse<ExamSessionQuestionResponse>> getQuestion(
            Authentication authentication,
            @PathVariable UUID sessionToken,
            @PathVariable int questionNumber) {
        return ok("Question fetched successfully",
                demoExamService.getQuestion(requireUser(authentication), sessionToken, questionNumber));
    }

    @PostMapping("/sessions/{sessionToken}/progress")
    @Operation(summary = "Autosave answers for a running demo")
    public ResponseEntity<ApiResponse<ExamProgressResponse>> saveProgress(
            Authentication authentication,
            @PathVariable UUID sessionToken,
            @Valid @RequestBody ExamProgressSaveRequest request) {
        return ok("Demo progress saved successfully",
                demoExamService.saveProgress(requireUser(authentication), sessionToken, request));
    }

    @GetMapping("/sessions/{sessionToken}/progress")
    @Operation(summary = "Get the last autosaved answers for a demo")
    public ResponseEntity<ApiResponse<ExamProgressResponse>> getProgress(
            Authentication authentication,
            @PathVariable UUID sessionToken) {
        return ok("Demo progress fetched successfully",
                demoExamService.getProgress(requireUser(authentication), sessionToken));
    }

    @PostMapping("/sessions/{sessionToken}/submit")
    @Operation(summary = "Submit and score a demo")
    public ResponseEntity<ApiResponse<DemoExamResultResponse>> submit(
            Authentication authentication,
            @PathVariable UUID sessionToken,
            @Valid @RequestBody ExamResultSubmissionRequest request) {
        return ok("Demo exam submitted successfully",
                demoExamService.submit(requireUser(authentication), sessionToken, request));
    }

    @GetMapping("/sessions/{sessionToken}/result")
    @Operation(summary = "Result and answer review of a submitted demo")
    public ResponseEntity<ApiResponse<DemoExamResultResponse>> getResult(
            Authentication authentication,
            @PathVariable UUID sessionToken) {
        return ok("Demo result fetched successfully",
                demoExamService.getResult(requireUser(authentication), sessionToken));
    }

    @GetMapping("/me")
    @Operation(summary = "The caller's recent demo results")
    public ResponseEntity<ApiResponse<List<DemoExamResultResponse>>> getHistory(Authentication authentication) {
        return ok("Demo history fetched successfully", demoExamService.getHistory(requireUser(authentication)));
    }

    private String requireUser(Authentication authentication) {
        if (authentication == null) {
            throw new UnauthorizedException("Authentication required");
        }
        return authentication.getName();
    }

    private <T> ResponseEntity<ApiResponse<T>> ok(String message, T data) {
        return ResponseEntity.ok(ApiResponse.success(message, data, CorrelationIdUtil.getOrCreateTraceId()));
    }
}
