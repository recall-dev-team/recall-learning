package com.recall.study.application.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** 스터디 만들기 요청. 이름 길이는 V1의 {@code study.name} VARCHAR(50)에 맞춥니다. */
public record CreateStudyRequest(@NotBlank @Size(max = 50) String name) {
}
