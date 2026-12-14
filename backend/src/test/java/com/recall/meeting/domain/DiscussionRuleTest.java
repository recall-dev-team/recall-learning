package com.recall.meeting.domain;

import static com.recall.meeting.domain.CandidateReason.CONFIDENT_WRONG;
import static com.recall.meeting.domain.CandidateReason.LOW_CORRECT_RATE;
import static com.recall.meeting.domain.CandidateReason.SPLIT;
import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class DiscussionRuleTest {

    @Test
    void correctRateIsZeroWithoutFirstAttempts() {
        assertThat(DiscussionRule.correctRate(0, 0)).isZero();
        assertThat(DiscussionRule.correctRate(4, 3)).isEqualTo(0.75);
    }

    @Test
    void splitIncludesBothBoundsAndLowIsBelowSplitLower() {
        assertThat(DiscussionRule.reasons(10, 0.3, 0)).containsExactly(SPLIT);
        assertThat(DiscussionRule.reasons(10, 0.7, 0)).containsExactly(SPLIT);
        assertThat(DiscussionRule.reasons(10, 0.29, 0)).containsExactly(LOW_CORRECT_RATE);
        assertThat(DiscussionRule.reasons(10, 0.71, 0)).isEmpty();
    }

    @Test
    void confidentWrongFromOnePersonAndCombinesWithRateReason() {
        assertThat(DiscussionRule.reasons(4, 0.5, 1)).containsExactly(CONFIDENT_WRONG, SPLIT);
        assertThat(DiscussionRule.reasons(4, 0.0, 4)).containsExactly(CONFIDENT_WRONG, LOW_CORRECT_RATE);
        assertThat(DiscussionRule.reasons(4, 1.0, 0)).isEmpty();
    }

    @Test
    void noRateReasonWithoutFirstAttempts() {
        assertThat(DiscussionRule.reasons(0, 0, 0)).isEmpty();
    }

    @Test
    void candidateNeedsHalfOfParticipantsAndAtLeastTwo() {
        assertThat(DiscussionRule.isCandidate(2, 4)).isTrue();
        assertThat(DiscussionRule.isCandidate(2, 5)).isFalse();
        assertThat(DiscussionRule.isCandidate(3, 5)).isTrue();
        assertThat(DiscussionRule.isCandidate(1, 1)).isFalse();
        assertThat(DiscussionRule.isCandidate(2, 2)).isTrue();
    }
}
