package com.recall.learning.presentation;

import com.recall.learning.application.AttemptService;
import com.recall.learning.application.FirstAnswerService;
import com.recall.learning.application.TodayLearningService;
import com.recall.learning.application.dto.FirstAnswersResponse;
import com.recall.learning.application.dto.QuestionToSolveResponse;
import com.recall.learning.application.dto.SubmitAttemptRequest;
import com.recall.learning.application.dto.SubmitAttemptResponse;
import com.recall.learning.application.dto.TodayLearningResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 학습 API 중 오늘의 학습, 문제 보기, 풀이 제출, 첫 답변 비교입니다 (docs/API_SPEC.md "개인 학습"). */
@RestController
@RequestMapping("/api/learning")
public class LearningController {

    /** {@code newLimit}, {@code carryOverLimit}에 넣을 수 있는 가장 큰 값. */
    static final int MAX_LIMIT = 100;

    private final AttemptService attemptService;
    private final TodayLearningService todayLearningService;
    private final FirstAnswerService firstAnswerService;

    public LearningController(AttemptService attemptService, TodayLearningService todayLearningService,
            FirstAnswerService firstAnswerService) {
        this.attemptService = attemptService;
        this.todayLearningService = todayLearningService;
        this.firstAnswerService = firstAnswerService;
    }

    /** 개수는 1~{@value #MAX_LIMIT}이고, 벗어나면 400 {@code VALIDATION_ERROR}입니다. */
    @GetMapping("/today")
    public TodayLearningResponse today(@AuthenticationPrincipal Long userId,
            @RequestParam(required = false) @Min(1) @Max(MAX_LIMIT) Integer newLimit,
            @RequestParam(required = false) @Min(1) @Max(MAX_LIMIT) Integer carryOverLimit) {
        return todayLearningService.today(userId, newLimit, carryOverLimit);
    }

    /** 정답과 O 기준은 내려주지 않습니다. */
    @GetMapping("/questions/{questionId}")
    public QuestionToSolveResponse getQuestion(@AuthenticationPrincipal Long userId, @PathVariable Long questionId) {
        return attemptService.getQuestionToSolve(userId, questionId);
    }

    @PostMapping("/questions/{questionId}/attempts")
    public ResponseEntity<SubmitAttemptResponse> submit(@AuthenticationPrincipal Long userId,
            @PathVariable Long questionId, @Valid @RequestBody SubmitAttemptRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(attemptService.submit(userId, questionId, request));
    }

    @GetMapping("/questions/{questionId}/first-answers")
    public FirstAnswersResponse firstAnswers(@AuthenticationPrincipal Long userId, @PathVariable Long questionId) {
        return firstAnswerService.firstAnswers(userId, questionId);
    }
}
