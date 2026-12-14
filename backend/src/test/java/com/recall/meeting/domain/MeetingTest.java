package com.recall.meeting.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;

class MeetingTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 16, 21, 0);

    @Test
    void createStartsInProgressWithFlag() {
        Meeting meeting = Meeting.create(1L, "12/16 운영체제 모임", LocalDate.of(2026, 12, 16));

        assertThat(meeting.getStatus()).isEqualTo(MeetingStatus.IN_PROGRESS);
        assertThat(meeting.getInProgressFlag()).isEqualTo((byte) 1);
        assertThat(meeting.getCompletedAt()).isNull();
        assertThat(meeting.isInProgress()).isTrue();
    }

    @Test
    void completeClearsFlagAndRecordsTime() {
        Meeting meeting = Meeting.create(1L, "모임", LocalDate.of(2026, 12, 16));

        meeting.complete(NOW);

        assertThat(meeting.getStatus()).isEqualTo(MeetingStatus.COMPLETED);
        assertThat(meeting.getInProgressFlag()).isNull();
        assertThat(meeting.getCompletedAt()).isEqualTo(NOW);
        assertThat(meeting.isInProgress()).isFalse();
    }

    @Test
    void completeTwiceIsRejected() {
        Meeting meeting = Meeting.create(1L, "모임", LocalDate.of(2026, 12, 16));
        meeting.complete(NOW);

        assertThatThrownBy(() -> meeting.complete(NOW.plusHours(1)))
                .isInstanceOf(IllegalStateException.class);
        assertThat(meeting.getCompletedAt()).isEqualTo(NOW);
    }

    @Test
    void titleAndDateChangeWhileInProgress() {
        Meeting meeting = Meeting.create(1L, "모임", LocalDate.of(2026, 12, 16));

        meeting.changeTitle("연기한 모임");
        meeting.changeMeetingDate(LocalDate.of(2026, 12, 17));

        assertThat(meeting.getTitle()).isEqualTo("연기한 모임");
        assertThat(meeting.getMeetingDate()).isEqualTo(LocalDate.of(2026, 12, 17));
    }

    @Test
    void completedMeetingRejectsTitleAndDateChange() {
        Meeting meeting = Meeting.create(1L, "모임", LocalDate.of(2026, 12, 16));
        meeting.complete(NOW);

        assertThatThrownBy(() -> meeting.changeTitle("새 제목")).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> meeting.changeMeetingDate(LocalDate.of(2026, 12, 20)))
                .isInstanceOf(IllegalStateException.class);
        assertThat(meeting.getTitle()).isEqualTo("모임");
    }
}
