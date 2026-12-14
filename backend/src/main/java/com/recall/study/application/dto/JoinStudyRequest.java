package com.recall.study.application.dto;

import jakarta.validation.constraints.NotBlank;

/** 초대 코드로 가입 요청. 코드는 앞뒤 공백을 지우고 대문자로 바꿔 찾습니다. */
public record JoinStudyRequest(@NotBlank String inviteCode) {
}
