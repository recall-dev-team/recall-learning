package com.recall.study.application;

import com.recall.global.error.BusinessException;
import com.recall.study.domain.StudyErrorCode;

/** 가입 요청 한도를 넘었을 때 던집니다. 응답의 {@code Retry-After}에 쓸 남은 초를 함께 담습니다. */
public class JoinRateLimitedException extends BusinessException {

    private final long retryAfterSeconds;

    public JoinRateLimitedException(long retryAfterSeconds) {
        super(StudyErrorCode.JOIN_RATE_LIMITED);
        this.retryAfterSeconds = retryAfterSeconds;
    }

    public long getRetryAfterSeconds() {
        return retryAfterSeconds;
    }
}
