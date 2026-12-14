package com.recall.meeting.application.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;

/**
 * 모임 만들기 요청. 제목 길이는 V1의 {@code meeting.title} VARCHAR(100)에 맞춥니다.
 *
 * @param questionIds 범위에 넣을 문제. 배열 순서가 범위 안 순서이고, 중복은 서비스가 확인합니다
 */
public record CreateMeetingRequest(
        @NotBlank @Size(max = 100) String title,
        @NotNull LocalDate meetingDate,
        @NotNull @Size(min = 1, max = 200) List<@NotNull Long> questionIds) {
}
