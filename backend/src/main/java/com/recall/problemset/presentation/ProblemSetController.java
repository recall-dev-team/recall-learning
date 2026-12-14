package com.recall.problemset.presentation;

import com.recall.global.error.BusinessException;
import com.recall.problemset.application.ProblemSetService;
import com.recall.problemset.application.dto.ProblemSetDetailResponse;
import com.recall.problemset.application.dto.ProblemSetGuideResponse;
import com.recall.problemset.application.dto.ProblemSetResponse;
import com.recall.problemset.application.dto.ProblemSetSummaryResponse;
import com.recall.problemset.application.dto.UploadProblemSetRequest;
import com.recall.problemset.domain.ProblemSetErrorCode;
import com.recall.problemset.domain.ProblemSetValidator;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/**
 * 문제집 보관함 API와 문제집 만들기 안내 (docs/API_SPEC.md "문제집").
 *
 * <p>업로드 본문은 {@code @RequestBody}로 받지 않고 직접 읽습니다. 요청 크기 1MB 제한을 본문을 메모리에 다 올리기 전에
 * 확인하고, JSON 문법 오류와 크기 초과를 공통 {@code VALIDATION_ERROR}가 아니라 명세의 {@code INVALID_PROBLEM_SET}으로
 * 돌려주기 위해서입니다.
 *
 * <p>본문을 직접 읽으면 Spring이 {@code Content-Type}을 확인하지 않으므로 {@code consumes}로 JSON만 받습니다. 다른 타입은
 * 다른 API와 같이 415 {@code UNSUPPORTED_MEDIA_TYPE}입니다 (docs/API_SPEC.md "오류 응답").
 */
@RestController
public class ProblemSetController {

    /** 업로드 요청 본문의 최대 크기 (docs/DOMAIN_RULES.md "문제집"). */
    static final int MAX_UPLOAD_BYTES = 1024 * 1024;

    private final ProblemSetService problemSetService;
    private final JsonMapper jsonMapper;

    public ProblemSetController(ProblemSetService problemSetService, JsonMapper jsonMapper) {
        this.problemSetService = problemSetService;
        this.jsonMapper = jsonMapper;
    }

    @PostMapping(path = "/api/studies/{studyId}/problem-sets", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ProblemSetResponse> upload(@AuthenticationPrincipal Long userId,
                                                     @PathVariable Long studyId,
                                                     HttpServletRequest request) throws IOException {
        UploadProblemSetRequest body = readUpload(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(problemSetService.upload(userId, studyId, body));
    }

    @GetMapping("/api/studies/{studyId}/problem-sets")
    public List<ProblemSetSummaryResponse> list(@AuthenticationPrincipal Long userId, @PathVariable Long studyId) {
        return problemSetService.list(userId, studyId);
    }

    @GetMapping("/api/problem-sets/{setId}")
    public ProblemSetDetailResponse detail(@AuthenticationPrincipal Long userId, @PathVariable Long setId) {
        return problemSetService.detail(userId, setId);
    }

    @DeleteMapping("/api/problem-sets/{setId}")
    public ResponseEntity<Void> delete(@AuthenticationPrincipal Long userId, @PathVariable Long setId) {
        problemSetService.delete(userId, setId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/api/guides/problem-set")
    public ProblemSetGuideResponse guide() {
        return problemSetService.guide();
    }

    /**
     * {@code Content-Length}가 1MB를 넘으면 읽지 않고 거절합니다. 헤더가 없거나(chunked) 실제 본문이 더 긴 경우를 위해 읽는 양도
     * 1MB+1바이트로 제한합니다.
     */
    private UploadProblemSetRequest readUpload(HttpServletRequest request) throws IOException {
        if (request.getContentLengthLong() > MAX_UPLOAD_BYTES) {
            throw tooLarge();
        }
        byte[] bytes;
        try (InputStream in = request.getInputStream()) {
            bytes = in.readNBytes(MAX_UPLOAD_BYTES + 1);
        }
        if (bytes.length > MAX_UPLOAD_BYTES) {
            throw tooLarge();
        }
        UploadProblemSetRequest body;
        try {
            body = jsonMapper.readValue(bytes, UploadProblemSetRequest.class);
        } catch (JacksonException e) {
            throw new BusinessException(ProblemSetErrorCode.INVALID_PROBLEM_SET);
        }
        if (body == null) {
            throw new BusinessException(ProblemSetErrorCode.INVALID_PROBLEM_SET);
        }
        return body;
    }

    private static BusinessException tooLarge() {
        return new BusinessException(ProblemSetErrorCode.INVALID_PROBLEM_SET,
                List.of(new ProblemSetValidator.Violation(null, null, "요청 크기는 1MB 이하여야 합니다.")));
    }
}
