package com.recall.learning.domain;

import com.recall.global.error.ErrorCode;
import org.springframework.http.HttpStatus;

/**
 * learning 도메인의 오류 코드입니다 (docs/API_SPEC.md "오류 응답").
 */
public enum LearningErrorCode implements ErrorCode {

    ATTEMPT_IN_PROGRESS(HttpStatus.BAD_REQUEST, "채점하지 않은 풀이가 이미 있습니다."),
    ALREADY_GRADED(HttpStatus.BAD_REQUEST, "이미 채점한 풀이입니다."),
    QUESTION_NOT_OPEN(HttpStatus.FORBIDDEN, "아직 학습 범위에 들어가지 않은 문제입니다."),
    OWN_GRADING_REQUIRED(HttpStatus.FORBIDDEN, "내 첫 풀이를 채점한 뒤에 볼 수 있습니다.");

    private final HttpStatus status;
    private final String message;

    LearningErrorCode(HttpStatus status, String message) {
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
