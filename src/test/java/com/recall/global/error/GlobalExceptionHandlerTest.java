package com.recall.global.error;

import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/**
 * 각 예외가 정해진 HTTP 상태와 {@code { code, message, details }} 모양으로 응답되는지 확인합니다 (docs/API_SPEC.md "오류 응답").
 *
 * <p>Security 설정과 무관하게 예외 처리만 보려고 테스트용 Controller와 핸들러만 묶은 standalone MockMvc를 씁니다.
 */
class GlobalExceptionHandlerTest {

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new TestController())
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void businessExceptionUsesItsErrorCode() throws Exception {
        expectError(mockMvc.perform(get("/test/business")), HttpStatus.BAD_REQUEST, "SAMPLE_RULE", "샘플 규칙 위반입니다.")
                .andExpect(jsonPath("$.details", empty()));
    }

    @Test
    void businessExceptionKeepsDetails() throws Exception {
        expectError(mockMvc.perform(get("/test/business-details")), HttpStatus.BAD_REQUEST, "SAMPLE_RULE",
                "샘플 규칙 위반입니다.")
                .andExpect(jsonPath("$.details", hasSize(2)))
                .andExpect(jsonPath("$.details[0]").value(7))
                .andExpect(jsonPath("$.details[1]").value(8));
    }

    @Test
    void globalErrorCodeIsUsableAsBusinessException() throws Exception {
        expectError(mockMvc.perform(get("/test/not-found")), HttpStatus.NOT_FOUND, "NOT_FOUND", "대상을 찾을 수 없습니다.");
    }

    @Test
    void invalidRequestBodyReturnsFieldReasons() throws Exception {
        expectError(mockMvc.perform(post("/test/valid")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": \" \", \"count\": 0}")),
                HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "요청 값이 올바르지 않습니다.")
                .andExpect(jsonPath("$.details", hasSize(2)))
                .andExpect(jsonPath("$.details[*].field", containsInAnyOrder("name", "count")))
                .andExpect(jsonPath("$.details[*].reason", containsInAnyOrder("이름은 필수입니다.", "1 이상이어야 합니다.")));
    }

    @Test
    void malformedJsonIsValidationError() throws Exception {
        expectError(mockMvc.perform(post("/test/valid")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": ")),
                HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "요청 값이 올바르지 않습니다.");
    }

    @Test
    void missingParameterIsValidationError() throws Exception {
        expectError(mockMvc.perform(get("/test/param")), HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "요청 값이 올바르지 않습니다.")
                .andExpect(jsonPath("$.details[0].field").value("count"));
    }

    @Test
    void parameterTypeMismatchIsValidationError() throws Exception {
        expectError(mockMvc.perform(get("/test/param").param("count", "abc")), HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                "요청 값이 올바르지 않습니다.")
                .andExpect(jsonPath("$.details[0].field").value("count"));
    }

    @Test
    void emptyBodyIsValidationError() throws Exception {
        expectError(mockMvc.perform(post("/test/valid").contentType(MediaType.APPLICATION_JSON)),
                HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "요청 값이 올바르지 않습니다.");
    }

    @Test
    void methodParameterConstraintViolationReturnsFieldReasons() throws Exception {
        expectError(mockMvc.perform(get("/test/min").param("count", "0")), HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                "요청 값이 올바르지 않습니다.")
                .andExpect(jsonPath("$.details", hasSize(1)))
                .andExpect(jsonPath("$.details[0].field").value("count"))
                .andExpect(jsonPath("$.details[0].reason").value("1 이상이어야 합니다."));
    }

    @Test
    void unsupportedContentTypeIsUnsupportedMediaType() throws Exception {
        expectError(mockMvc.perform(post("/test/valid").contentType(MediaType.TEXT_PLAIN).content("hello")),
                HttpStatus.UNSUPPORTED_MEDIA_TYPE, "UNSUPPORTED_MEDIA_TYPE", "지원하지 않는 요청 형식입니다.");
    }

    /** 실제 애플리케이션에서는 정적 리소스 핸들러가 없는 경로에 이 예외를 던진다. */
    @Test
    void noResourceFoundIsNotFound() throws Exception {
        expectError(mockMvc.perform(get("/test/no-resource")), HttpStatus.NOT_FOUND, "NOT_FOUND", "대상을 찾을 수 없습니다.");
    }

    @Test
    void unknownUrlIsNotFound() throws Exception {
        expectError(mockMvc.perform(get("/test/unknown")), HttpStatus.NOT_FOUND, "NOT_FOUND", "대상을 찾을 수 없습니다.");
    }

    @Test
    void unsupportedMethodIsMethodNotAllowed() throws Exception {
        expectError(mockMvc.perform(delete("/test/business")), HttpStatus.METHOD_NOT_ALLOWED, "METHOD_NOT_ALLOWED",
                "지원하지 않는 요청 방식입니다.")
                .andExpect(header().string(HttpHeaders.ALLOW, "GET"));
    }

    @Test
    void optimisticLockFailureIsConcurrentModification() throws Exception {
        expectError(mockMvc.perform(get("/test/optimistic-lock")), HttpStatus.BAD_REQUEST, "CONCURRENT_MODIFICATION",
                "다른 요청이 먼저 처리되었습니다. 다시 시도해 주세요.");
    }

    @Test
    void parentOptimisticLockFailureIsConcurrentModification() throws Exception {
        // JPA가 아닌 경로로 바뀐 낙관적 락 예외(부모 타입)도 500이 아니라 같은 응답이어야 한다
        expectError(mockMvc.perform(get("/test/optimistic-lock-parent")), HttpStatus.BAD_REQUEST, "CONCURRENT_MODIFICATION",
                "다른 요청이 먼저 처리되었습니다. 다시 시도해 주세요.");
    }

    @Test
    void dataIntegrityViolationIsInternalError() throws Exception {
        expectError(mockMvc.perform(get("/test/db-error")), HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR",
                "서버 오류가 발생했습니다.");
    }

    @Test
    void unexpectedExceptionIsInternalErrorWithoutItsMessage() throws Exception {
        expectError(mockMvc.perform(get("/test/unexpected")), HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR",
                "서버 오류가 발생했습니다.")
                .andExpect(content().string(not(containsString("내부 정보"))));
    }

    private ResultActions expectError(ResultActions result, HttpStatus status, String code, String message)
            throws Exception {
        return result
                .andExpect(status().is(status.value()))
                .andExpect(jsonPath("$.code").value(code))
                .andExpect(jsonPath("$.message").value(message))
                .andExpect(jsonPath("$.details").isArray());
    }

    /** 도메인 enum이 {@link ErrorCode}를 구현하는 방식을 흉내 낸 테스트용 코드. */
    enum SampleErrorCode implements ErrorCode {
        SAMPLE_RULE(HttpStatus.BAD_REQUEST, "샘플 규칙 위반입니다.");

        private final HttpStatus status;
        private final String message;

        SampleErrorCode(HttpStatus status, String message) {
            this.status = status;
            this.message = message;
        }

        @Override
        public HttpStatus status() {
            return status;
        }

        @Override
        public String message() {
            return message;
        }
    }

    record SampleRequest(@NotBlank(message = "이름은 필수입니다.") String name,
                         @Min(value = 1, message = "1 이상이어야 합니다.") int count) {
    }

    @RestController
    static class TestController {

        @GetMapping("/test/business")
        void business() {
            throw new BusinessException(SampleErrorCode.SAMPLE_RULE);
        }

        @GetMapping("/test/business-details")
        void businessWithDetails() {
            throw new BusinessException(SampleErrorCode.SAMPLE_RULE, List.of(7L, 8L));
        }

        @GetMapping("/test/not-found")
        void notFound() {
            throw new BusinessException(GlobalErrorCode.NOT_FOUND);
        }

        @PostMapping("/test/valid")
        void valid(@Valid @RequestBody SampleRequest request) {
        }

        @GetMapping("/test/param")
        void param(@RequestParam int count) {
        }

        @GetMapping("/test/min")
        void min(@RequestParam @Min(value = 1, message = "1 이상이어야 합니다.") int count) {
        }

        @GetMapping("/test/no-resource")
        void noResource() throws NoResourceFoundException {
            throw new NoResourceFoundException(HttpMethod.GET, "/test/no-resource", "test/no-resource");
        }

        @GetMapping("/test/optimistic-lock")
        void optimisticLock() {
            throw new ObjectOptimisticLockingFailureException(Object.class, 1L);
        }

        @GetMapping("/test/optimistic-lock-parent")
        void optimisticLockParent() {
            throw new OptimisticLockingFailureException("다른 경로의 낙관적 락 충돌");
        }

        @GetMapping("/test/db-error")
        void dbError() {
            throw new DataIntegrityViolationException("외래 키 위반");
        }

        @GetMapping("/test/unexpected")
        void unexpected() {
            throw new IllegalStateException("내부 정보");
        }
    }
}
