package com.recall.user.application;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class UserServiceNicknameTest {

    @Test
    void nameIsStrippedAndKept() {
        assertThat(UserService.initialNickname("  지우  ")).isEqualTo("지우");
    }

    @Test
    void blankNameGetsTemporaryNickname() {
        assertThat(UserService.initialNickname(null)).matches("사용자\\d{4}");
        assertThat(UserService.initialNickname("   ")).matches("사용자\\d{4}");
    }

    @Test
    void longNameIsCutTo20Characters() {
        assertThat(UserService.initialNickname("가".repeat(25))).isEqualTo("가".repeat(20));
        // 이모지는 Java char 2개지만 한 글자로 센다 (반쪽으로 자르지 않음)
        String emoji = "😀".repeat(21);
        assertThat(UserService.initialNickname(emoji).codePointCount(0, UserService.initialNickname(emoji).length()))
                .isEqualTo(20);
    }
}
