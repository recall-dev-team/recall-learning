package com.recall.study.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.recall.TestcontainersConfiguration;
import com.recall.global.error.BusinessException;
import com.recall.study.application.dto.MembershipInfo;
import com.recall.study.domain.Study;
import com.recall.study.domain.StudyErrorCode;
import com.recall.study.domain.StudyMemberRepository;
import com.recall.study.domain.StudyRepository;
import com.recall.study.infrastructure.StudyTestData;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/** 실제 MySQL(Testcontainers)에서 study 계약의 구성원·스터디장 판단을 확인합니다. 테스트마다 롤백됩니다. */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@Transactional
class StudyAccessReaderTest {

    private static final long UNKNOWN_ID = Long.MAX_VALUE;

    @Autowired
    private StudyAccessReader reader;
    @Autowired
    private StudyRepository studyRepository;
    @Autowired
    private StudyMemberRepository studyMemberRepository;
    @Autowired
    private EntityManager em;
    @Autowired
    private JdbcTemplate jdbcTemplate;

    private Study study;
    private Study otherStudy;
    private long leader;
    private long member;
    private long leftMember;
    private long outsider;

    @BeforeEach
    void setUp() {
        StudyTestData data = new StudyTestData(jdbcTemplate, studyRepository, studyMemberRepository);
        leader = data.insertUser();
        member = data.insertUser();
        leftMember = data.insertUser();
        outsider = data.insertUser();

        study = data.saveStudy("CS 면접 스터디");
        data.saveLeader(study, leader);
        data.saveMember(study, member);
        data.saveMember(study, leftMember).leave();

        otherStudy = data.saveStudy("다른 스터디");
        data.saveLeader(otherStudy, outsider);

        em.flush();
        em.clear();
    }

    @Test
    void requireMemberPassesForActiveLeaderAndMember() {
        assertThatCode(() -> reader.requireMember(leader, study.getId())).doesNotThrowAnyException();
        assertThatCode(() -> reader.requireMember(member, study.getId())).doesNotThrowAnyException();
    }

    @Test
    void requireMemberRejectsLeftMemberAndOutsider() {
        assertForbidden(() -> reader.requireMember(leftMember, study.getId()), StudyErrorCode.NOT_STUDY_MEMBER);
        assertForbidden(() -> reader.requireMember(outsider, study.getId()), StudyErrorCode.NOT_STUDY_MEMBER);
        assertForbidden(() -> reader.requireMember(leader, UNKNOWN_ID), StudyErrorCode.NOT_STUDY_MEMBER);
    }

    @Test
    void requireLeaderPassesOnlyForLeader() {
        assertThatCode(() -> reader.requireLeader(leader, study.getId())).doesNotThrowAnyException();
    }

    @Test
    void requireLeaderRejectsMemberWithNotStudyLeader() {
        assertForbidden(() -> reader.requireLeader(member, study.getId()), StudyErrorCode.NOT_STUDY_LEADER);
    }

    @Test
    void requireLeaderRejectsNonMemberWithNotStudyLeader() {
        // 구성원이 아닌 사람도 NOT_STUDY_LEADER (StudyAccessReader#requireLeader의 Javadoc대로)
        assertForbidden(() -> reader.requireLeader(outsider, study.getId()), StudyErrorCode.NOT_STUDY_LEADER);
        assertForbidden(() -> reader.requireLeader(leftMember, study.getId()), StudyErrorCode.NOT_STUDY_LEADER);
    }

    @Test
    void requireLeaderRejectsLeaderWhoLeft() {
        studyMemberRepository.findActiveWithStudyByUserId(leader).orElseThrow().leave();
        em.flush();

        assertForbidden(() -> reader.requireLeader(leader, study.getId()), StudyErrorCode.NOT_STUDY_LEADER);
    }

    @Test
    void currentStudyIdReturnsActiveStudyOnly() {
        assertThat(reader.currentStudyId(member)).contains(study.getId());
        assertThat(reader.currentStudyId(leftMember)).isEmpty();
        assertThat(reader.currentStudyId(UNKNOWN_ID)).isEmpty();
    }

    @Test
    void currentMembershipHasStudyNameAndRole() {
        assertThat(reader.currentMembership(leader))
                .contains(new MembershipInfo(study.getId(), "CS 면접 스터디", "LEADER"));
        assertThat(reader.currentMembership(member))
                .contains(new MembershipInfo(study.getId(), "CS 면접 스터디", "MEMBER"));
    }

    @Test
    void currentMembershipIsEmptyWithoutActiveStudy() {
        assertThat(reader.currentMembership(leftMember)).isEmpty();
        assertThat(reader.currentMembership(UNKNOWN_ID)).isEmpty();
    }

    @Test
    void activeMemberIdsExcludeLeftMembersInJoinOrder() {
        assertThat(reader.activeMemberIds(study.getId())).containsExactly(leader, member);
        assertThat(reader.activeMemberIds(otherStudy.getId())).containsExactly(outsider);
    }

    @Test
    void activeMemberIdsIsEmptyForUnknownStudy() {
        assertThat(reader.activeMemberIds(UNKNOWN_ID)).isEmpty();
    }

    private void assertForbidden(Runnable call, StudyErrorCode expected) {
        assertThatThrownBy(call::run)
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(expected);
    }
}
