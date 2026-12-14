package com.recall.study.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.recall.TestcontainersConfiguration;
import com.recall.study.domain.Study;
import com.recall.study.domain.StudyMember;
import com.recall.study.domain.StudyMemberRepository;
import com.recall.study.domain.StudyMemberStatus;
import com.recall.study.domain.StudyRepository;
import com.recall.study.domain.StudyRole;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/** 실제 MySQL(Testcontainers)에서 Study·StudyMember 매핑과 고유 제약을 확인합니다. 테스트마다 롤백됩니다. */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@Transactional
class StudyMemberRepositoryTest {

    @Autowired
    private StudyRepository studyRepository;
    @Autowired
    private StudyMemberRepository studyMemberRepository;
    @Autowired
    private EntityManager em;
    @Autowired
    private JdbcTemplate jdbcTemplate;

    private StudyTestData data;

    @BeforeEach
    void setUp() {
        data = new StudyTestData(jdbcTemplate, studyRepository, studyMemberRepository);
    }

    @Test
    void savesAndReadsActiveMemberWithStudy() {
        long userId = data.insertUser();
        Study study = data.saveStudy("CS 면접 스터디");
        data.saveLeader(study, userId);
        em.flush();
        em.clear();

        StudyMember found = studyMemberRepository.findActiveWithStudyByUserId(userId).orElseThrow();

        assertThat(found.getStudy().getId()).isEqualTo(study.getId());
        assertThat(found.getStudy().getName()).isEqualTo("CS 면접 스터디");
        assertThat(found.getRole()).isEqualTo(StudyRole.LEADER);
        assertThat(found.getStatus()).isEqualTo(StudyMemberStatus.ACTIVE);
        assertThat(found.getActiveFlag()).isEqualTo((byte) 1);
        assertThat(found.getCreatedAt()).isNotNull();
    }

    @Test
    void leaveIsStoredWithNullFlag() {
        long userId = data.insertUser();
        StudyMember member = data.saveMember(data.saveStudy("스터디"), userId);
        member.leave();
        em.flush();
        em.clear();

        Byte flag = jdbcTemplate.queryForObject(
                "SELECT active_flag FROM study_member WHERE id = ?", Byte.class, member.getId());
        String status = jdbcTemplate.queryForObject(
                "SELECT status FROM study_member WHERE id = ?", String.class, member.getId());

        assertThat(flag).isNull();
        assertThat(status).isEqualTo("LEFT");
        assertThat(studyMemberRepository.findActiveWithStudyByUserId(userId)).isEmpty();
    }

    @Test
    void secondActiveStudyIsRejectedByUniqueConstraint() {
        long userId = data.insertUser();
        data.saveMember(data.saveStudy("첫 스터디"), userId);
        em.flush();

        Study other = data.saveStudy("둘째 스터디");

        assertThatThrownBy(() -> {
            data.saveMember(other, userId);
            em.flush();
        }).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void canJoinAnotherStudyAfterLeaving() {
        long userId = data.insertUser();
        StudyMember first = data.saveMember(data.saveStudy("첫 스터디"), userId);
        first.leave();
        em.flush();

        Study other = data.saveStudy("둘째 스터디");
        data.saveMember(other, userId);
        em.flush();
        em.clear();

        assertThat(studyMemberRepository.findActiveWithStudyByUserId(userId))
                .get()
                .extracting(member -> member.getStudy().getId())
                .isEqualTo(other.getId());
    }

    @Test
    void activeUserIdsAreInJoinOrderWithoutLeftMembers() {
        long leader = data.insertUser();
        long left = data.insertUser();
        long member = data.insertUser();
        Study study = data.saveStudy("스터디");
        data.saveLeader(study, leader);
        data.saveMember(study, left).leave();
        data.saveMember(study, member);
        em.flush();
        em.clear();

        assertThat(studyMemberRepository.findActiveUserIdsByStudyId(study.getId()))
                .containsExactly(leader, member);
    }
}
