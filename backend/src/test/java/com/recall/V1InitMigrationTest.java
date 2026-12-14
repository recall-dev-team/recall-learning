package com.recall;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/**
 * V1 마이그레이션(db/migration/V1__init.sql)이 ERD.md대로 테이블을 만들고,
 * 동시 요청에도 지켜져야 하는 규칙을 DB 고유 제약이 실제로 막는지 확인합니다 (docs/ERD.md "고유 제약", docs/CONVENTIONS.md "테스트").
 *
 * <p>각 테스트는 트랜잭션 안에서 실행되고 끝나면 롤백됩니다.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@Transactional
class V1InitMigrationTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void createsAllTablesFromErd() {
        List<String> tables = jdbcTemplate.queryForList(
                "SELECT table_name FROM information_schema.tables "
                        + "WHERE table_schema = DATABASE() AND table_name <> 'flyway_schema_history'",
                String.class);

        assertThat(tables).containsExactlyInAnyOrder(
                "users", "refresh_token",
                "study", "study_member",
                "problem_set", "question",
                "meeting", "meeting_question", "agenda_item",
                "attempt", "review_state");
    }

    @Test
    void oneUserCanBeActiveInOnlyOneStudy() {
        long userId = insertUser("seed-1");
        long firstStudy = insertStudy("AAAAAA");
        long secondStudy = insertStudy("BBBBBB");
        insertStudyMember(firstStudy, userId, "ACTIVE", 1);

        assertThatThrownBy(() -> insertStudyMember(secondStudy, userId, "ACTIVE", 1))
                .isInstanceOf(DuplicateKeyException.class);
    }

    @Test
    void leftMembershipsDoNotBlockJoiningAnotherStudy() {
        long userId = insertUser("seed-1");
        long firstStudy = insertStudy("AAAAAA");
        long secondStudy = insertStudy("BBBBBB");
        long thirdStudy = insertStudy("CCCCCC");
        insertStudyMember(firstStudy, userId, "LEFT", null);
        insertStudyMember(secondStudy, userId, "LEFT", null);

        insertStudyMember(thirdStudy, userId, "ACTIVE", 1);

        assertThat(countRows("study_member")).isEqualTo(3);
    }

    @Test
    void oneStudyCanHaveOnlyOneMeetingInProgress() {
        long studyId = insertStudy("AAAAAA");
        insertMeeting(studyId, "IN_PROGRESS", 1);

        assertThatThrownBy(() -> insertMeeting(studyId, "IN_PROGRESS", 1))
                .isInstanceOf(DuplicateKeyException.class);
    }

    @Test
    void completedMeetingsDoNotBlockNewMeeting() {
        long studyId = insertStudy("AAAAAA");
        insertMeeting(studyId, "COMPLETED", null);
        insertMeeting(studyId, "COMPLETED", null);

        insertMeeting(studyId, "IN_PROGRESS", 1);

        assertThat(countRows("meeting")).isEqualTo(3);
    }

    @Test
    void oneQuestionCanBeInOnlyOneMeetingRange() {
        long userId = insertUser("seed-1");
        long questionId = insertQuestion(userId);
        long studyId = insertStudy("AAAAAA");
        long firstMeeting = insertMeeting(studyId, "COMPLETED", null);
        long secondMeeting = insertMeeting(studyId, "IN_PROGRESS", 1);
        insertMeetingQuestion(firstMeeting, questionId, 1);

        assertThatThrownBy(() -> insertMeetingQuestion(secondMeeting, questionId, 1))
                .isInstanceOf(DuplicateKeyException.class);
    }

    @Test
    void questionCanBeChosenAgainAfterItsRangeRowIsDeleted() {
        long userId = insertUser("seed-1");
        long questionId = insertQuestion(userId);
        long studyId = insertStudy("AAAAAA");
        long cancelledMeeting = insertMeeting(studyId, "IN_PROGRESS", 1);
        insertMeetingQuestion(cancelledMeeting, questionId, 1);
        jdbcTemplate.update("DELETE FROM meeting_question WHERE meeting_id = ?", cancelledMeeting);
        jdbcTemplate.update("DELETE FROM meeting WHERE id = ?", cancelledMeeting);

        long newMeeting = insertMeeting(studyId, "IN_PROGRESS", 1);
        insertMeetingQuestion(newMeeting, questionId, 1);

        assertThat(countRows("meeting_question")).isEqualTo(1);
    }

    @Test
    void oneUserCanHaveOnlyOneFirstAttemptPerQuestion() {
        long userId = insertUser("seed-1");
        long questionId = insertQuestion(userId);
        insertAttempt(userId, questionId, 1, null);

        assertThatThrownBy(() -> insertAttempt(userId, questionId, 1, null))
                .isInstanceOf(DuplicateKeyException.class);
    }

    @Test
    void laterAttemptsAreNotLimited() {
        long userId = insertUser("seed-1");
        long questionId = insertQuestion(userId);
        insertAttempt(userId, questionId, 1, null);

        insertAttempt(userId, questionId, null, null);
        insertAttempt(userId, questionId, null, null);

        assertThat(countRows("attempt")).isEqualTo(3);
    }

    @Test
    void oneUserCanHaveOnlyOneUngradedAttemptPerQuestion() {
        long userId = insertUser("seed-1");
        long questionId = insertQuestion(userId);
        insertAttempt(userId, questionId, null, 1);

        assertThatThrownBy(() -> insertAttempt(userId, questionId, null, 1))
                .isInstanceOf(DuplicateKeyException.class);
    }

    @Test
    void foreignKeyRejectsUnknownUser() {
        long studyId = insertStudy("AAAAAA");

        assertThatThrownBy(() -> insertStudyMember(studyId, 999_999L, "ACTIVE", 1))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private long insertUser(String providerId) {
        jdbcTemplate.update(
                "INSERT INTO users (provider, provider_id, nickname, last_login_at, created_at, updated_at) "
                        + "VALUES ('DEV', ?, '테스트', NOW(6), NOW(6), NOW(6))",
                providerId);
        return lastInsertId();
    }

    private long insertStudy(String inviteCode) {
        jdbcTemplate.update(
                "INSERT INTO study (name, invite_code, created_at, updated_at) "
                        + "VALUES ('테스트 스터디', ?, NOW(6), NOW(6))",
                inviteCode);
        return lastInsertId();
    }

    private void insertStudyMember(long studyId, long userId, String status, Integer activeFlag) {
        jdbcTemplate.update(
                "INSERT INTO study_member (study_id, user_id, role, status, active_flag, created_at, updated_at) "
                        + "VALUES (?, ?, 'MEMBER', ?, ?, NOW(6), NOW(6))",
                studyId, userId, status, activeFlag);
    }

    private long insertMeeting(long studyId, String status, Integer inProgressFlag) {
        jdbcTemplate.update(
                "INSERT INTO meeting (study_id, title, meeting_date, status, in_progress_flag, created_at, updated_at) "
                        + "VALUES (?, '테스트 모임', CURDATE(), ?, ?, NOW(6), NOW(6))",
                studyId, status, inProgressFlag);
        return lastInsertId();
    }

    private void insertMeetingQuestion(long meetingId, long questionId, int orderNo) {
        jdbcTemplate.update(
                "INSERT INTO meeting_question (meeting_id, question_id, order_no, created_at, updated_at) "
                        + "VALUES (?, ?, ?, NOW(6), NOW(6))",
                meetingId, questionId, orderNo);
    }

    private long insertQuestion(long uploaderId) {
        long studyId = insertStudy("QQQQQQ");
        jdbcTemplate.update(
                "INSERT INTO problem_set (study_id, uploader_id, title, created_at, updated_at) "
                        + "VALUES (?, ?, '테스트 문제집', NOW(6), NOW(6))",
                studyId, uploaderId);
        long problemSetId = lastInsertId();
        jdbcTemplate.update(
                "INSERT INTO question (problem_set_id, order_no, content, model_answer, criterion, created_at, updated_at) "
                        + "VALUES (?, 1, '문제', '모범 답안', 'O 기준', NOW(6), NOW(6))",
                problemSetId);
        return lastInsertId();
    }

    private void insertAttempt(long userId, long questionId, Integer firstFlag, Integer openFlag) {
        jdbcTemplate.update(
                "INSERT INTO attempt (user_id, question_id, answer, confidence, criterion_snapshot, status, "
                        + "first_flag, open_flag, created_at, updated_at) "
                        + "VALUES (?, ?, '답', 'CONFIDENT', 'O 기준', 'SUBMITTED', ?, ?, NOW(6), NOW(6))",
                userId, questionId, firstFlag, openFlag);
    }

    private long lastInsertId() {
        return jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }

    private int countRows(String table) {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM " + table, Integer.class);
    }
}
