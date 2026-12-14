package com.recall.learning.application.dto;

import com.recall.learning.domain.GradeResult;
import jakarta.validation.constraints.NotNull;

/** 채점 요청입니다. {@code result}는 {@code "O"} 또는 {@code "X"}입니다. */
public record GradeRequest(@NotNull GradeResult result) {
}
