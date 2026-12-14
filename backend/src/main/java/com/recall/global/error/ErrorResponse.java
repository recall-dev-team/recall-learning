package com.recall.global.error;

import java.util.List;

/**
 * 오류 응답 본문 {@code { "code", "message", "details" }}입니다 (docs/API_SPEC.md "오류 응답").
 *
 * <p>{@code details}는 없으면 빈 목록이며 {@code null}이 되지 않습니다.
 */
public record ErrorResponse(String code, String message, List<?> details) {

    public ErrorResponse {
        details = details == null ? List.of() : List.copyOf(details);
    }

    public static ErrorResponse of(ErrorCode errorCode) {
        return of(errorCode, List.of());
    }

    public static ErrorResponse of(ErrorCode errorCode, List<?> details) {
        return new ErrorResponse(errorCode.code(), errorCode.message(), details);
    }

    /** 요청 값 검증 실패의 항목별 이유. {@code VALIDATION_ERROR}의 {@code details}에 담습니다. */
    public record FieldDetail(String field, String reason) {
    }
}
