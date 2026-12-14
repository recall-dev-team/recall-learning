package com.recall.user.application.dto;

import jakarta.validation.constraints.NotNull;

public record DevLoginRequest(@NotNull Long userId) {
}
