package com.recall.learning.application.dto;

import com.recall.learning.domain.Confidence;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** 풀이 제출 요청입니다 (docs/API_SPEC.md "POST /api/learning/questions/{questionId}/attempts"). */
public record SubmitAttemptRequest(
        @NotBlank @Size(max = ANSWER_MAX_LENGTH) String answer,
        @NotNull Confidence confidence) {

    /** 답안 최대 길이(글자 수). */
    public static final int ANSWER_MAX_LENGTH = 1000;
}
