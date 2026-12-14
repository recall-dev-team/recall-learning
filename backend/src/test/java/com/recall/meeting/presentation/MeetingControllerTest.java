package com.recall.meeting.presentation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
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
import java.util.stream.Collectors;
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
import org.springframework.transaction.annotation.Transactional;

/**
 * 모임 API의 권한, 규칙 위반 코드, 응답 모양, 사용 표시를 실제 MySQL과 다른 도메인의 실제 계약으로 확인합니다.
 * 오늘은 {@link MeetingTestClock}의 2026-12-13입니다. 테스트마다 롤백되며, 동시 요청은 {@code MeetingConcurrencyTest}가 봅니다.
 */
@Import({TestcontainersConfiguration.class, MeetingControllerTest.TestClockConfig.class})
@SpringBootTest
@AutoConfigureMockMvc
// 이 클래스만 쓰는 컨텍스트라 끝나면 닫아 MySQL 컨테이너를 내린다. 캐시에 남으면 컨테이너가 쌓여 메모리가 적은 Docker에서
// 뒤에 도는 테스트의 연결이 끊긴다
@DirtiesContext
@Transactional
class MeetingControllerTest {

    private static final LocalDate TODAY = MeetingTestClock.TODAY;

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
    private long memberId;
    private long outsiderId;
    /** 문제집 A의 문제 3개, 문제집 B의 문제 2개 */
    private List<Long> setA;
    private List<Long> setB;

    @BeforeEach
    void setUp() {
        clock.reset();
        data = new MeetingTestData(jdbcTemplate, meetingRepository, meetingQuestionRepository);
        studyId = data.insertStudy();
        leaderId = data.insertUser("하은");
        memberId = data.insertUser("지우");
        outsiderId = data.insertUser("다른 사람");
        data.insertMember(studyId, leaderId, "LEADER");
        data.insertMember(studyId, memberId, "MEMBER");
        setA = data.insertQuestions(studyId, 3);
        setB = data.insertQuestions(studyId, 2);
    }

    @AfterEach
    void tearDown() {
        clock.reset();
    }

    // ---- POST /api/studies/{studyId}/meetings ----

    @Test
    void createReturns201WithProblemSetsInRangeOrderAndMarksInUse() throws Exception {
        List<Long> ids = List.of(setB.get(1), setA.get(0), setA.get(2));

        create(leaderId, "12/16 운영체제 모임", "2026-12-16", ids)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.title").value("12/16 운영체제 모임"))
                .andExpect(jsonPath("$.meetingDate").value("2026-12-16"))
                .andExpect(jsonPath("$.status").value("IN_PROGRESS"))
                .andExpect(jsonPath("$.problemSets.length()").value(2))
                .andExpect(jsonPath("$.problemSets[0].id").value(setIdOf(setB)))
                .andExpect(jsonPath("$.problemSets[0].questionCount").value(1))
                .andExpect(jsonPath("$.problemSets[1].id").value(setIdOf(setA)))
                .andExpect(jsonPath("$.problemSets[1].questionCount").value(2))
                .andExpect(jsonPath("$.totalQuestions").value(3));

        Meeting meeting = meetingRepository.findInProgressByStudyId(studyId).orElseThrow();
        assertThat(meetingQuestionRepository.findQuestionIdsByMeetingId(meeting.getId())).containsExactlyElementsOf(ids);
        assertThat(inUse(setIdOf(setA))).isTrue();
        assertThat(inUse(setIdOf(setB))).isTrue();
    }

    @Test
    void createIsLeaderOnly() throws Exception {
        create(memberId, "모임", "2026-12-16", setA).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("NOT_STUDY_LEADER"));
        create(outsiderId, "모임", "2026-12-16", setA).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("NOT_STUDY_LEADER"));
        assertThat(meetingRepository.findInProgressByStudyId(studyId)).isEmpty();
        assertThat(inUse(setIdOf(setA))).isFalse();
    }

    @Test
    void createWhileMeetingInProgressIsActiveMeetingExists() throws Exception {
        create(leaderId, "첫 모임", "2026-12-16", List.of(setA.get(0))).andExpect(status().isCreated());

        create(leaderId, "둘째 모임", "2026-12-17", List.of(setA.get(1)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("ACTIVE_MEETING_EXISTS"));
    }

    @Test
    void createRejectsEmptyTooManyAndDuplicateQuestionIds() throws Exception {
        create(leaderId, "모임", "2026-12-16", List.of()).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        List<Long> tooMany = java.util.stream.LongStream.rangeClosed(1, 201).boxed().toList();
        create(leaderId, "모임", "2026-12-16", tooMany).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        create(leaderId, "모임", "2026-12-16", List.of(setA.get(0), setA.get(0))).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.details[0].field").value("questionIds"));
    }

    @Test
    void createWithQuestionOfOtherStudyOrUnknownIsNotFound() throws Exception {
        long otherStudy = data.insertStudy();
        List<Long> otherQuestions = data.insertQuestions(otherStudy, 1);

        create(leaderId, "모임", "2026-12-16", List.of(setA.get(0), otherQuestions.get(0)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
        create(leaderId, "모임", "2026-12-16", List.of(setA.get(0), Long.MAX_VALUE))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    @Test
    void createWithQuestionInPreviousRangeIsQuestionAlreadyInRangeWithIds() throws Exception {
        Meeting previous = data.saveCompletedMeeting(studyId, "지난 모임", LocalDateTime.of(2026, 12, 9, 21, 0));
        data.saveRange(previous, List.of(setA.get(0), setA.get(1)));

        create(leaderId, "모임", "2026-12-16", List.of(setA.get(2), setA.get(1), setA.get(0)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("QUESTION_ALREADY_IN_RANGE"))
                .andExpect(jsonPath("$.details.length()").value(2))
                .andExpect(jsonPath("$.details[0].questionId").value(setA.get(1)))
                .andExpect(jsonPath("$.details[1].questionId").value(setA.get(0)));
    }

    @Test
    void createAllowsTodayAndRejectsYesterday() throws Exception {
        create(leaderId, "모임", TODAY.minusDays(1).toString(), setA)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.details[0].field").value("meetingDate"));

        create(leaderId, "모임", TODAY.toString(), setA).andExpect(status().isCreated());
    }

    @Test
    void createRejectsBlankTitle() throws Exception {
        create(leaderId, " ", "2026-12-16", setA).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    // ---- GET range-options ----

    @Test
    void rangeOptionsListsQuestionsNotInAnyRangeInSetOrder() throws Exception {
        Meeting previous = data.saveCompletedMeeting(studyId, "지난 모임", LocalDateTime.of(2026, 12, 9, 21, 0));
        data.saveRange(previous, List.of(setA.get(0)));
        create(leaderId, "모임", "2026-12-16", List.of(setB.get(0))).andExpect(status().isCreated());

        rangeOptions(memberId, setIdOf(setA) + "," + setIdOf(setB))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].problemSetId").value(setIdOf(setA)))
                .andExpect(jsonPath("$[0].title").value("문제집"))
                .andExpect(jsonPath("$[0].questionCount").value(3))
                .andExpect(jsonPath("$[0].remainingQuestionIds").value(ids(setA.get(1), setA.get(2))))
                .andExpect(jsonPath("$[1].problemSetId").value(setIdOf(setB)))
                .andExpect(jsonPath("$[1].remainingQuestionIds").value(ids(setB.get(1))));
    }

    @Test
    void rangeOptionsIsMemberOnlyAndHidesOtherStudySets() throws Exception {
        long otherStudy = data.insertStudy();
        long otherSet = data.problemSetIdOf(data.insertQuestions(otherStudy, 1).get(0));

        rangeOptions(outsiderId, String.valueOf(setIdOf(setA))).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("NOT_STUDY_MEMBER"));
        rangeOptions(memberId, String.valueOf(otherSet)).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    // ---- GET current ----

    @Test
    void currentReturnsSameShapeAsCreateOrJsonNull() throws Exception {
        current(memberId).andExpect(status().isOk()).andExpect(content().string("null"));

        create(leaderId, "모임", "2026-12-16", setA).andExpect(status().isCreated());

        current(memberId).andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("모임"))
                .andExpect(jsonPath("$.status").value("IN_PROGRESS"))
                .andExpect(jsonPath("$.problemSets[0].questionCount").value(3))
                .andExpect(jsonPath("$.totalQuestions").value(3));
        current(outsiderId).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("NOT_STUDY_MEMBER"));
    }

    // ---- PATCH /api/meetings/{meetingId} ----

    @Test
    void updateIsLeaderOnlyAndUnknownMeetingIsNotFound() throws Exception {
        long meetingId = createMeeting(setA);

        update(memberId, meetingId, "{\"title\":\"바꾼 제목\"}").andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("NOT_STUDY_LEADER"));
        update(leaderId, Long.MAX_VALUE, "{\"title\":\"바꾼 제목\"}").andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    @Test
    void updateCompletedMeetingIsMeetingCompleted() throws Exception {
        Meeting completed = data.saveCompletedMeeting(studyId, "지난 모임", LocalDateTime.of(2026, 12, 9, 21, 0));

        update(leaderId, completed.getId(), "{\"title\":\"바꾼 제목\"}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MEETING_COMPLETED"));
    }

    // 거절된 범위 변경은 범위 줄을 지운 뒤 롤백되므로, 테스트 트랜잭션 안에서는 한 테스트에 하나만 보낸다.
    // 거절 뒤 범위가 그대로인지는 MeetingConcurrencyTest에서 실제 트랜잭션으로 확인한다.

    @Test
    void rangeChangeAfterLearningStartedIsLearningStarted() throws Exception {
        long meetingId = createMeeting(List.of(setA.get(0), setA.get(1)));
        data.insertFirstAttempt(memberId, setA.get(1), false);

        update(leaderId, meetingId, rangeJson(setA.get(0), setA.get(1), setA.get(2)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("LEARNING_STARTED"));
    }

    @Test
    void reorderingRangeAfterLearningStartedIsLearningStarted() throws Exception {
        long meetingId = createMeeting(List.of(setA.get(0), setA.get(1)));
        data.insertFirstAttempt(memberId, setA.get(1), false);

        // 순서만 바꿔도 변경이다
        update(leaderId, meetingId, rangeJson(setA.get(1), setA.get(0)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("LEARNING_STARTED"));
    }

    @Test
    void sameRangeWithTitleAndDatePassesAfterLearningStarted() throws Exception {
        long meetingId = createMeeting(List.of(setA.get(0), setA.get(1)));
        data.insertFirstAttempt(memberId, setA.get(1), false);

        // 지금 범위와 순서까지 같으면 바꾸지 않은 것으로 본다. 제목과 날짜는 학습 시작 뒤에도 바뀐다
        update(leaderId, meetingId, "{\"title\":\"연기한 모임\",\"meetingDate\":\"2026-12-18\",\"questionIds\":["
                + setA.get(0) + "," + setA.get(1) + "]}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("연기한 모임"))
                .andExpect(jsonPath("$.meetingDate").value("2026-12-18"))
                .andExpect(jsonPath("$.totalQuestions").value(2));
    }

    @Test
    void updateDateRejectsPastButResendingStoredPastDatePasses() throws Exception {
        Meeting meeting = data.saveMeeting(studyId, "지난 날짜 모임", TODAY.minusDays(2));

        update(leaderId, meeting.getId(), "{\"meetingDate\":\"" + TODAY.minusDays(1) + "\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.details[0].field").value("meetingDate"));
        update(leaderId, meeting.getId(), "{\"title\":\"제목만 바꿈\",\"meetingDate\":\"" + TODAY.minusDays(2) + "\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("제목만 바꿈"));
        update(leaderId, meeting.getId(), "{\"meetingDate\":\"" + TODAY + "\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.meetingDate").value(TODAY.toString()));
    }

    @Test
    void updateRejectsBlankTitleAndEmptyQuestionIds() throws Exception {
        long meetingId = createMeeting(setA);

        update(leaderId, meetingId, "{\"title\":\"  \"}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        update(leaderId, meetingId, "{\"questionIds\":[]}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    @Test
    void rangeChangeKeepsOrderAndUpdatesInUseByRemainingRanges() throws Exception {
        // 문제집 A는 지난 모임 범위에도 문제가 남아 있고, 문제집 B는 이번 범위에만 쓰였다
        List<Long> setC = data.insertQuestions(studyId, 2);
        Meeting previous = data.saveCompletedMeeting(studyId, "지난 모임", LocalDateTime.of(2026, 12, 9, 21, 0));
        data.saveRange(previous, List.of(setA.get(0)));
        long meetingId = createMeeting(List.of(setA.get(1), setB.get(0)));

        update(leaderId, meetingId, rangeJson(setC.get(1), setC.get(0)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.problemSets.length()").value(1))
                .andExpect(jsonPath("$.problemSets[0].id").value(setIdOf(setC)))
                .andExpect(jsonPath("$.totalQuestions").value(2));

        assertThat(meetingQuestionRepository.findQuestionIdsByMeetingId(meetingId))
                .containsExactly(setC.get(1), setC.get(0));
        assertThat(inUse(setIdOf(setA))).as("지난 범위에 문제가 남은 문제집").isTrue();
        assertThat(inUse(setIdOf(setB))).as("어느 범위에도 남지 않은 문제집").isFalse();
        assertThat(inUse(setIdOf(setC))).as("새로 든 문제집").isTrue();
        // 뺀 문제는 다시 고를 수 있다
        rangeOptions(leaderId, String.valueOf(setIdOf(setB)))
                .andExpect(jsonPath("$[0].remainingQuestionIds").value(ids(setB.get(0), setB.get(1))));
    }

    @Test
    void rangeChangeKeepsInUseWhenSetStillInNewRange() throws Exception {
        long meetingId = createMeeting(List.of(setA.get(0), setA.get(1)));

        update(leaderId, meetingId, rangeJson(setA.get(2))).andExpect(status().isOk());

        assertThat(inUse(setIdOf(setA))).isTrue();
    }

    @Test
    void rangeChangeToQuestionInPreviousRangeIsQuestionAlreadyInRange() throws Exception {
        Meeting previous = data.saveCompletedMeeting(studyId, "지난 모임", LocalDateTime.of(2026, 12, 9, 21, 0));
        data.saveRange(previous, List.of(setA.get(0)));
        long meetingId = createMeeting(List.of(setA.get(1)));

        update(leaderId, meetingId, rangeJson(setA.get(1), setA.get(0)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("QUESTION_ALREADY_IN_RANGE"))
                .andExpect(jsonPath("$.details[0].questionId").value(setA.get(0)));
    }

    // ---- GET /api/meetings/{meetingId}/progress ----

    @Test
    void progressShowsDaysLeftAndGradedFirstAttemptsPerActiveMember() throws Exception {
        long meetingId = createMeeting(List.of(setA.get(0), setA.get(1), setA.get(2), setB.get(0)));
        data.insertFirstAttempt(memberId, setA.get(0), true);
        data.insertFirstAttempt(memberId, setA.get(1), true);
        data.insertFirstAttempt(memberId, setA.get(2), false);
        data.insertFirstAttempt(leaderId, setA.get(0), true);

        progress(memberId, meetingId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.meetingId").value(meetingId))
                .andExpect(jsonPath("$.meetingDate").value("2026-12-16"))
                .andExpect(jsonPath("$.daysLeft").value(3))
                .andExpect(jsonPath("$.totalQuestions").value(4))
                .andExpect(jsonPath("$.me.completed").value(2))
                .andExpect(jsonPath("$.me.remainingNew").value(2))
                .andExpect(jsonPath("$.members.length()").value(2))
                .andExpect(jsonPath("$.members[0].nickname").value("하은"))
                .andExpect(jsonPath("$.members[0].completed").value(1))
                .andExpect(jsonPath("$.members[0].rate").value(0.25))
                .andExpect(jsonPath("$.members[1].nickname").value("지우"))
                .andExpect(jsonPath("$.members[1].completed").value(2))
                .andExpect(jsonPath("$.members[1].rate").value(0.5));
    }

    @Test
    void progressDaysLeftFollowsClockAndCountsMeetingDayAsZero() throws Exception {
        long meetingId = createMeeting(setA);

        clock.setToday(LocalDate.of(2026, 12, 16));
        progress(memberId, meetingId).andExpect(jsonPath("$.daysLeft").value(0));
        clock.setToday(LocalDate.of(2026, 12, 17));
        progress(memberId, meetingId).andExpect(jsonPath("$.daysLeft").value(-1));
    }

    @Test
    void progressIsMemberOnly() throws Exception {
        long meetingId = createMeeting(setA);

        progress(outsiderId, meetingId).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("NOT_STUDY_MEMBER"));
        progress(memberId, Long.MAX_VALUE).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    // ---- helpers ----

    private long createMeeting(List<Long> questionIds) throws Exception {
        String body = create(leaderId, "모임", "2026-12-16", questionIds)
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.id")).longValue();
    }

    private ResultActions create(long userId, String title, String meetingDate, List<Long> questionIds)
            throws Exception {
        String body = "{\"title\":\"" + title + "\",\"meetingDate\":\"" + meetingDate + "\",\"questionIds\":"
                + questionIds + "}";
        return mockMvc.perform(post("/api/studies/{studyId}/meetings", studyId).with(login(userId))
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private ResultActions update(long userId, long meetingId, String body) throws Exception {
        return mockMvc.perform(patch("/api/meetings/{meetingId}", meetingId).with(login(userId))
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private ResultActions rangeOptions(long userId, String problemSetIds) throws Exception {
        return mockMvc.perform(get("/api/studies/{studyId}/meetings/range-options", studyId)
                .param("problemSetIds", problemSetIds).with(login(userId)));
    }

    private ResultActions current(long userId) throws Exception {
        return mockMvc.perform(get("/api/studies/{studyId}/meetings/current", studyId).with(login(userId)));
    }

    private ResultActions progress(long userId, long meetingId) throws Exception {
        return mockMvc.perform(get("/api/meetings/{meetingId}/progress", meetingId).with(login(userId)));
    }

    private static String rangeJson(Long... questionIds) {
        return "{\"questionIds\":" + List.of(questionIds) + "}";
    }

    /** JSON 배열과 비교하려고 int 목록으로 바꿉니다(jsonPath는 작은 숫자를 Integer로 읽음). */
    private static List<Integer> ids(Long... questionIds) {
        return java.util.Arrays.stream(questionIds).map(Long::intValue).collect(Collectors.toList());
    }

    /** 테스트 트랜잭션은 커밋하지 않으므로, JDBC로 읽기 전에 문제집 변경을 DB에 보냅니다. */
    private boolean inUse(long problemSetId) {
        entityManager.flush();
        return data.inUse(problemSetId);
    }

    private long setIdOf(List<Long> questionIds) {
        return data.problemSetIdOf(questionIds.get(0));
    }

    private static org.springframework.test.web.servlet.request.RequestPostProcessor login(long userId) {
        return authentication(UsernamePasswordAuthenticationToken.authenticated(userId, null, List.of()));
    }
}
