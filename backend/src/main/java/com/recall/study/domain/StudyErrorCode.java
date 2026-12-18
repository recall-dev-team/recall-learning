package com.recall.study.domain;

import com.recall.global.error.ErrorCode;
import org.springframework.http.HttpStatus;

/**
 * study 도메인의 오류 코드입니다 (docs/API_SPEC.md "오류 응답").
 *
 * <p>권한 오류({@code NOT_STUDY_MEMBER}, {@code NOT_STUDY_LEADER})는
 * {@link com.recall.study.application.StudyAccessReader}가, 나머지는 스터디 API가 던집니다.
 */
public enum StudyErrorCode implements ErrorCode {

    NOT_STUDY_MEMBER(HttpStatus.FORBIDDEN, "스터디 구성원만 할 수 있습니다."),
    NOT_STUDY_LEADER(HttpStatus.FORBIDDEN, "스터디장만 할 수 있습니다."),
    ALREADY_IN_STUDY(HttpStatus.BAD_REQUEST, "이미 스터디에 속해 있습니다."),
    INVALID_INVITE_CODE(HttpStatus.NOT_FOUND, "초대 코드가 올바르지 않습니다."),
    JOIN_RATE_LIMITED(HttpStatus.TOO_MANY_REQUESTS, "가입 요청이 너무 많습니다. 잠시 후 다시 시도해 주세요.");

    private final HttpStatus status;
    private final String message;

    StudyErrorCode(HttpStatus status, String message) {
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
