package com.recall.global.error;

import org.springframework.http.HttpStatus;

/**
 * 오류 코드가 지켜야 할 모양입니다. 각 도메인의 {@code {도메인}ErrorCode} enum이 구현합니다.
 *
 * <p>응답의 {@code code}는 enum 상수 이름과 같습니다 (docs/API_SPEC.md §0.4, docs/CODE_CONVENTIONS.md §4).
 * enum은 {@link #name()}을 이미 갖고 있으므로 {@link #code()}를 따로 구현하지 않습니다.
 */
public interface ErrorCode {

    HttpStatus status();

    String message();

    /** enum 상수 이름. enum이 구현하면 자동으로 채워집니다. */
    String name();

    default String code() {
        return name();
    }
}
