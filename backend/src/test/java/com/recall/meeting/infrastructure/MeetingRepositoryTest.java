package com.recall.meeting.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.recall.TestcontainersConfiguration;
import com.recall.meeting.domain.Meeting;
import com.recall.meeting.domain.MeetingQuestion;
import com.recall.meeting.domain.MeetingQuestionRepository;
import com.recall.meeting.domain.MeetingRepository;
import com.recall.meeting.domain.MeetingStatus;
import jakarta.persistence.EntityManager;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/** 실제 MySQL(Testcontainers)에서 Meeting·MeetingQuestion 매핑과 고유 제약을 확인합니다. 테스트마다 롤백됩니다. */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@Transactional
class MeetingRepositoryTest {

    private static final LocalDateTime COMPLETED_AT = LocalDateTime.of(2026, 12, 9, 21, 0);

    @Autowired
    private MeetingRepository meetingRepository;
    @Autowired
    private MeetingQuestionRepository meetingQuestionRepository;
    @Autowired
    private EntityManager em;
    @Autowired
    private JdbcTemplate jdbcTemplate;

    private MeetingTestData data;
    private long studyId;

    @BeforeEach
    void setUp() {
        data = new MeetingTestData(jdbcTemplate, meetingRepository, meetingQuestionRepository);
        studyId = data.insertStudy();
    }

    @Test
    void savesAndReadsInProgressMeeting() {
        Meeting saved = meetingRepository.save(Meeting.create(studyId, "12/16 운영체제 모임", LocalDate.of(2026, 12, 16)));
        em.flush();
        em.clear();

        Meeting found = meetingRepository.findInProgressByStudyId(studyId).orElseThrow();

        assertThat(found.getId()).isEqualTo(saved.getId());
        assertThat(found.getTitle()).isEqualTo("12/16 운영체제 모임");
        assertThat(found.getMeetingDate()).isEqualTo(LocalDate.of(2026, 12, 16));
        assertThat(found.getStatus()).isEqualTo(MeetingStatus.IN_PROGRESS);
        assertThat(found.getInProgressFlag()).isEqualTo((byte) 1);
        assertThat(found.getVersion()).isZero();
        assertThat(found.getCreatedAt()).isNotNull();
    }

    @Test
    void completeIsStoredWithNullFlagAndIsNotInProgress() {
        Meeting meeting = data.saveMeeting(studyId, "모임");
        em.flush();
        meeting.complete(COMPLETED_AT);
        em.flush();
        em.clear();

        Byte flag = jdbcTemplate.queryForObject(
                "SELECT in_progress_flag FROM meeting WHERE id = ?", Byte.class, meeting.getId());
        Meeting found = meetingRepository.findById(meeting.getId()).orElseThrow();

        assertThat(flag).isNull();
        assertThat(found.getStatus()).isEqualTo(MeetingStatus.COMPLETED);
        assertThat(found.getCompletedAt()).isEqualTo(COMPLETED_AT);
        assertThat(found.getVersion()).isEqualTo(1L);
        assertThat(meetingRepository.findInProgressByStudyId(studyId)).isEmpty();
    }

    @Test
    void secondInProgressMeetingIsRejectedByUniqueConstraint() {
        data.saveMeeting(studyId, "첫 모임");
        em.flush();

        assertThatThrownBy(() -> {
            data.saveMeeting(studyId, "둘째 모임");
            em.flush();
        }).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void newMeetingCanStartAfterCompletingAndCompletedOnesAccumulate() {
        data.saveCompletedMeeting(studyId, "1회", COMPLETED_AT.minusDays(7));
        data.saveCompletedMeeting(studyId, "2회", COMPLETED_AT);
        Meeting current = data.saveMeeting(studyId, "3회");
        em.flush();
        em.clear();

        assertThat(meetingRepository.findInProgressByStudyId(studyId))
                .get()
                .extracting(Meeting::getId)
                .isEqualTo(current.getId());
    }

    @Test
    void rangeQuestionIdsAreInOrderNo() {
        List<Long> questionIds = data.insertQuestions(studyId, 3);
        Meeting meeting = data.saveMeeting(studyId, "모임");
        List<Long> range = List.of(questionIds.get(2), questionIds.get(0), questionIds.get(1));
        data.saveRange(meeting, range);
        em.flush();
        em.clear();

        assertThat(meetingQuestionRepository.findQuestionIdsByMeetingId(meeting.getId()))
                .containsExactlyElementsOf(range);
    }

    @Test
    void sameQuestionInTwoMeetingsIsRejectedByUniqueConstraint() {
        List<Long> questionIds = data.insertQuestions(studyId, 1);
        Meeting completed = data.saveCompletedMeeting(studyId, "지난 모임", COMPLETED_AT);
        data.saveRange(completed, questionIds);
        Meeting current = data.saveMeeting(studyId, "이번 모임");
        em.flush();

        assertThatThrownBy(() -> {
            meetingQuestionRepository.save(MeetingQuestion.create(current, questionIds.get(0), 1));
            em.flush();
        }).isInstanceOf(DataIntegrityViolationException.class);
    }
}
