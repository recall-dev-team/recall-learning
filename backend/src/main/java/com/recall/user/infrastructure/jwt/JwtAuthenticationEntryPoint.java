package com.recall.user.infrastructure.jwt;

import com.recall.global.error.ErrorCode;
import com.recall.global.error.ErrorResponse;
import com.recall.user.domain.UserErrorCode;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.springframework.http.MediaType;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/**
 * 로그인하지 않은 요청에 302 리다이렉트 대신 401 JSON을 응답합니다 (docs/API_SPEC.md §2 "로그인하지 않은 API 요청").
 *
 * <p>Security 필터 단계의 오류라 {@code GlobalExceptionHandler}가 잡지 못하므로, 같은 {@link ErrorResponse} 모양으로 직접 씁니다.
 * {@link JwtAuthenticationFilter}가 기록한 코드({@code TOKEN_EXPIRED}, {@code INVALID_TOKEN})가 있으면 그 코드를,
 * 없으면 토큰이 없는 것이므로 {@code UNAUTHENTICATED}를 씁니다.
 */
@Component
public class JwtAuthenticationEntryPoint implements AuthenticationEntryPoint {

    private final JsonMapper jsonMapper;

    public JwtAuthenticationEntryPoint(JsonMapper jsonMapper) {
        this.jsonMapper = jsonMapper;
    }

    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response,
                         AuthenticationException authException) throws IOException {
        ErrorCode errorCode = request.getAttribute(JwtAuthenticationFilter.ERROR_CODE_ATTRIBUTE) instanceof ErrorCode code
                ? code
                : UserErrorCode.UNAUTHENTICATED;

        response.setStatus(errorCode.status().value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        jsonMapper.writeValue(response.getOutputStream(), ErrorResponse.of(errorCode));
    }
}
