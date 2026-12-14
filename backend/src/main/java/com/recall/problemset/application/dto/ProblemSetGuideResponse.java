package com.recall.problemset.application.dto;

/**
 * 문제집 만들기 안내. {@code prompt}는 LLM에 붙여 넣을 문제 생성 프롬프트, {@code format}은 업로드 형식과 제한,
 * {@code example}은 그대로 올릴 수 있는 업로드 요청 본문 예시입니다.
 */
public record ProblemSetGuideResponse(String prompt, String format, UploadProblemSetRequest example) {
}
