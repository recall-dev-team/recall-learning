package com.recall.problemset.domain;

import com.recall.global.error.ErrorCode;
import org.springframework.http.HttpStatus;

/**
 * problemset 도메인의 오류 코드입니다 (docs/API_SPEC.md "오류 응답", docs/DOMAIN_RULES.md "문제집").
 *
 * <p>문제집 API(업로드·삭제)에서 씁니다. {@code INVALID_PROBLEM_SET}의 문구는 명세의 예시를 따릅니다.
 */
public enum ProblemSetErrorCode implements ErrorCode {

    INVALID_PROBLEM_SET(HttpStatus.BAD_REQUEST, "문제집 형식이 올바르지 않습니다."),
    PROBLEM_SET_IN_USE(HttpStatus.BAD_REQUEST, "학습 범위에 쓰인 문제집은 지울 수 없습니다."),
    NOT_UPLOADER(HttpStatus.FORBIDDEN, "문제집을 올린 사람만 할 수 있습니다.");

    private final HttpStatus status;
    private final String message;

    ProblemSetErrorCode(HttpStatus status, String message) {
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
