package com.recall.study.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;

import com.recall.TestcontainersConfiguration;
import com.recall.global.error.BusinessException;
import com.recall.study.application.dto.CreateStudyRequest;
import com.recall.study.application.dto.JoinStudyRequest;
import com.recall.study.application.dto.MemberResponse;
import com.recall.study.application.dto.StudyDetailResponse;
import com.recall.study.application.dto.StudyResponse;
import com.recall.study.domain.InviteCodeGenerator;
import com.recall.study.domain.StudyErrorCode;
import com.recall.study.domain.StudyMemberRepository;
import com.recall.study.domain.StudyRepository;
import com.recall.study.domain.StudyRole;
import com.recall.study.infrastructure.StudyTestData;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

/** 실제 MySQL(Testcontainers)에서 스터디 만들기·가입·조회 규칙을 확인합니다. 테스트마다 롤백됩니다. */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@Transactional
class StudyServiceTest {

    private static final long UNKNOWN_ID = Long.MAX_VALUE;

    @Autowired
    private StudyService studyService;
    @Autowired
    private StudyAccessReader studyAccessReader;
    @Autowired
    private StudyRepository studyRepository;
    @Autowired
    private StudyMemberRepository studyMemberRepository;
    @Autowired
    private EntityManager em;
    @Autowired
    private JdbcTemplate jdbcTemplate;
    @MockitoBean
    private InviteCodeGenerator inviteCodeGenerator;

    private final InviteCodeGenerator realGenerator = new InviteCodeGenerator();
    private StudyTestData data;

    @BeforeEach
    void setUp() {
        data = new StudyTestData(jdbcTemplate, studyRepository, studyMemberRepository);
        // 기본은 실제 생성기처럼 동작하게 하고, 겹침을 확인하는 테스트에서만 바꾼다
        given(inviteCodeGenerator.generate()).willAnswer(invocation -> realGenerator.generate());
    }

    @Test
    void createMakesCreatorLeaderAndReturnsInviteCode() {
        long userId = data.insertUser();

        StudyResponse response = studyService.create(userId, new CreateStudyRequest("CS 면접 스터디"));

        assertThat(response.name()).isEqualTo("CS 면접 스터디");
        assertThat(response.role()).isEqualTo(StudyRole.LEADER);
        assertThat(response.inviteCode()).hasSize(InviteCodeGenerator.LENGTH);
        assertThat(studyAccessReader.currentStudyId(userId)).contains(response.id());
        assertThat(studyAccessReader.currentMembership(userId)).get()
                .extracting(m -> m.role()).isEqualTo("LEADER");
    }

    @Test
    void createFailsWhenAlreadyInStudy() {
        long userId = data.insertUser();
        studyService.create(userId, new CreateStudyRequest("첫 스터디"));

        assertBusinessError(() -> studyService.create(userId, new CreateStudyRequest("둘째 스터디")),
                StudyErrorCode.ALREADY_IN_STUDY);
    }

    @Test
    void createRetriesWhenInviteCodeAlreadyExists() {
        long first = data.insertUser();
        String taken = studyService.create(first, new CreateStudyRequest("첫 스터디")).inviteCode();
        given(inviteCodeGenerator.generate()).willReturn(taken, "NEWCDE");

        StudyResponse response = studyService.create(data.insertUser(), new CreateStudyRequest("둘째 스터디"));

        assertThat(response.inviteCode()).isEqualTo("NEWCDE");
    }

    @Test
    void createFailsWhenInviteCodeKeepsColliding() {
        String taken = studyService.create(data.insertUser(), new CreateStudyRequest("첫 스터디")).inviteCode();
        given(inviteCodeGenerator.generate()).willReturn(taken);
        long userId = data.insertUser();

        assertThatThrownBy(() -> studyService.create(userId, new CreateStudyRequest("둘째 스터디")))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void joinAddsMemberAndReturnsDetailInJoinOrder() {
        long leader = data.insertUser("하은");
        long member = data.insertUser("지우");
        StudyResponse study = studyService.create(leader, new CreateStudyRequest("CS 면접 스터디"));

        StudyDetailResponse detail = studyService.join(member, new JoinStudyRequest(study.inviteCode()));

        assertThat(detail.id()).isEqualTo(study.id());
        assertThat(detail.inviteCode()).isNull();
        assertThat(detail.members()).containsExactly(
                new MemberResponse("하은", StudyRole.LEADER),
                new MemberResponse("지우", StudyRole.MEMBER));
        assertThat(studyAccessReader.currentMembership(member)).get()
                .extracting(m -> m.role()).isEqualTo("MEMBER");
    }

    @Test
    void joinAcceptsLowercaseAndSurroundingSpaces() {
        StudyResponse study = studyService.create(data.insertUser(), new CreateStudyRequest("스터디"));
        long member = data.insertUser();

        StudyDetailResponse detail = studyService.join(member,
                new JoinStudyRequest("  " + study.inviteCode().toLowerCase() + " "));

        assertThat(detail.id()).isEqualTo(study.id());
    }

    @Test
    void joinFailsWithUnknownInviteCode() {
        long userId = data.insertUser();

        assertBusinessError(() -> studyService.join(userId, new JoinStudyRequest("ZZZZZZ")),
                StudyErrorCode.INVALID_INVITE_CODE);
    }

    @Test
    void joinFailsWhenAlreadyInStudy() {
        long leader = data.insertUser();
        StudyResponse study = studyService.create(leader, new CreateStudyRequest("스터디"));
        long other = data.insertUser();
        StudyResponse otherStudy = studyService.create(other, new CreateStudyRequest("다른 스터디"));

        // 이미 자기 스터디가 있는 사람은 다른 스터디에도, 자기 스터디에도 다시 가입할 수 없다
        assertBusinessError(() -> studyService.join(other, new JoinStudyRequest(study.inviteCode())),
                StudyErrorCode.ALREADY_IN_STUDY);
        assertBusinessError(() -> studyService.join(other, new JoinStudyRequest(otherStudy.inviteCode())),
                StudyErrorCode.ALREADY_IN_STUDY);
    }

    @Test
    void joinChecksMembershipBeforeInviteCode() {
        long leader = data.insertUser();
        studyService.create(leader, new CreateStudyRequest("스터디"));

        // 소속 여부를 먼저 검사하므로, 스터디에 속한 사람은 없는 코드를 넣어도 INVALID_INVITE_CODE가 아니다
        assertBusinessError(() -> studyService.join(leader, new JoinStudyRequest("ZZZZZZ")),
                StudyErrorCode.ALREADY_IN_STUDY);
    }

    @Test
    void detailShowsInviteCodeOnlyToLeader() {
        long leader = data.insertUser();
        long member = data.insertUser();
        StudyResponse study = studyService.create(leader, new CreateStudyRequest("스터디"));
        studyService.join(member, new JoinStudyRequest(study.inviteCode()));

        assertThat(studyService.getDetail(leader, study.id()).inviteCode()).isEqualTo(study.inviteCode());
        assertThat(studyService.getDetail(member, study.id()).inviteCode()).isNull();
    }

    @Test
    void detailExcludesMembersWhoLeft() {
        long leader = data.insertUser("하은");
        long left = data.insertUser("떠난 사람");
        StudyResponse study = studyService.create(leader, new CreateStudyRequest("스터디"));
        studyService.join(left, new JoinStudyRequest(study.inviteCode()));
        studyMemberRepository.findActiveWithStudyByUserId(left).orElseThrow().leave();
        em.flush();

        assertThat(studyService.getDetail(leader, study.id()).members())
                .containsExactly(new MemberResponse("하은", StudyRole.LEADER));
    }

    @Test
    void detailRejectsNonMemberAndUnknownStudyAlike() {
        StudyResponse study = studyService.create(data.insertUser(), new CreateStudyRequest("스터디"));
        long outsider = data.insertUser();

        assertBusinessError(() -> studyService.getDetail(outsider, study.id()), StudyErrorCode.NOT_STUDY_MEMBER);
        assertBusinessError(() -> studyService.getDetail(outsider, UNKNOWN_ID), StudyErrorCode.NOT_STUDY_MEMBER);
    }

    private void assertBusinessError(Runnable call, StudyErrorCode expected) {
        assertThatThrownBy(call::run)
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(expected);
    }
}
