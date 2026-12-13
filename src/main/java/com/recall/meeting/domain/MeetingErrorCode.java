package com.recall.meeting.domain;

import com.recall.global.error.ErrorCode;
import org.springframework.http.HttpStatus;

/** meeting 도메인의 오류 코드입니다. */
public enum MeetingErrorCode implements ErrorCode {

    ACTIVE_MEETING_EXISTS(HttpStatus.BAD_REQUEST, "진행 중인 모임이 이미 있습니다."),
    QUESTION_ALREADY_IN_RANGE(HttpStatus.BAD_REQUEST, "다른 모임의 범위에 든 문제입니다."),
    LEARNING_STARTED(HttpStatus.BAD_REQUEST, "학습이 시작되어 범위를 바꿀 수 없습니다."),
    MEETING_COMPLETED(HttpStatus.BAD_REQUEST, "완료된 모임은 바꿀 수 없습니다."),
    QUESTION_NOT_IN_RANGE(HttpStatus.BAD_REQUEST, "이 모임의 범위에 없는 문제입니다."),
    QUESTION_NOT_IN_AGENDA(HttpStatus.BAD_REQUEST, "안건에 없는 문제입니다."),
    CRITERION_CHANGED_IN_AGENDA(HttpStatus.BAD_REQUEST, "O 기준을 바꾼 안건은 기준을 되돌리기 전에는 뺄 수 없습니다."),
    MEETING_DATE_NOT_REACHED(HttpStatus.BAD_REQUEST, "모임 날짜 전에는 완료할 수 없습니다."),
    AGENDA_EMPTY(HttpStatus.BAD_REQUEST, "안건이 없으면 완료할 수 없습니다."),
    AGENDA_RESULT_MISSING(HttpStatus.BAD_REQUEST, "토론 결과가 없는 안건이 있습니다.");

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
