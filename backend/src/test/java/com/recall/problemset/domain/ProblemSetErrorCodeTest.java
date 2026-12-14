package com.recall.problemset.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

/**
 * 문제집 오류 코드가 API 명세의 상태와 코드 문자열과 같은지 확인합니다 (docs/API_SPEC.md "오류 응답", docs/DOMAIN_RULES.md "문제집").
 */
class ProblemSetErrorCodeTest {

    @Test
    void invalidProblemSetIsBadRequestWithSpecMessage() {
        assertThat(ProblemSetErrorCode.INVALID_PROBLEM_SET.status()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(ProblemSetErrorCode.INVALID_PROBLEM_SET.code()).isEqualTo("INVALID_PROBLEM_SET");
        assertThat(ProblemSetErrorCode.INVALID_PROBLEM_SET.message()).isEqualTo("문제집 형식이 올바르지 않습니다.");
    }

    @Test
    void problemSetInUseIsBadRequest() {
        assertThat(ProblemSetErrorCode.PROBLEM_SET_IN_USE.status()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(ProblemSetErrorCode.PROBLEM_SET_IN_USE.code()).isEqualTo("PROBLEM_SET_IN_USE");
    }

    @Test
    void notUploaderIsForbidden() {
        assertThat(ProblemSetErrorCode.NOT_UPLOADER.status()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(ProblemSetErrorCode.NOT_UPLOADER.code()).isEqualTo("NOT_UPLOADER");
    }
}
