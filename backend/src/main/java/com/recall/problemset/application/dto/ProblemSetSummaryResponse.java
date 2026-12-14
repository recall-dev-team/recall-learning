package com.recall.problemset.application.dto;

import java.time.OffsetDateTime;

/** 보관함 목록의 문제집 한 줄. {@code inUse}가 true면 삭제할 수 없습니다 (docs/API_SPEC.md §4). */
public record ProblemSetSummaryResponse(Long id, String title, String uploaderNickname, long questionCount,
                                        boolean inUse, OffsetDateTime createdAt) {
}
