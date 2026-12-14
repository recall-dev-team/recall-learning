package com.recall.study.domain;

import java.security.SecureRandom;
import java.util.Locale;
import java.util.Objects;
import java.util.random.RandomGenerator;
import org.springframework.stereotype.Component;

/**
 * 스터디 초대 코드를 만듭니다. 6자리이고, 손으로 옮겨 적을 때 헷갈리는 문자(0·O, 1·I·L)를 뺀
 * 대문자와 숫자 31자만 씁니다. 겹치는지는 확인하지 않으므로 저장하기 전에 부르는 쪽이 확인합니다.
 */
@Component
public class InviteCodeGenerator {

    public static final int LENGTH = 6;
    static final String ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZ23456789";

    private final RandomGenerator random;

    public InviteCodeGenerator() {
        this(new SecureRandom());
    }

    InviteCodeGenerator(RandomGenerator random) {
        this.random = Objects.requireNonNull(random);
    }

    public String generate() {
        StringBuilder code = new StringBuilder(LENGTH);
        for (int i = 0; i < LENGTH; i++) {
            code.append(ALPHABET.charAt(random.nextInt(ALPHABET.length())));
        }
        return code.toString();
    }

    /** 사용자가 입력한 코드를 찾을 수 있는 모양으로 바꿉니다: 앞뒤 공백을 지우고 대문자로. */
    public static String normalize(String input) {
        return input.strip().toUpperCase(Locale.ROOT);
    }
}
