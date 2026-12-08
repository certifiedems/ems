package com.ems.controller;

import java.util.List;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.ems.dto.request.ExamFeePolicyRequest;
import com.ems.dto.response.ApiResponse;
import com.ems.dto.response.ExamFeePolicyResponse;
import com.ems.enums.CertificationLevel;
import com.ems.service.ExamFeePolicyService;
import com.ems.util.CorrelationIdUtil;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/**
 * Admin console for the exam fee at each certification level, and any offer
 * price running against it.
 */
@RestController
@RequestMapping("/api/admin/fee-policies")
@RequiredArgsConstructor
@Validated
@PreAuthorize("hasRole('ADMIN')")
@ConditionalOnProperty(name = "app.data.mode", havingValue = "sql", matchIfMissing = true)
public class AdminExamFeePolicyController {

    private final ExamFeePolicyService examFeePolicyService;

    @GetMapping
    public ResponseEntity<ApiResponse<List<ExamFeePolicyResponse>>> listPolicies() {
        return ok("Exam fees fetched", examFeePolicyService.listPolicies());
    }

    @PutMapping("/{level}")
    public ResponseEntity<ApiResponse<ExamFeePolicyResponse>> updatePolicy(
            @PathVariable CertificationLevel level,
            @Valid @RequestBody ExamFeePolicyRequest request) {
        return ok(level + " exam fee saved", examFeePolicyService.updatePolicy(level, request));
    }

    private <T> ResponseEntity<ApiResponse<T>> ok(String message, T data) {
        return ResponseEntity.ok(ApiResponse.success(message, data, CorrelationIdUtil.getOrCreateTraceId()));
    }
}
