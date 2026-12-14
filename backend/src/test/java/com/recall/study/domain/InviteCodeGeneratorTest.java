package com.recall.study.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Random;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;

class InviteCodeGeneratorTest {

    private final InviteCodeGenerator generator = new InviteCodeGenerator();

    @RepeatedTest(50)
    void generatesSixCharactersFromAllowedAlphabet() {
        String code = generator.generate();

        assertThat(code).hasSize(InviteCodeGenerator.LENGTH);
        assertThat(code.chars()).allMatch(c -> InviteCodeGenerator.ALPHABET.indexOf(c) >= 0);
    }

    @Test
    void alphabetExcludesConfusableCharacters() {
        assertThat(InviteCodeGenerator.ALPHABET).doesNotContain("0", "O", "1", "I", "L");
        assertThat(InviteCodeGenerator.ALPHABET).hasSize(31);
    }

    @Test
    void sameSeedGivesSameCode() {
        String first = new InviteCodeGenerator(new Random(42)).generate();
        String second = new InviteCodeGenerator(new Random(42)).generate();

        assertThat(first).isEqualTo(second);
    }

    @Test
    void normalizeStripsAndUppercases() {
        assertThat(InviteCodeGenerator.normalize("  k7q2mx \t")).isEqualTo("K7Q2MX");
        assertThat(InviteCodeGenerator.normalize("K7Q2MX")).isEqualTo("K7Q2MX");
    }
}
