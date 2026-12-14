package com.recall.meeting.presentation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.closeTo;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.recall.TestcontainersConfiguration;
import com.recall.meeting.MeetingTestClock;
import com.recall.meeting.domain.Meeting;
import com.recall.meeting.domain.MeetingQuestionRepository;
import com.recall.meeting.domain.MeetingRepository;
import com.recall.meeting.infrastructure.MeetingTestData;
import jakarta.persistence.EntityManager;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

/**
 * 토론 통계·후보·안건·결과·완료 API의 권한, 규칙 위반 코드, 응답 모양을 실제 MySQL과 다른 도메인의 실제 계약으로 확인합니다.
 * 오늘은 {@link MeetingTestClock}의 2026-12-13이고 모임 날짜는 2026-12-16입니다. 테스트마다 롤백되며, 동시 요청은
 * {@code DiscussionConcurrencyTest}가 봅니다.
 */
@Import({TestcontainersConfiguration.class, DiscussionControllerTest.TestClockConfig.class})
@SpringBootTest
@AutoConfigureMockMvc
// 이 클래스만 쓰는 컨텍스트라 끝나면 닫아 MySQL 컨테이너를 내린다 (MeetingControllerTest와 같은 이유)
@DirtiesContext
@Transactional
class DiscussionControllerTest {

    private static final LocalDate MEETING_DATE = LocalDate.of(2026, 12, 16);

    @TestConfiguration(proxyBeanMethods = false)
    static class TestClockConfig {
        @Bean
        @Primary
        MeetingTestClock meetingTestClock() {
            return new MeetingTestClock();
        }
    }

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JdbcTemplate jdbcTemplate;
    @Autowired
    private MeetingRepository meetingRepository;
    @Autowired
    private MeetingQuestionRepository meetingQuestionRepository;
    @Autowired
    private MeetingTestClock clock;
    @Autowired
    private EntityManager entityManager;

    private MeetingTestData data;
    private long studyId;
    private long leaderId;
    /** 활동 중인 구성원은 스터디장 포함 5명 */
    private long m1;
    private long m2;
    private long m3;
    private long m4;
    private long outsiderId;
    /** 범위 문제 5개(이 순서), 범위 밖 같은 스터디 문제 1개, 다른 스터디 문제 1개 */
    private List<Long> q;
    private long outOfRange;
    private long otherStudyQuestion;
    private long meetingId;

    @BeforeEach
    void setUp() {
        clock.reset();
        data = new MeetingTestData(jdbcTemplate, meetingRepository, meetingQuestionRepository);
        studyId = data.insertStudy();
        leaderId = data.insertUser("하은");
        m1 = data.insertUser("지우");
        m2 = data.insertUser("민준");
        m3 = data.insertUser("서연");
        m4 = data.insertUser("도윤");
        outsiderId = data.insertUser("다른 사람");
        data.insertMember(studyId, leaderId, "LEADER");
        for (long member : List.of(m1, m2, m3, m4)) {
            data.insertMember(studyId, member, "MEMBER");
        }
        q = data.insertQuestions(studyId, 5);
        outOfRange = data.insertQuestions(studyId, 1).get(0);
        otherStudyQuestion = data.insertQuestions(data.insertStudy(), 1).get(0);

        Meeting meeting = data.saveMeeting(studyId, "12/16 모임", MEETING_DATE);
        data.saveRange(meeting, q);
        meetingId = meeting.getId();
    }

    @AfterEach
    void tearDown() {
        clock.reset();
    }

    // ---- question-stats ----

    @Test
    void questionStatsInRangeOrderCountGradedFirstAttemptsOnly() throws Exception {
        data.insertGradedFirstAttempt(leaderId, q.get(0), "O", "CONFIDENT");
        data.insertGradedFirstAttempt(m1, q.get(0), "X", "CONFIDENT");
        data.insertGradedFirstAttempt(m2, q.get(0), "O", "UNSURE");
        data.insertFirstAttempt(m3, q.get(0), false);

        questionStats(m4)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(5))
                .andExpect(jsonPath("$[0].questionId").value(q.get(0)))
                .andExpect(jsonPath("$[0].question").value("질문"))
                .andExpect(jsonPath("$[0].firstAttempts").value(3))
                .andExpect(jsonPath("$[0].oCount").value(2))
                .andExpect(jsonPath("$[0].xCount").value(1))
                .andExpect(jsonPath("$[0].correctRate").value(closeTo(0.6667, 0.0001)))
                .andExpect(jsonPath("$[0].confidentWrong").value(1))
                .andExpect(jsonPath("$[1].questionId").value(q.get(1)))
                .andExpect(jsonPath("$[1].firstAttempts").value(0))
                .andExpect(jsonPath("$[1].correctRate").value(0.0));
    }

    @Test
    void discussionReadsAreForMembersOnly() throws Exception {
        questionStats(outsiderId).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("NOT_STUDY_MEMBER"));
        candidates(outsiderId).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("NOT_STUDY_MEMBER"));
        agenda(outsiderId).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("NOT_STUDY_MEMBER"));
        mockMvc.perform(get("/api/meetings/{meetingId}/question-stats", Long.MAX_VALUE).with(login(leaderId)))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    // ---- candidates ----

    @Test
    void candidatesUseParticipantsNotAllMembersAndSortByConfidentWrongThenRate() throws Exception {
        // 참여자(채점까지 마친 사람)는 3명, 구성원은 5명
        data.insertGradedFirstAttempt(leaderId, q.get(0), "O", "CONFIDENT");
        data.insertGradedFirstAttempt(m1, q.get(0), "X", "CONFIDENT");
        data.insertGradedFirstAttempt(m2, q.get(0), "O", "UNSURE");
        // 2명 모두 O: 사유 없음. 구성원 5명 기준이면 후보가 아니지만 참여자 3명 기준이면 후보다
        data.insertGradedFirstAttempt(leaderId, q.get(1), "O", "UNSURE");
        data.insertGradedFirstAttempt(m1, q.get(1), "O", "UNSURE");
        data.insertGradedFirstAttempt(leaderId, q.get(2), "X", "CONFIDENT");
        data.insertGradedFirstAttempt(m2, q.get(2), "X", "CONFIDENT");
        // 1명만 풀어 후보가 아니다
        data.insertGradedFirstAttempt(m1, q.get(3), "X", "CONFIDENT");

        candidates(m3)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[0].questionId").value(q.get(2)))
                .andExpect(jsonPath("$[0].confidentWrong").value(2))
                .andExpect(jsonPath("$[0].reasons", contains("CONFIDENT_WRONG", "LOW_CORRECT_RATE")))
                .andExpect(jsonPath("$[1].questionId").value(q.get(0)))
                .andExpect(jsonPath("$[1].reasons", contains("CONFIDENT_WRONG", "SPLIT")))
                .andExpect(jsonPath("$[1].oCount").value(2))
                .andExpect(jsonPath("$[2].questionId").value(q.get(1)))
                .andExpect(jsonPath("$[2].reasons").isEmpty());
    }

    // ---- agenda ----

    @Test
    void confirmAgendaSavesSnapshotAndRespondsInRangeOrder() throws Exception {
        data.insertGradedFirstAttempt(leaderId, q.get(2), "X", "CONFIDENT");
        data.insertGradedFirstAttempt(m1, q.get(2), "O", "UNSURE");

        confirmAgenda(leaderId, q.get(2), q.get(0))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].questionId").value(q.get(0)))
                .andExpect(jsonPath("$[0].snapshot.firstAttempts").value(0))
                .andExpect(jsonPath("$[0].snapshot.reasons").isEmpty())
                .andExpect(jsonPath("$[1].questionId").value(q.get(2)))
                .andExpect(jsonPath("$[1].snapshot.firstAttempts").value(2))
                .andExpect(jsonPath("$[1].snapshot.correctRate").value(0.5))
                .andExpect(jsonPath("$[1].snapshot.confidentWrong").value(1))
                .andExpect(jsonPath("$[1].snapshot.reasons", contains("CONFIDENT_WRONG", "SPLIT")))
                .andExpect(jsonPath("$[1].result").value(nullValue()));

        agenda(m1).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    void confirmAgendaRejectsInvalidQuestions() throws Exception {
        confirmAgenda(m1, q.get(0)).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("NOT_STUDY_LEADER"));
        confirmAgenda(leaderId).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        confirmAgenda(leaderId, q.get(0), q.get(0)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        confirmAgenda(leaderId, q.get(0), otherStudyQuestion).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
        confirmAgenda(leaderId, q.get(0), Long.MAX_VALUE).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
        confirmAgenda(leaderId, q.get(0), outOfRange).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("QUESTION_NOT_IN_RANGE"))
                .andExpect(jsonPath("$.details[0].questionId").value(outOfRange));
    }

    @Test
    void reconfirmKeepsSnapshotAndResultOfRemainingAndDropsRemoved() throws Exception {
        data.insertGradedFirstAttempt(leaderId, q.get(0), "X", "CONFIDENT");
        confirmAgenda(leaderId, q.get(0)).andExpect(status().isOk());
        saveResult(leaderId, q.get(0), "결론", null).andExpect(status().isOk());
        // 확정 뒤 풀이가 늘어도 남는 안건의 스냅샷은 그대로다
        data.insertGradedFirstAttempt(m1, q.get(0), "O", "UNSURE");
        data.insertGradedFirstAttempt(m1, q.get(1), "O", "UNSURE");

        confirmAgenda(leaderId, q.get(1), q.get(0))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].questionId").value(q.get(0)))
                .andExpect(jsonPath("$[0].snapshot.firstAttempts").value(1))
                .andExpect(jsonPath("$[0].result.conclusion").value("결론"))
                .andExpect(jsonPath("$[1].questionId").value(q.get(1)))
                .andExpect(jsonPath("$[1].snapshot.firstAttempts").value(1));

        confirmAgenda(leaderId, q.get(1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].questionId").value(q.get(1)));
    }

    @Test
    void reconfirmRefreshesSnapshotOfRemainingAgendaWithoutResult() throws Exception {
        // 학습 전에 확정하면 통계가 0이다
        confirmAgenda(leaderId, q.get(0))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].snapshot.firstAttempts").value(0));
        data.insertGradedFirstAttempt(leaderId, q.get(0), "X", "CONFIDENT");
        data.insertGradedFirstAttempt(m1, q.get(0), "O", "UNSURE");

        confirmAgenda(leaderId, q.get(0))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].snapshot.firstAttempts").value(2))
                .andExpect(jsonPath("$[0].snapshot.correctRate").value(0.5))
                .andExpect(jsonPath("$[0].snapshot.confidentWrong").value(1))
                .andExpect(jsonPath("$[0].snapshot.reasons", contains("CONFIDENT_WRONG", "SPLIT")))
                .andExpect(jsonPath("$[0].result").value(nullValue()));
    }

    @Test
    void agendaWithChangedCriterionCannotBeRemovedUntilReverted() throws Exception {
        confirmAgenda(leaderId, q.get(0), q.get(1)).andExpect(status().isOk());
        saveResult(leaderId, q.get(0), "결론", "새 기준").andExpect(status().isOk());

        confirmAgenda(leaderId, q.get(1)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("CRITERION_CHANGED_IN_AGENDA"))
                .andExpect(jsonPath("$.details[0].questionId").value(q.get(0)));

        saveResult(leaderId, q.get(0), "되돌림", null).andExpect(status().isOk());
        confirmAgenda(leaderId, q.get(1)).andExpect(status().isOk());
        assertThat(criterionOf(q.get(0))).isEqualTo("기준");
    }

    // ---- 범위 변경과 안건 ----

    @Test
    void rangeChangeDropsAgendaOfLeavingQuestionsAndKeepsTheRest() throws Exception {
        confirmAgenda(leaderId, q.get(0), q.get(1)).andExpect(status().isOk());
        saveResult(leaderId, q.get(1), "결론", null).andExpect(status().isOk());

        changeRange(q.get(1), q.get(2)).andExpect(status().isOk());

        agenda(m1)
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].questionId").value(q.get(1)))
                .andExpect(jsonPath("$[0].result.conclusion").value("결론"));
    }

    /** 거절된 범위 변경은 이 테스트 트랜잭션에서 범위 줄 삭제가 되돌려지지 않으므로, 범위가 그대로인지는 {@code DiscussionConcurrencyTest}가 봅니다. */
    @Test
    void rangeChangeCannotDropAgendaWithChangedCriterion() throws Exception {
        confirmAgenda(leaderId, q.get(0)).andExpect(status().isOk());
        saveResult(leaderId, q.get(0), "결론", "새 기준").andExpect(status().isOk());

        changeRange(q.get(1)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("CRITERION_CHANGED_IN_AGENDA"))
                .andExpect(jsonPath("$.details[0].questionId").value(q.get(0)));
        assertThat(criterionHistory(q.get(0))).containsExactly("기준", "새 기준");
    }

    @Test
    void rangeChangeDropsAgendaOnceCriterionIsReverted() throws Exception {
        confirmAgenda(leaderId, q.get(0)).andExpect(status().isOk());
        saveResult(leaderId, q.get(0), "결론", "새 기준").andExpect(status().isOk());
        saveResult(leaderId, q.get(0), "되돌림", null).andExpect(status().isOk());

        changeRange(q.get(1)).andExpect(status().isOk());

        agenda(m1).andExpect(jsonPath("$.length()").value(0));
    }

    // ---- result ----

    @Test
    void saveResultChangesCriterionRightAwayAndKeepsFirstCriterionAsBefore() throws Exception {
        confirmAgenda(leaderId, q.get(0)).andExpect(status().isOk());

        saveResult(leaderId, q.get(0), "결론 1", "새 기준")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.questionId").value(q.get(0)))
                .andExpect(jsonPath("$.conclusion").value("결론 1"))
                .andExpect(jsonPath("$.criterionChanged").value(true))
                .andExpect(jsonPath("$.criterion").value("새 기준"));
        assertThat(criterionOf(q.get(0))).isEqualTo("새 기준");

        saveResult(leaderId, q.get(0), "결론 2", "더 새 기준").andExpect(status().isOk());
        assertThat(criterionHistory(q.get(0))).containsExactly("기준", "더 새 기준");
        agenda(m1)
                .andExpect(jsonPath("$[0].result.conclusion").value("결론 2"))
                .andExpect(jsonPath("$[0].result.criterionChanged").value(true))
                .andExpect(jsonPath("$[0].result.criterion").doesNotExist());

        // newCriterion 없이 다시 저장하면 처음 기준으로 되돌린다
        saveResult(leaderId, q.get(0), "결론 3", null)
                .andExpect(jsonPath("$.criterionChanged").value(false))
                .andExpect(jsonPath("$.criterion").value("기준"));
        assertThat(criterionOf(q.get(0))).isEqualTo("기준");
        assertThat(criterionHistory(q.get(0))).containsExactly(null, null);
    }

    @Test
    void saveResultWithSameCriterionDoesNotChangeIt() throws Exception {
        confirmAgenda(leaderId, q.get(0)).andExpect(status().isOk());

        saveResult(leaderId, q.get(0), "결론", "기준")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.criterionChanged").value(false))
                .andExpect(jsonPath("$.criterion").value("기준"));
        assertThat(criterionHistory(q.get(0))).containsExactly(null, null);
    }

    @Test
    void saveResultRejectsInvalidRequests() throws Exception {
        confirmAgenda(leaderId, q.get(0)).andExpect(status().isOk());

        saveResult(m1, q.get(0), "결론", null).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("NOT_STUDY_LEADER"));
        saveResult(leaderId, q.get(1), "결론", null).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("QUESTION_NOT_IN_AGENDA"));
        saveResult(leaderId, otherStudyQuestion, "결론", null).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
        saveResult(leaderId, q.get(0), " ", null).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        saveResult(leaderId, q.get(0), "결론", " ").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    // ---- complete ----

    @Test
    void completeOnlyFromMeetingDateWithAgendaAndAllResults() throws Exception {
        complete(m1).andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("NOT_STUDY_LEADER"));
        complete(leaderId).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MEETING_DATE_NOT_REACHED"));

        clock.setToday(MEETING_DATE);
        complete(leaderId).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("AGENDA_EMPTY"));

        confirmAgenda(leaderId, q.get(0), q.get(1)).andExpect(status().isOk());
        saveResult(leaderId, q.get(0), "결론", null).andExpect(status().isOk());
        complete(leaderId).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("AGENDA_RESULT_MISSING"))
                .andExpect(jsonPath("$.details.length()").value(1))
                .andExpect(jsonPath("$.details[0].questionId").value(q.get(1)));
    }

    @Test
    void completePullsReviewForwardForAgendaQuestionsAndReportsZeroToo() throws Exception {
        confirmAgenda(leaderId, q.get(0), q.get(1)).andExpect(status().isOk());
        saveResult(leaderId, q.get(0), "결론", null).andExpect(status().isOk());
        saveResult(leaderId, q.get(1), "결론", null).andExpect(status().isOk());
        data.insertReviewState(leaderId, q.get(0), LocalDate.of(2026, 12, 30));
        data.insertReviewState(m1, q.get(0), LocalDate.of(2026, 12, 17));
        data.insertReviewState(m2, q.get(2), LocalDate.of(2026, 12, 30));
        clock.setToday(MEETING_DATE);

        complete(leaderId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.meetingId").value(meetingId))
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.completedAt").value("2026-12-16T10:00:00+09:00"))
                .andExpect(jsonPath("$.rescheduled.length()").value(2))
                .andExpect(jsonPath("$.rescheduled[0].questionId").value(q.get(0)))
                .andExpect(jsonPath("$.rescheduled[0].affectedMembers").value(1))
                .andExpect(jsonPath("$.rescheduled[1].questionId").value(q.get(1)))
                .andExpect(jsonPath("$.rescheduled[1].affectedMembers").value(0));

        assertThat(nextReviewDate(leaderId, q.get(0))).isEqualTo(LocalDate.of(2026, 12, 19));
        assertThat(nextReviewDate(m1, q.get(0))).isEqualTo(LocalDate.of(2026, 12, 17));
        assertThat(nextReviewDate(m2, q.get(2))).isEqualTo(LocalDate.of(2026, 12, 30));
        assertThat(meetingRepository.findById(meetingId).orElseThrow().isInProgress()).isFalse();
    }

    @Test
    void completedMeetingCanBeReadButNotChanged() throws Exception {
        Meeting done = data.saveCompletedMeeting(studyId, "지난 모임", LocalDateTime.of(2026, 12, 10, 21, 0));
        List<Long> doneRange = data.insertQuestions(studyId, 1);
        data.saveRange(done, doneRange);
        long doneId = done.getId();

        mockMvc.perform(get("/api/meetings/{meetingId}/question-stats", doneId).with(login(m1)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1));
        mockMvc.perform(get("/api/meetings/{meetingId}/candidates", doneId).with(login(m1)))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/meetings/{meetingId}/agenda", doneId).with(login(m1)))
                .andExpect(status().isOk());

        mockMvc.perform(put("/api/meetings/{meetingId}/agenda", doneId).with(login(leaderId))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"questionIds\":" + doneRange + "}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("MEETING_COMPLETED"));
        mockMvc.perform(put("/api/meetings/{meetingId}/agenda/{questionId}/result", doneId, doneRange.get(0))
                        .with(login(leaderId)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"conclusion\":\"결론\"}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("MEETING_COMPLETED"));
        mockMvc.perform(post("/api/meetings/{meetingId}/complete", doneId).with(login(leaderId)))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("MEETING_COMPLETED"));
    }

    private ResultActions questionStats(long userId) throws Exception {
        return mockMvc.perform(get("/api/meetings/{meetingId}/question-stats", meetingId).with(login(userId)));
    }

    private ResultActions candidates(long userId) throws Exception {
        return mockMvc.perform(get("/api/meetings/{meetingId}/candidates", meetingId).with(login(userId)));
    }

    private ResultActions agenda(long userId) throws Exception {
        return mockMvc.perform(get("/api/meetings/{meetingId}/agenda", meetingId).with(login(userId)));
    }

    private ResultActions confirmAgenda(long userId, Long... questionIds) throws Exception {
        return mockMvc.perform(put("/api/meetings/{meetingId}/agenda", meetingId).with(login(userId))
                .contentType(MediaType.APPLICATION_JSON).content("{\"questionIds\":" + List.of(questionIds) + "}"));
    }

    private ResultActions saveResult(long userId, long questionId, String conclusion, String newCriterion)
            throws Exception {
        String body = "{\"conclusion\":\"" + conclusion + "\""
                + (newCriterion == null ? "" : ",\"newCriterion\":\"" + newCriterion + "\"") + "}";
        return mockMvc.perform(put("/api/meetings/{meetingId}/agenda/{questionId}/result", meetingId, questionId)
                .with(login(userId)).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private ResultActions changeRange(Long... questionIds) throws Exception {
        return mockMvc.perform(patch("/api/meetings/{meetingId}", meetingId).with(login(leaderId))
                .contentType(MediaType.APPLICATION_JSON).content("{\"questionIds\":" + List.of(questionIds) + "}"));
    }

    private ResultActions complete(long userId) throws Exception {
        return mockMvc.perform(post("/api/meetings/{meetingId}/complete", meetingId).with(login(userId)));
    }

    /** JDBC로 읽기 전에 요청이 바꾼 Entity를 DB에 내보냅니다. 테스트 트랜잭션이 커밋하지 않기 때문입니다. */
    private String criterionOf(long questionId) {
        entityManager.flush();
        return data.criterionOf(questionId);
    }

    private LocalDate nextReviewDate(long userId, long questionId) {
        entityManager.flush();
        return data.nextReviewDate(userId, questionId);
    }

    /** 안건의 [criterion_before, criterion_after] */
    private List<String> criterionHistory(long questionId) {
        entityManager.flush();
        return jdbcTemplate.queryForObject("SELECT criterion_before, criterion_after FROM agenda_item "
                        + "WHERE meeting_id = ? AND question_id = ?",
                (rs, i) -> java.util.Arrays.asList(rs.getString(1), rs.getString(2)), meetingId, questionId);
    }

    private static RequestPostProcessor login(long userId) {
        return authentication(UsernamePasswordAuthenticationToken.authenticated(userId, null, List.of()));
    }
}
