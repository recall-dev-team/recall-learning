package com.recall.problemset.application.dto;

import com.recall.problemset.domain.ProblemSetValidator;

/** 업로드할 문제 하나. 필드 이름은 문제 생성 프롬프트의 JSON 형식과 같습니다 (docs/API_SPEC.md "GET /api/guides/problem-set"). */
public record QuestionRequest(String question, String answer, String criterion)
        implements ProblemSetValidator.QuestionInput {
}
