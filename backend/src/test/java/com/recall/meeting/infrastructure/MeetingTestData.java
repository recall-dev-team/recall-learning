package com.recall.meeting.infrastructure;

import com.recall.meeting.domain.Meeting;
import com.recall.meeting.domain.MeetingQuestion;
import com.recall.meeting.domain.MeetingQuestionRepository;
import com.recall.meeting.domain.MeetingRepository;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;

/**
 * meeting 통합 테스트용 선행 데이터 도우미입니다. 사용자·스터디·문제집·문제는 다른 도메인 테이블이라 JDBC로 넣고,
 * 모임과 범위는 실제 Repository로 저장합니다.
 *
 * <p>테스트 트랜잭션 안에서 쓰면 롤백으로 정리됩니다. 트랜잭션 없이 쓰면 {@link #cleanUp()}으로 지웁니다.
 */
public final class MeetingTestData {

    private final JdbcTemplate jdbc;
    private final MeetingRepository meetingRepository;
    private final MeetingQuestionRepository meetingQuestionRepository;
    private final List<Long> studyIds = new ArrayList<>();
    private final List<Long> userIds = new ArrayList<>();

    public MeetingTestData(JdbcTemplate jdbc, MeetingRepository meetingRepository,
                           MeetingQuestionRepository meetingQuestionRepository) {
        this.jdbc = jdbc;
        this.meetingRepository = meetingRepository;
        this.meetingQuestionRepository = meetingQuestionRepository;
    }

    public long insertStudy() {
        String inviteCode = UUID.randomUUID().toString().replace("-", "").substring(0, 6).toUpperCase();
        long id = insert("INSERT INTO study (name, invite_code, created_at, updated_at) "
                + "VALUES ('테스트 스터디', ?, NOW(6), NOW(6))", inviteCode);
        studyIds.add(id);
        return id;
    }

    /** 스터디에 문제 {@code count}개짜리 문제집을 넣고, 문제 id를 문제집 안 순서로 돌려줍니다. */
    public List<Long> insertQuestions(long studyId, int count) {
        long uploaderId = insert("INSERT INTO users (provider, provider_id, nickname, last_login_at, created_at, "
                + "updated_at) VALUES ('DEV', ?, '테스트', NOW(6), NOW(6), NOW(6))", "meeting-" + UUID.randomUUID());
        userIds.add(uploaderId);
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbc.update(con -> {
            PreparedStatement ps = con.prepareStatement("INSERT INTO problem_set (study_id, uploader_id, title, "
                    + "created_at, updated_at) VALUES (?, ?, '문제집', NOW(6), NOW(6))", Statement.RETURN_GENERATED_KEYS);
            ps.setLong(1, studyId);
            ps.setLong(2, uploaderId);
            return ps;
        }, keyHolder);
        long problemSetId = key(keyHolder);
        for (int orderNo = 1; orderNo <= count; orderNo++) {
            jdbc.update("INSERT INTO question (problem_set_id, order_no, content, model_answer, criterion, created_at, "
                    + "updated_at) VALUES (?, ?, '질문', '정답', '기준', NOW(6), NOW(6))", problemSetId, orderNo);
        }
        return jdbc.queryForList("SELECT id FROM question WHERE problem_set_id = ? ORDER BY order_no", Long.class,
                problemSetId);
    }

    public Meeting saveMeeting(long studyId, String title) {
        return saveMeeting(studyId, title, LocalDate.of(2026, 12, 16));
    }

    public Meeting saveMeeting(long studyId, String title, LocalDate meetingDate) {
        return meetingRepository.save(Meeting.create(studyId, title, meetingDate));
    }

    public long insertUser(String nickname) {
        long id = insert("INSERT INTO users (provider, provider_id, nickname, last_login_at, created_at, updated_at) "
                + "VALUES ('DEV', ?, '" + nickname + "', NOW(6), NOW(6), NOW(6))", "meeting-" + UUID.randomUUID());
        userIds.add(id);
        return id;
    }

    /** 활동 중인 구성원으로 넣습니다. {@code role}은 {@code LEADER} 또는 {@code MEMBER}. */
    public void insertMember(long studyId, long userId, String role) {
        jdbc.update("INSERT INTO study_member (study_id, user_id, role, status, active_flag, created_at, updated_at) "
                + "VALUES (?, ?, ?, 'ACTIVE', 1, NOW(6), NOW(6))", studyId, userId, role);
    }

    public long problemSetIdOf(long questionId) {
        return jdbc.queryForObject("SELECT problem_set_id FROM question WHERE id = ?", Long.class, questionId);
    }

    public boolean inUse(long problemSetId) {
        return Boolean.TRUE.equals(
                jdbc.queryForObject("SELECT in_use FROM problem_set WHERE id = ?", Boolean.class, problemSetId));
    }

    /** 첫 풀이를 넣습니다. {@code graded}면 O로 채점한 풀이, 아니면 채점 전 풀이입니다. */
    public void insertFirstAttempt(long userId, long questionId, boolean graded) {
        if (graded) {
            jdbc.update("INSERT INTO attempt (user_id, question_id, answer, confidence, criterion_snapshot, status, "
                    + "result, graded_at, first_flag, open_flag, created_at, updated_at) VALUES (?, ?, '답', "
                    + "'CONFIDENT', '기준', 'GRADED', 'O', NOW(6), 1, NULL, NOW(6), NOW(6))", userId, questionId);
        } else {
            jdbc.update("INSERT INTO attempt (user_id, question_id, answer, confidence, criterion_snapshot, status, "
                    + "result, graded_at, first_flag, open_flag, created_at, updated_at) VALUES (?, ?, '답', "
                    + "'CONFIDENT', '기준', 'SUBMITTED', NULL, NULL, 1, 1, NOW(6), NOW(6))", userId, questionId);
        }
    }

    /** 채점까지 마친 첫 풀이를 넣습니다. {@code result}는 {@code O} 또는 {@code X}, {@code confidence}는 {@code CONFIDENT} 또는 {@code UNSURE}. */
    public void insertGradedFirstAttempt(long userId, long questionId, String result, String confidence) {
        jdbc.update("INSERT INTO attempt (user_id, question_id, answer, confidence, criterion_snapshot, status, "
                + "result, graded_at, first_flag, open_flag, created_at, updated_at) VALUES (?, ?, '답', ?, '기준', "
                + "'GRADED', ?, NOW(6), 1, NULL, NOW(6), NOW(6))", userId, questionId, confidence, result);
    }

    /** 복습 상태를 넣습니다(단계 1). */
    public void insertReviewState(long userId, long questionId, LocalDate nextReviewDate) {
        jdbc.update("INSERT INTO review_state (user_id, question_id, step, next_review_date, last_confident_wrong, "
                + "version, created_at, updated_at) VALUES (?, ?, 1, ?, FALSE, 0, NOW(6), NOW(6))",
                userId, questionId, nextReviewDate);
    }

    public LocalDate nextReviewDate(long userId, long questionId) {
        return jdbc.queryForObject("SELECT next_review_date FROM review_state WHERE user_id = ? AND question_id = ?",
                LocalDate.class, userId, questionId);
    }

    public String criterionOf(long questionId) {
        return jdbc.queryForObject("SELECT criterion FROM question WHERE id = ?", String.class, questionId);
    }

    public Meeting saveCompletedMeeting(long studyId, String title, LocalDateTime completedAt) {
        Meeting meeting = Meeting.create(studyId, title, completedAt.toLocalDate());
        meeting.complete(completedAt);
        return meetingRepository.save(meeting);
    }

    /** 범위를 {@code questionIds} 순서(1부터)로 저장합니다. 정렬을 확인하려고 일부러 뒤에서부터 저장합니다. */
    public void saveRange(Meeting meeting, List<Long> questionIds) {
        for (int i = questionIds.size() - 1; i >= 0; i--) {
            meetingQuestionRepository.save(MeetingQuestion.create(meeting, questionIds.get(i), i + 1));
        }
    }

    public void cleanUp() {
        for (Long studyId : studyIds) {
            jdbc.update("DELETE a FROM attempt a JOIN question q ON a.question_id = q.id "
                    + "JOIN problem_set ps ON q.problem_set_id = ps.id WHERE ps.study_id = ?", studyId);
            jdbc.update("DELETE rs FROM review_state rs JOIN question q ON rs.question_id = q.id "
                    + "JOIN problem_set ps ON q.problem_set_id = ps.id WHERE ps.study_id = ?", studyId);
            jdbc.update("DELETE ai FROM agenda_item ai JOIN meeting m ON ai.meeting_id = m.id "
                    + "WHERE m.study_id = ?", studyId);
            jdbc.update("DELETE mq FROM meeting_question mq JOIN meeting m ON mq.meeting_id = m.id "
                    + "WHERE m.study_id = ?", studyId);
            jdbc.update("DELETE FROM meeting WHERE study_id = ?", studyId);
            jdbc.update("DELETE q FROM question q JOIN problem_set ps ON q.problem_set_id = ps.id "
                    + "WHERE ps.study_id = ?", studyId);
            jdbc.update("DELETE FROM problem_set WHERE study_id = ?", studyId);
            jdbc.update("DELETE FROM study_member WHERE study_id = ?", studyId);
            jdbc.update("DELETE FROM study WHERE id = ?", studyId);
        }
        for (Long userId : userIds) {
            jdbc.update("DELETE FROM users WHERE id = ?", userId);
        }
    }

    private long insert(String sql, String param) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbc.update(con -> {
            PreparedStatement ps = con.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
            ps.setString(1, param);
            return ps;
        }, keyHolder);
        return key(keyHolder);
    }

    private static long key(KeyHolder keyHolder) {
        Number key = keyHolder.getKey();
        if (key == null) {
            throw new IllegalStateException("생성된 키가 없습니다.");
        }
        return key.longValue();
    }
}
