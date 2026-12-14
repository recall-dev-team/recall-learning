package com.recall.learning.presentation;

import com.recall.learning.application.AttemptService;
import com.recall.learning.application.dto.AttemptResponse;
import com.recall.learning.application.dto.GradeRequest;
import com.recall.learning.application.dto.GradeResponse;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 풀이 조회와 채점입니다 (docs/API_SPEC.md "개인 학습"). 본인의 풀이만 다룹니다. */
@RestController
@RequestMapping("/api/attempts")
public class AttemptController {

    private final AttemptService attemptService;

    public AttemptController(AttemptService attemptService) {
        this.attemptService = attemptService;
    }

    @GetMapping("/{attemptId}")
    public AttemptResponse get(@AuthenticationPrincipal Long userId, @PathVariable Long attemptId) {
        return attemptService.getAttempt(userId, attemptId);
    }

    @PostMapping("/{attemptId}/grade")
    public GradeResponse grade(@AuthenticationPrincipal Long userId, @PathVariable Long attemptId,
            @Valid @RequestBody GradeRequest request) {
        return attemptService.grade(userId, attemptId, request);
    }
}
