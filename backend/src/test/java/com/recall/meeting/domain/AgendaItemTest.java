package com.recall.meeting.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class AgendaItemTest {

    private final Meeting meeting = Meeting.create(1L, "모임", LocalDate.of(2026, 12, 16));

    @Test
    void refreshSnapshotReplacesStatsWhileNoResult() {
        AgendaItem item = AgendaItem.create(meeting, 10L, 0, 0, 0, List.of());

        item.refreshSnapshot(2, 0.5, 1, List.of(CandidateReason.CONFIDENT_WRONG, CandidateReason.SPLIT));

        assertThat(item.getSnapshotFirstAttempts()).isEqualTo(2);
        assertThat(item.getSnapshotCorrectRate()).isEqualTo(0.5);
        assertThat(item.getSnapshotConfidentWrong()).isEqualTo(1);
        assertThat(item.getSnapshotReasons()).containsExactly(CandidateReason.CONFIDENT_WRONG, CandidateReason.SPLIT);
    }

    @Test
    void refreshSnapshotIsRejectedOnceResultIsRecorded() {
        AgendaItem item = AgendaItem.create(meeting, 10L, 1, 0, 1, List.of(CandidateReason.CONFIDENT_WRONG));
        item.recordResult("결론", "기준", null);

        assertThatThrownBy(() -> item.refreshSnapshot(2, 0.5, 1, List.of()))
                .isInstanceOf(IllegalStateException.class);
        assertThat(item.getSnapshotFirstAttempts()).isEqualTo(1);
    }
}
