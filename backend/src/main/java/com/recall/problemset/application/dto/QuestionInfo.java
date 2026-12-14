package com.recall.problemset.application.dto;

/**
 * 다른 도메인에 넘기는 문제 하나의 정보입니다 (docs/CONVENTIONS.md "도메인 간 계약").
 *
 * @param studyId 그 문제가 속한 문제집의 스터디({@code problem_set.study_id}). 부르는 쪽은 이 값으로 다른 스터디의 문제가
 *     섞이지 않았는지 확인합니다
 * @param orderNo 문제집 안 순서
 * @param criterion O 기준
 */
public record QuestionInfo(Long questionId, Long studyId, Long problemSetId, String problemSetTitle,
                           int orderNo, String content, String modelAnswer, String criterion) {
}
