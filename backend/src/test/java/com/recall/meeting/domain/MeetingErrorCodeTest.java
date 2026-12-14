package com.recall.meeting.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

/** 모임 오류 코드는 모두 규칙 위반(400)이고, 응답 코드 문자열은 상수 이름과 같습니다. */
class MeetingErrorCodeTest {

    @Test
    void allCodesAreBadRequestWithConstantName() {
        for (MeetingErrorCode code : MeetingErrorCode.values()) {
            assertThat(code.status()).as(code.name()).isEqualTo(HttpStatus.BAD_REQUEST);
            assertThat(code.code()).isEqualTo(code.name());
        }
        assertThat(MeetingErrorCode.values()).extracting(MeetingErrorCode::code).containsExactlyInAnyOrder(
                "ACTIVE_MEETING_EXISTS", "QUESTION_ALREADY_IN_RANGE", "LEARNING_STARTED", "MEETING_COMPLETED",
                "QUESTION_NOT_IN_RANGE", "QUESTION_NOT_IN_AGENDA", "CRITERION_CHANGED_IN_AGENDA",
                "MEETING_DATE_NOT_REACHED", "AGENDA_EMPTY", "AGENDA_RESULT_MISSING");
    }
}
