package com.recall.learning.application.dto;

import com.recall.learning.domain.GradeResult;
import java.time.LocalDate;

/** 채점 응답입니다. {@code step}과 {@code nextReviewDate}는 이 채점을 반영한 복습 상태입니다. */
public record GradeResponse(Long attemptId, GradeResult result, int step, LocalDate nextReviewDate) {
}
