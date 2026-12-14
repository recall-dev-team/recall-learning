package com.recall.meeting.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import com.recall.TestcontainersConfiguration;
import com.recall.meeting.application.dto.CurrentRangeInfo;
import com.recall.meeting.application.dto.PreviousRangeQuestionInfo;
import com.recall.meeting.domain.Meeting;
import com.recall.meeting.domain.MeetingQuestionRepository;
import com.recall.meeting.domain.MeetingRepository;
import com.recall.meeting.infrastructure.MeetingTestData;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * 실제 MySQL(Testcontainers)에서 열린 범위 계약을 확인합니다. learning이 트랜잭션 밖에서 불러도 모임 제목을 읽을 수 있는지
 * 보려고 테스트 트랜잭션 없이 실행하고, 만든 데이터는 지웁니다.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
class OpenRangeReaderTest {

    private static final long UNKNOWN_ID = Long.MAX_VALUE;
    private static final LocalDateTime DEC_2 = LocalDateTime.of(2026, 12, 2, 21, 0);
    private static final LocalDateTime DEC_9 = LocalDateTime.of(2026, 12, 9, 21, 0);

    @Autowired
    private OpenRangeReader reader;
    @Autowired
    private MeetingRepository meetingRepository;
    @Autowired
    private MeetingQuestionRepository meetingQuestionRepository;
    @Autowired
    private JdbcTemplate jdbcTemplate;

    private MeetingTestData data;
    private long studyId;
    private long otherStudyId;

    @BeforeEach
    void setUp() {
        data = new MeetingTestData(jdbcTemplate, meetingRepository, meetingQuestionRepository);
        studyId = data.insertStudy();
        otherStudyId = data.insertStudy();
    }

    @AfterEach
    void tearDown() {
        data.cleanUp();
    }

    @Test
    void currentRangeGivesInProgressMeetingAndQuestionsInRangeOrder() {
        List<Long> q = data.insertQuestions(studyId, 3);
        Meeting meeting = data.saveMeeting(studyId, "12/16 운영체제 모임");
        data.saveRange(meeting, List.of(q.get(2), q.get(0), q.get(1)));

        CurrentRangeInfo info = reader.currentRange(studyId).orElseThrow();

        assertThat(info.meetingId()).isEqualTo(meeting.getId());
        assertThat(info.meetingTitle()).isEqualTo("12/16 운영체제 모임");
        assertThat(info.meetingDate()).isEqualTo(LocalDate.of(2026, 12, 16));
        assertThat(info.questionIds()).containsExactly(q.get(2), q.get(0), q.get(1));
    }

    @Test
    void currentRangeIsEmptyWithoutInProgressMeeting() {
        List<Long> q = data.insertQuestions(studyId, 1);
        data.saveRange(data.saveCompletedMeeting(studyId, "지난 모임", DEC_9), q);

        assertThat(reader.currentRange(studyId)).isEmpty();
        assertThat(reader.currentRange(UNKNOWN_ID)).isEmpty();
    }

    @Test
    void previousRangeQuestionsAreOldestMeetingFirstThenRangeOrder() {
        List<Long> q = data.insertQuestions(studyId, 5);
        // 일부러 최근 모임을 먼저 저장해, id가 아니라 완료 순서로 정렬되는지 본다
        Meeting second = data.saveCompletedMeeting(studyId, "12/9 모임", DEC_9);
        data.saveRange(second, List.of(q.get(3), q.get(2)));
        Meeting first = data.saveCompletedMeeting(studyId, "12/2 모임", DEC_2);
        data.saveRange(first, List.of(q.get(1), q.get(0)));
        Meeting current = data.saveMeeting(studyId, "12/16 모임");
        data.saveRange(current, List.of(q.get(4)));

        List<PreviousRangeQuestionInfo> result = reader.previousRangeQuestions(studyId);

        assertThat(result)
                .extracting(PreviousRangeQuestionInfo::questionId, PreviousRangeQuestionInfo::meetingId,
                        PreviousRangeQuestionInfo::meetingTitle)
                .containsExactly(
                        tuple(q.get(1), first.getId(), "12/2 모임"),
                        tuple(q.get(0), first.getId(), "12/2 모임"),
                        tuple(q.get(3), second.getId(), "12/9 모임"),
                        tuple(q.get(2), second.getId(), "12/9 모임"));
    }

    @Test
    void previousRangeQuestionsIsEmptyWithoutCompletedMeeting() {
        List<Long> q = data.insertQuestions(studyId, 1);
        data.saveRange(data.saveMeeting(studyId, "이번 모임"), q);

        assertThat(reader.previousRangeQuestions(studyId)).isEmpty();
        assertThat(reader.previousRangeQuestions(UNKNOWN_ID)).isEmpty();
    }

    @Test
    void isOpenForCurrentAndPreviousRangeOnly() {
        List<Long> q = data.insertQuestions(studyId, 3);
        data.saveRange(data.saveCompletedMeeting(studyId, "지난 모임", DEC_9), List.of(q.get(0)));
        data.saveRange(data.saveMeeting(studyId, "이번 모임"), List.of(q.get(1)));

        assertThat(reader.isOpen(studyId, q.get(0))).isTrue();
        assertThat(reader.isOpen(studyId, q.get(1))).isTrue();
        assertThat(reader.isOpen(studyId, q.get(2))).isFalse();
        assertThat(reader.isOpen(studyId, UNKNOWN_ID)).isFalse();
    }

    @Test
    void isOpenIsFalseForQuestionInOtherStudyRange() {
        List<Long> otherQ = data.insertQuestions(otherStudyId, 1);
        data.saveRange(data.saveMeeting(otherStudyId, "다른 스터디 모임"), otherQ);

        assertThat(reader.isOpen(otherStudyId, otherQ.get(0))).isTrue();
        assertThat(reader.isOpen(studyId, otherQ.get(0))).isFalse();
    }
}
