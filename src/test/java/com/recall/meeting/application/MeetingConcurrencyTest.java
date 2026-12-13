package com.recall.meeting.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.doAnswer;

import com.recall.TestcontainersConfiguration;
import com.recall.global.error.BusinessException;
import com.recall.meeting.MeetingTestClock;
import com.recall.meeting.application.dto.CreateMeetingRequest;
import com.recall.meeting.application.dto.UpdateMeetingRequest;
import com.recall.meeting.domain.Meeting;
import com.recall.meeting.domain.MeetingQuestionRepository;
import com.recall.meeting.domain.MeetingRepository;
import com.recall.meeting.infrastructure.MeetingTestData;
import com.recall.problemset.application.ProblemSetWriter;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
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
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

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
    @Autowired
    private PlatformTransactionManager transactionManager;
    @MockitoSpyBean
    private ProblemSetWriter problemSetWriter;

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

    /**
     * 문제집 삭제(#94)와 그 문제집으로 모임 만들기가 겹쳐도 500이 아니라 400 {@code CONCURRENT_MODIFICATION}이고, 삭제는
     * 성공한다. 모임 만들기는 REPEATABLE READ라 지워진 문제집이 스냅숏에 보여 갱신 0행이 된다.
     */
    @Test
    void createWhileProblemSetIsDeletedIsConcurrentModification() throws Exception {
        List<Outcome> outcomes = rangeWhileDeleting(setIdOf(setA), () -> meetingService.create(leaderId, studyId,
                new CreateMeetingRequest("모임", LocalDate.of(2026, 12, 16), List.of(setA.get(0)))));

        assertErrorCode(outcomes.get(0), "CONCURRENT_MODIFICATION");
        assertThat(outcomes.get(1).succeeded()).as("삭제").isTrue();
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM meeting WHERE study_id = ?", Integer.class,
                studyId)).isZero();
    }

    /**
     * 범위 변경도 같다. 범위 변경은 READ COMMITTED라 지워진 문제집을 건너뛰고, 범위 저장에서 외래 키 위반이 된다. 거절된
     * 변경은 앞서 지운 범위 줄까지 롤백된다.
     */
    @Test
    void rangeChangeWhileProblemSetIsDeletedIsConcurrentModification() throws Exception {
        Meeting meeting = createMeeting(List.of(setA.get(0)));

        List<Outcome> outcomes = rangeWhileDeleting(setIdOf(setB), () -> meetingService.update(leaderId,
                meeting.getId(), new UpdateMeetingRequest(null, null, List.of(setB.get(0)))));

        assertErrorCode(outcomes.get(0), "CONCURRENT_MODIFICATION");
        assertThat(outcomes.get(1).succeeded()).as("삭제").isTrue();
        assertThat(meetingQuestionRepository.findQuestionIdsByMeetingId(meeting.getId())).containsExactly(setA.get(0));
        assertThat(data.inUse(setIdOf(setA))).isTrue();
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

    /**
     * 범위 지정이 문제를 확인한 뒤 {@code markInUse}에 들어가기 직전에 멈춘 사이 삭제를 시작하고, 잠시 뒤 범위 지정을 풀어
     * 줍니다. 결과는 [범위 지정, 삭제] 순서입니다. 기다리는 시간은 삭제가 문제집을 잠그고 지우는 데까지 갈 여유이고, 삭제가 그
     * 안에 커밋했는지와 상관없이 결과가 같아야 합니다.
     */
    private List<Outcome> rangeWhileDeleting(long problemSetId, Callable<Object> rangeTask) throws Exception {
        CountDownLatch paused = new CountDownLatch(1);
        CountDownLatch resume = new CountDownLatch(1);
        doAnswer(invocation -> {
            paused.countDown();
            resume.await(TIMEOUT_SECONDS, TimeUnit.SECONDS);
            return invocation.callRealMethod();
        }).when(problemSetWriter).markInUse(anyCollection());

        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<Outcome> range = pool.submit(() -> outcomeOf(rangeTask));
            assertThat(paused.await(TIMEOUT_SECONDS, TimeUnit.SECONDS)).isTrue();
            Future<Outcome> deletion = pool.submit(() -> outcomeOf(() -> {
                deleteProblemSet(problemSetId);
                return null;
            }));
            Thread.sleep(500);
            resume.countDown();
            return List.of(range.get(TIMEOUT_SECONDS, TimeUnit.SECONDS),
                    deletion.get(TIMEOUT_SECONDS, TimeUnit.SECONDS));
        } finally {
            resume.countDown();
            pool.shutdownNow();
        }
    }

    /** #94 문제집 삭제의 SQL 순서: 문제집 행 잠금 → 사용 중이 아닌지 확인 → 문제 삭제 → 문제집 삭제. */
    private void deleteProblemSet(long problemSetId) {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            Boolean inUse = jdbcTemplate.queryForObject("SELECT in_use FROM problem_set WHERE id = ? FOR UPDATE",
                    Boolean.class, problemSetId);
            if (Boolean.TRUE.equals(inUse)) {
                throw new IllegalStateException("PROBLEM_SET_IN_USE");
            }
            jdbcTemplate.update("DELETE FROM question WHERE problem_set_id = ?", problemSetId);
            jdbcTemplate.update("DELETE FROM problem_set WHERE id = ?", problemSetId);
        });
    }

    private static Outcome outcomeOf(Callable<Object> task) {
        try {
            return new Outcome(task.call(), null);
        } catch (Throwable t) {
            return new Outcome(null, t);
        }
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
