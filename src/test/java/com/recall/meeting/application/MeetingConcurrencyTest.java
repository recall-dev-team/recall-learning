package com.recall.meeting.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import com.recall.TestcontainersConfiguration;
import com.recall.global.error.BusinessException;
import com.recall.meeting.MeetingTestClock;
import com.recall.meeting.application.dto.CreateMeetingRequest;
import com.recall.meeting.application.dto.UpdateMeetingRequest;
import com.recall.meeting.domain.Meeting;
import com.recall.meeting.domain.MeetingQuestionRepository;
import com.recall.meeting.domain.MeetingRepository;
import com.recall.meeting.infrastructure.MeetingTestData;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;

/**
 * 동시 요청을 실제 스레드 2개와 별도 트랜잭션으로 확인합니다. 테스트 트랜잭션 없이 커밋하고, 만든 데이터는 지웁니다.
 *
 * <p>겹침 보장: {@link MeetingTestClock#armGate}로 두 스레드가 날짜 확인(서비스가 처음 시각을 읽는 곳)에서 서로를 기다립니다.
 * 날짜 확인은 모임을 읽은 뒤, 쓰기 전에 있으므로 어느 쪽도 상대의 커밋을 보지 못한 채 쓰기를 시작합니다.
 */
@Import({TestcontainersConfiguration.class, MeetingConcurrencyTest.TestClockConfig.class})
@SpringBootTest
// 이 클래스만 쓰는 컨텍스트라 끝나면 닫아 MySQL 컨테이너를 내린다. 캐시에 남으면 컨테이너가 쌓여 메모리가 적은 Docker에서
// 뒤에 도는 테스트의 연결이 끊긴다
@DirtiesContext
class MeetingConcurrencyTest {

    private static final long TIMEOUT_SECONDS = 40;

    @TestConfiguration(proxyBeanMethods = false)
    static class TestClockConfig {
        @Bean
        @Primary
        MeetingTestClock meetingTestClock() {
            return new MeetingTestClock();
        }
    }

    @Autowired
    private MeetingService meetingService;
    @Autowired
    private MeetingRepository meetingRepository;
    @Autowired
    private MeetingQuestionRepository meetingQuestionRepository;
    @Autowired
    private JdbcTemplate jdbcTemplate;
    @Autowired
    private MeetingTestClock clock;

    private MeetingTestData data;
    private long studyId;
    private long leaderId;
    private List<Long> setA;
    private List<Long> setB;
    private List<Long> setC;

    private record Outcome(Object value, Throwable error) {
        boolean succeeded() {
            return error == null;
        }
    }

    @BeforeEach
    void setUp() {
        clock.reset();
        data = new MeetingTestData(jdbcTemplate, meetingRepository, meetingQuestionRepository);
        studyId = data.insertStudy();
        leaderId = data.insertUser("하은");
        data.insertMember(studyId, leaderId, "LEADER");
        setA = data.insertQuestions(studyId, 2);
        setB = data.insertQuestions(studyId, 2);
        setC = data.insertQuestions(studyId, 2);
    }

    @AfterEach
    void tearDown() {
        clock.reset();
        data.cleanUp();
    }

    @Test
    void concurrentCreatesInSameStudyLeaveOneMeetingAndRejectOtherWithActiveMeetingExists() throws Exception {
        clock.armGate(2);

        List<Outcome> outcomes = runTwice(List.of(
                () -> meetingService.create(leaderId, studyId,
                        new CreateMeetingRequest("모임 1", LocalDate.of(2026, 12, 16), List.of(setA.get(0)))),
                () -> meetingService.create(leaderId, studyId,
                        new CreateMeetingRequest("모임 2", LocalDate.of(2026, 12, 16), List.of(setB.get(0))))));

        assertThat(outcomes).filteredOn(Outcome::succeeded).hasSize(1);
        assertErrorCode(loser(outcomes), "ACTIVE_MEETING_EXISTS");
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM meeting WHERE study_id = ?", Integer.class,
                studyId)).isEqualTo(1);
        // 진 쪽의 사용 표시도 함께 취소된다
        assertThat(data.inUse(setIdOf(setA)) ^ data.inUse(setIdOf(setB))).isTrue();
    }

    @Test
    void concurrentRangeChangesOfSameMeetingLetOneSucceedAndKeepInUseMatchingFinalRange() throws Exception {
        Meeting meeting = createMeeting(List.of(setA.get(0)));
        clock.armGate(2);

        // 날짜를 함께 바꿔 두 요청이 날짜 확인에서 만나게 한다
        List<Outcome> outcomes = runTwice(List.of(
                () -> meetingService.update(leaderId, meeting.getId(),
                        new UpdateMeetingRequest(null, LocalDate.of(2026, 12, 17), List.of(setB.get(0)))),
                () -> meetingService.update(leaderId, meeting.getId(),
                        new UpdateMeetingRequest(null, LocalDate.of(2026, 12, 18), List.of(setC.get(0))))));

        assertThat(outcomes).filteredOn(Outcome::succeeded).hasSize(1);
        assertErrorCode(loser(outcomes), "CONCURRENT_MODIFICATION");

        List<Long> finalRange = meetingQuestionRepository.findQuestionIdsByMeetingId(meeting.getId());
        assertThat(finalRange).hasSize(1).containsAnyOf(setB.get(0), setC.get(0));
        boolean bWon = finalRange.contains(setB.get(0));
        assertThat(data.inUse(setIdOf(setA))).as("범위에서 빠진 문제집").isFalse();
        assertThat(data.inUse(setIdOf(setB))).isEqualTo(bWon);
        assertThat(data.inUse(setIdOf(setC))).isEqualTo(!bWon);
    }

    /** 범위를 바꾸는 요청이 한 번에 하나씩이면 둘 다 성공한다. 버전을 올리는 것이 순서대로 들어온 요청을 막지 않는지 본다. */
    @Test
    void sequentialRangeChangesBothSucceed() {
        Meeting meeting = createMeeting(List.of(setA.get(0)));

        meetingService.update(leaderId, meeting.getId(), new UpdateMeetingRequest(null, null, List.of(setB.get(0))));
        meetingService.update(leaderId, meeting.getId(), new UpdateMeetingRequest("제목", null, List.of(setC.get(0))));

        assertThat(meetingQuestionRepository.findQuestionIdsByMeetingId(meeting.getId())).containsExactly(setC.get(0));
        assertThat(data.inUse(setIdOf(setB))).isFalse();
        assertThat(data.inUse(setIdOf(setC))).isTrue();
    }

    /**
     * 학습이 시작돼 거절된 범위 변경은 앞서 지운 범위 줄까지 롤백된다. 범위 줄을 지운 뒤 풀이를 확인하므로, 별도
     * 트랜잭션으로 커밋·롤백되는 이 클래스에서 확인한다.
     */
    @Test
    void rejectedRangeChangeKeepsRangeAndInUse() {
        Meeting meeting = createMeeting(List.of(setA.get(0), setA.get(1)));
        data.insertFirstAttempt(leaderId, setA.get(0), false);

        assertErrorCode(new Outcome(null, catchThrowable(() -> meetingService.update(leaderId, meeting.getId(),
                new UpdateMeetingRequest(null, null, List.of(setB.get(0)))))), "LEARNING_STARTED");

        assertThat(meetingQuestionRepository.findQuestionIdsByMeetingId(meeting.getId()))
                .containsExactly(setA.get(0), setA.get(1));
        assertThat(data.inUse(setIdOf(setA))).isTrue();
        assertThat(data.inUse(setIdOf(setB))).isFalse();
    }

    private Meeting createMeeting(List<Long> questionIds) {
        meetingService.create(leaderId, studyId,
                new CreateMeetingRequest("모임", LocalDate.of(2026, 12, 16), questionIds));
        return meetingRepository.findInProgressByStudyId(studyId).orElseThrow();
    }

    private static Outcome loser(List<Outcome> outcomes) {
        return outcomes.stream().filter(o -> !o.succeeded()).findFirst().orElseThrow();
    }

    private static void assertErrorCode(Outcome outcome, String code) {
        assertThat(outcome.error()).isInstanceOfSatisfying(BusinessException.class,
                e -> assertThat(e.getErrorCode().code()).isEqualTo(code));
    }

    private long setIdOf(List<Long> questionIds) {
        return data.problemSetIdOf(questionIds.get(0));
    }

    private List<Outcome> runTwice(List<Callable<Object>> tasks) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(tasks.size());
        try {
            List<Future<Outcome>> futures = new ArrayList<>();
            for (Callable<Object> task : tasks) {
                futures.add(pool.submit(() -> {
                    try {
                        return new Outcome(task.call(), null);
                    } catch (Throwable t) {
                        return new Outcome(null, t);
                    }
                }));
            }
            List<Outcome> outcomes = new ArrayList<>();
            for (Future<Outcome> f : futures) {
                outcomes.add(f.get(TIMEOUT_SECONDS, TimeUnit.SECONDS));
            }
            return outcomes;
        } finally {
            pool.shutdownNow();
            clock.reset();
        }
    }
}
