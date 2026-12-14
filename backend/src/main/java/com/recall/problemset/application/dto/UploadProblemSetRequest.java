package com.recall.problemset.application.dto;

import java.util.List;

/** 문제집 업로드 요청 본문. 검증은 {@code ProblemSetValidator}가 합니다 (Bean Validation을 쓰지 않음). */
public record UploadProblemSetRequest(String title, List<QuestionRequest> questions) {
}
