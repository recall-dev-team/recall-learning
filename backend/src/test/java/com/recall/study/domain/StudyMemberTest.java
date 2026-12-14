package com.recall.study.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class StudyMemberTest {

    private final Study study = Study.create("CS 면접 스터디", "K7Q2MX");

    @Test
    void leaderJoinsActiveWithFlag() {
        StudyMember member = StudyMember.leader(study, 1L);

        assertThat(member.getRole()).isEqualTo(StudyRole.LEADER);
        assertThat(member.getStatus()).isEqualTo(StudyMemberStatus.ACTIVE);
        assertThat(member.getActiveFlag()).isEqualTo((byte) 1);
        assertThat(member.isActive()).isTrue();
    }

    @Test
    void memberJoinsActiveWithFlag() {
        StudyMember member = StudyMember.member(study, 2L);

        assertThat(member.getRole()).isEqualTo(StudyRole.MEMBER);
        assertThat(member.getStatus()).isEqualTo(StudyMemberStatus.ACTIVE);
        assertThat(member.getActiveFlag()).isEqualTo((byte) 1);
    }

    @Test
    void leaveClearsFlagAndKeepsRole() {
        StudyMember member = StudyMember.member(study, 2L);

        member.leave();

        assertThat(member.getStatus()).isEqualTo(StudyMemberStatus.LEFT);
        assertThat(member.getActiveFlag()).isNull();
        assertThat(member.isActive()).isFalse();
        assertThat(member.getRole()).isEqualTo(StudyRole.MEMBER);
    }

    @Test
    void leaveTwiceFails() {
        StudyMember member = StudyMember.member(study, 2L);
        member.leave();

        assertThatThrownBy(member::leave).isInstanceOf(IllegalStateException.class);
    }
}
