package com.recall.meeting.application.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/**
 * 토론 결과 저장 요청. 이미 저장한 결과는 통째로 바꿉니다.
 *
 * @param newCriterion 바꿀 O 기준. 보내지 않으면 기준을 바꾸지 않고, 이전에 바꾼 기준이 있으면 처음 기준으로 되돌립니다
 */
public record AgendaResultRequest(
        @NotBlank String conclusion,
        @Pattern(regexp = "(?s).*\\S.*", message = "공백만 있으면 안 됩니다.") String newCriterion) {
}
