package com.recall.global.error;

import java.util.List;

/**
 * 비즈니스 규칙 위반을 알리는 예외입니다. {@link GlobalExceptionHandler}가 {@link ErrorCode}의 상태와 코드로 응답합니다.
 */
public class BusinessException extends RuntimeException {

    private final ErrorCode errorCode;
    private final List<?> details;

    public BusinessException(ErrorCode errorCode) {
        this(errorCode, List.of());
    }

    public BusinessException(ErrorCode errorCode, List<?> details) {
        super(errorCode.message());
        this.errorCode = errorCode;
        this.details = details == null ? List.of() : List.copyOf(details);
    }

    public ErrorCode getErrorCode() {
        return errorCode;
    }

    public List<?> getDetails() {
        return details;
    }
}
