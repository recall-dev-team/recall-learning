package com.recall.global.error;

import com.recall.global.error.ErrorResponse.FieldDetail;
import java.util.ArrayList;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.validation.method.ParameterErrors;
import org.springframework.validation.method.ParameterValidationResult;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/**
 * 모든 예외를 {@code { "code", "message", "details" }} 모양으로 응답합니다 (docs/API_SPEC.md "오류 응답").
 *
 * <p>정해진 예외만 코드로 바꾸고, 그 밖의 예외와 DB 오류는 코드 버그로 보고 500 {@code INTERNAL_ERROR}로 둡니다.
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<ErrorResponse> handleBusiness(BusinessException e) {
        return respond(e.getErrorCode(), e.getDetails());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> handleNotValid(MethodArgumentNotValidException e) {
        List<FieldDetail> details = new ArrayList<>();
        e.getBindingResult().getFieldErrors()
                .forEach(error -> details.add(new FieldDetail(error.getField(), error.getDefaultMessage())));
        e.getBindingResult().getGlobalErrors()
                .forEach(error -> details.add(new FieldDetail(error.getObjectName(), error.getDefaultMessage())));
        return respond(GlobalErrorCode.VALIDATION_ERROR, details);
    }

    /** {@code @RequestParam}, {@code @PathVariable} 등 메서드 파라미터에 붙인 제약({@code @Min} 등)의 위반. */
    @ExceptionHandler(HandlerMethodValidationException.class)
    public ResponseEntity<ErrorResponse> handleMethodValidation(HandlerMethodValidationException e) {
        List<FieldDetail> details = new ArrayList<>();
        for (ParameterValidationResult result : e.getParameterValidationResults()) {
            if (result instanceof ParameterErrors errors) {
                errors.getFieldErrors()
                        .forEach(error -> details.add(new FieldDetail(error.getField(), error.getDefaultMessage())));
                continue;
            }
            String parameterName = result.getMethodParameter().getParameterName();
            result.getResolvableErrors()
                    .forEach(error -> details.add(new FieldDetail(parameterName, error.getDefaultMessage())));
        }
        return respond(GlobalErrorCode.VALIDATION_ERROR, details);
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<ErrorResponse> handleMissingParameter(MissingServletRequestParameterException e) {
        return respond(GlobalErrorCode.VALIDATION_ERROR, List.of(new FieldDetail(e.getParameterName(), "필수 값입니다.")));
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ErrorResponse> handleTypeMismatch(MethodArgumentTypeMismatchException e) {
        return respond(GlobalErrorCode.VALIDATION_ERROR, List.of(new FieldDetail(e.getName(), "형식이 올바르지 않습니다.")));
    }

    /** JSON 문법 오류, 타입이 맞지 않는 값, 빈 본문. */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ErrorResponse> handleNotReadable(HttpMessageNotReadableException e) {
        return respond(GlobalErrorCode.VALIDATION_ERROR, List.of());
    }

    @ExceptionHandler({NoResourceFoundException.class, NoHandlerFoundException.class})
    public ResponseEntity<ErrorResponse> handleNoHandler(Exception e) {
        return respond(GlobalErrorCode.NOT_FOUND, List.of());
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ErrorResponse> handleMethodNotSupported(HttpRequestMethodNotSupportedException e) {
        // 405 응답에는 지원하는 메서드를 알리는 Allow 헤더를 붙인다 (예외의 getHeaders()에 들어 있음)
        return ResponseEntity.status(GlobalErrorCode.METHOD_NOT_ALLOWED.status())
                .headers(e.getHeaders())
                .body(ErrorResponse.of(GlobalErrorCode.METHOD_NOT_ALLOWED));
    }

    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public ResponseEntity<ErrorResponse> handleMediaTypeNotSupported(HttpMediaTypeNotSupportedException e) {
        return respond(GlobalErrorCode.UNSUPPORTED_MEDIA_TYPE, List.of());
    }

    /**
     * 낙관적 락 충돌. 커밋 시점에 나오므로 다시 읽어 다른 코드로 바꾸지 않습니다 (docs/API_SPEC.md "오류 응답").
     *
     * <p>JPA 경로는 자식 타입 {@code ObjectOptimisticLockingFailureException}으로 바뀌어 오지만, 다른 경로로 바뀐 예외도 같은
     * 응답이 되도록 부모 타입을 잡습니다.
     */
    @ExceptionHandler(OptimisticLockingFailureException.class)
    public ResponseEntity<ErrorResponse> handleOptimisticLock(OptimisticLockingFailureException e) {
        return respond(GlobalErrorCode.CONCURRENT_MODIFICATION, List.of());
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleUnexpected(Exception e) {
        log.error("처리하지 못한 예외", e);
        return respond(GlobalErrorCode.INTERNAL_ERROR, List.of());
    }

    private ResponseEntity<ErrorResponse> respond(ErrorCode errorCode, List<?> details) {
        return ResponseEntity.status(errorCode.status()).body(ErrorResponse.of(errorCode, details));
    }
}
