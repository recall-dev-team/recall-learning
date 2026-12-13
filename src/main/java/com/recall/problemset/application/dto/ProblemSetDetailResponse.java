package com.recall.problemset.application.dto;

import java.util.List;

/** 문제집 상세. 질문만 담고 모범 답안과 O 기준은 담지 않습니다(올린 사람에게도). 답안 제출 전에는 정답을 보여 주지 않기 때문입니다. */
public record ProblemSetDetailResponse(Long id, String title, String uploaderNickname, List<QuestionItem> questions) {

    /** {@code order}는 문제집 안 순서(1부터)입니다. */
    public record QuestionItem(Long id, int order, String question) {
    }
}
