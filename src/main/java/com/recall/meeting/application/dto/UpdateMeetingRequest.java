package com.recall.meeting.application.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;

/**
 * 모임 변경 요청. 바꿀 항목만 보내고, 보내지 않은 항목(null)은 그대로 둡니다.
 *
 * @param title       보내면 공백만 있으면 안 됩니다
 * @param questionIds 보내면 범위 전체를 이 목록으로 바꿉니다
 */
public record UpdateMeetingRequest(
        @Size(max = 100) @Pattern(regexp = "(?s).*\\S.*", message = "공백만 있으면 안 됩니다.") String title,
        LocalDate meetingDate,
        @Size(min = 1, max = 200) List<@NotNull Long> questionIds) {
}
