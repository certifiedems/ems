package com.ems.dto.request;

import com.ems.enums.CertificationLevel;

import jakarta.validation.constraints.NotNull;

public record DemoExamStartRequest(@NotNull CertificationLevel level) {
}
