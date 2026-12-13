package com.recall.meeting.domain;

import static com.recall.meeting.domain.CandidateReason.CONFIDENT_WRONG;
import static com.recall.meeting.domain.CandidateReason.SPLIT;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

class CandidateReasonsConverterTest {

    private final CandidateReasonsConverter converter = new CandidateReasonsConverter();

    @Test
    void joinsWithCommaAndSplitsBack() {
        assertThat(converter.convertToDatabaseColumn(List.of(CONFIDENT_WRONG, SPLIT))).isEqualTo("CONFIDENT_WRONG,SPLIT");
        assertThat(converter.convertToEntityAttribute("CONFIDENT_WRONG,SPLIT")).containsExactly(CONFIDENT_WRONG, SPLIT);
    }

    @Test
    void noReasonIsEmptyString() {
        assertThat(converter.convertToDatabaseColumn(List.of())).isEmpty();
        assertThat(converter.convertToEntityAttribute("")).isEmpty();
    }
}
