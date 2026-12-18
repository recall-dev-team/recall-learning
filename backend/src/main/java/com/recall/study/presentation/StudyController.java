package com.recall.study.presentation;

import com.recall.global.error.ErrorResponse;
import com.recall.study.application.JoinRateLimitedException;
import com.recall.study.application.StudyService;
import com.recall.study.application.dto.CreateStudyRequest;
import com.recall.study.application.dto.JoinStudyRequest;
import com.recall.study.application.dto.StudyDetailResponse;
import com.recall.study.application.dto.StudyResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 스터디 만들기, 초대 코드로 가입, 스터디 정보 조회입니다 (docs/API_SPEC.md "스터디"). 모두 로그인이 필요합니다. */
@RestController
@RequestMapping("/api/studies")
public class StudyController {

    private final StudyService studyService;

    public StudyController(StudyService studyService) {
        this.studyService = studyService;
    }

    @PostMapping
    public ResponseEntity<StudyResponse> create(@AuthenticationPrincipal Long userId,
            @Valid @RequestBody CreateStudyRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(studyService.create(userId, request));
    }

    @PostMapping("/join")
    public StudyDetailResponse join(@AuthenticationPrincipal Long userId,
            @Valid @RequestBody JoinStudyRequest request) {
        return studyService.join(userId, request);
    }

    @GetMapping("/{studyId}")
    public StudyDetailResponse get(@AuthenticationPrincipal Long userId, @PathVariable Long studyId) {
        return studyService.getDetail(userId, studyId);
    }

    /** 가입 요청 한도를 넘으면 다시 시도할 수 있을 때까지 남은 초를 {@code Retry-After}에 담습니다. */
    @ExceptionHandler(JoinRateLimitedException.class)
    public ResponseEntity<ErrorResponse> handleJoinRateLimited(JoinRateLimitedException e) {
        return ResponseEntity.status(e.getErrorCode().status())
                .header(HttpHeaders.RETRY_AFTER, Long.toString(e.getRetryAfterSeconds()))
                .body(ErrorResponse.of(e.getErrorCode()));
    }
}
