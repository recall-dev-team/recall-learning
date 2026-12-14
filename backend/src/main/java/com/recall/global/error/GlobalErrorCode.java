package com.recall.global.error;

import org.springframework.http.HttpStatus;

/**
 * 특정 도메인에 속하지 않는 공통 오류 코드입니다 (docs/API_SPEC.md "오류 응답").
 */
public enum GlobalErrorCode implements ErrorCode {

    VALIDATION_ERROR(HttpStatus.BAD_REQUEST, "요청 값이 올바르지 않습니다."),
    NOT_FOUND(HttpStatus.NOT_FOUND, "대상을 찾을 수 없습니다."),
    /** 낙관적 락 충돌과 일반 코드로 정한 고유 제약 위반. 다시 시도하면 풀리는 동시성 충돌에만 씁니다. */
    CONCURRENT_MODIFICATION(HttpStatus.BAD_REQUEST, "다른 요청이 먼저 처리되었습니다. 다시 시도해 주세요."),
    METHOD_NOT_ALLOWED(HttpStatus.METHOD_NOT_ALLOWED, "지원하지 않는 요청 방식입니다."),
    UNSUPPORTED_MEDIA_TYPE(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "지원하지 않는 요청 형식입니다."),
    /** 처리하지 못한 예외와 DB 오류. 예외 내용은 응답에 넣지 않고 로그에만 남깁니다. */
    INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "서버 오류가 발생했습니다.");

    private final HttpStatus status;
    private final String message;

    GlobalErrorCode(HttpStatus status, String message) {
        this.status = status;
        this.message = message;
    }

    @Override
    public HttpStatus status() {
        return status;
    }

    @Override
    public String message() {
        return message;
    }
}
