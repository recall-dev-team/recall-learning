package com.recall.meeting.application.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.List;

/** 안건 확정 요청. 안건 전체를 이 목록으로 바꿉니다. 1개 이상이고 상한은 없습니다. */
public record AgendaRequest(@NotEmpty List<@NotNull Long> questionIds) {
}
