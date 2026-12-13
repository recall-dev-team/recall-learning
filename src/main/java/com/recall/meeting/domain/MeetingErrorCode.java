package com.recall.meeting.domain;

import com.recall.global.error.ErrorCode;
import org.springframework.http.HttpStatus;

/** meeting 도메인의 오류 코드입니다. */
public enum MeetingErrorCode implements ErrorCode {

    ACTIVE_MEETING_EXISTS(HttpStatus.BAD_REQUEST, "진행 중인 모임이 이미 있습니다."),
    QUESTION_ALREADY_IN_RANGE(HttpStatus.BAD_REQUEST, "다른 모임의 범위에 든 문제입니다."),
    LEARNING_STARTED(HttpStatus.BAD_REQUEST, "학습이 시작되어 범위를 바꿀 수 없습니다."),
    MEETING_COMPLETED(HttpStatus.BAD_REQUEST, "완료된 모임은 바꿀 수 없습니다.");

    private final HttpStatus status;
    private final String message;

    MeetingErrorCode(HttpStatus status, String message) {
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
