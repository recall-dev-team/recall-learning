package com.recall.study.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

/**
 * 스터디 오류 코드의 HTTP 상태와 응답 코드 문자열을 확인합니다. {@code NOT_STUDY_LEADER}의 메시지는
 * docs/API_SPEC.md "오류 응답"의 예시와 같습니다.
 */
class StudyErrorCodeTest {

    @Test
    void notStudyMemberIsForbidden() {
        assertThat(StudyErrorCode.NOT_STUDY_MEMBER.status()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(StudyErrorCode.NOT_STUDY_MEMBER.code()).isEqualTo("NOT_STUDY_MEMBER");
    }

    @Test
    void notStudyLeaderIsForbiddenWithSpecMessage() {
        assertThat(StudyErrorCode.NOT_STUDY_LEADER.status()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(StudyErrorCode.NOT_STUDY_LEADER.code()).isEqualTo("NOT_STUDY_LEADER");
        assertThat(StudyErrorCode.NOT_STUDY_LEADER.message()).isEqualTo("스터디장만 할 수 있습니다.");
    }

    @Test
    void alreadyInStudyIsBadRequest() {
        assertThat(StudyErrorCode.ALREADY_IN_STUDY.status()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(StudyErrorCode.ALREADY_IN_STUDY.code()).isEqualTo("ALREADY_IN_STUDY");
    }

    @Test
    void invalidInviteCodeIsNotFound() {
        assertThat(StudyErrorCode.INVALID_INVITE_CODE.status()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(StudyErrorCode.INVALID_INVITE_CODE.code()).isEqualTo("INVALID_INVITE_CODE");
    }

    @Test
    void joinRateLimitedIsTooManyRequests() {
        assertThat(StudyErrorCode.JOIN_RATE_LIMITED.status()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
        assertThat(StudyErrorCode.JOIN_RATE_LIMITED.code()).isEqualTo("JOIN_RATE_LIMITED");
    }
}
