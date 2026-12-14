package com.recall.problemset.infrastructure;

import com.recall.problemset.domain.ProblemSet;
import com.recall.problemset.domain.ProblemSetRepository;
import com.recall.problemset.domain.Question;
import com.recall.problemset.domain.QuestionRepository;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;

/**
 * problemset 통합 테스트용 선행 데이터 도우미입니다. 사용자·스터디는 다른 도메인 테이블이라 JDBC로 넣고, 문제집과 문제는 실제
 * Repository로 저장합니다.
 *
 * <p>계약이 트랜잭션 밖에서도 동작하는지 보려고 테스트 트랜잭션 없이 쓰므로, 만든 데이터는 {@link #cleanUp()}으로 지웁니다.
 */
public final class ProblemSetTestData {

    private final JdbcTemplate jdbc;
    private final ProblemSetRepository problemSetRepository;
    private final QuestionRepository questionRepository;
    private final List<Long> studyIds = new ArrayList<>();
    private final List<Long> userIds = new ArrayList<>();

    public ProblemSetTestData(JdbcTemplate jdbc, ProblemSetRepository problemSetRepository,
                              QuestionRepository questionRepository) {
        this.jdbc = jdbc;
        this.problemSetRepository = problemSetRepository;
        this.questionRepository = questionRepository;
    }

    public long insertUser() {
        long id = insert("INSERT INTO users (provider, provider_id, nickname, last_login_at, created_at, updated_at) "
                + "VALUES ('DEV', ?, '테스트', NOW(6), NOW(6), NOW(6))", "problemset-" + UUID.randomUUID());
        userIds.add(id);
        return id;
    }

    public long insertStudy() {
        String inviteCode = UUID.randomUUID().toString().replace("-", "").substring(0, 6).toUpperCase();
        long id = insert("INSERT INTO study (name, invite_code, created_at, updated_at) "
                + "VALUES ('테스트 스터디', ?, NOW(6), NOW(6))", inviteCode);
        studyIds.add(id);
        return id;
    }

    /** 문제 {@code questionCount}개(order_no 1부터)를 가진 문제집을 저장합니다. 문제는 일부러 역순으로 저장합니다. */
    public ProblemSet saveProblemSet(long studyId, long uploaderId, String title, int questionCount) {
        ProblemSet problemSet = problemSetRepository.save(ProblemSet.create(studyId, uploaderId, title));
        for (int orderNo = questionCount; orderNo >= 1; orderNo--) {
            questionRepository.save(Question.create(problemSet, orderNo, "질문" + orderNo, "정답" + orderNo,
                    "기준" + orderNo));
        }
        return problemSet;
    }

    public List<Long> questionIdsOf(ProblemSet problemSet) {
        return jdbc.queryForList("SELECT id FROM question WHERE problem_set_id = ? ORDER BY order_no", Long.class,
                problemSet.getId());
    }

    public void cleanUp() {
        for (Long studyId : studyIds) {
            jdbc.update("DELETE q FROM question q JOIN problem_set ps ON q.problem_set_id = ps.id "
                    + "WHERE ps.study_id = ?", studyId);
            jdbc.update("DELETE FROM problem_set WHERE study_id = ?", studyId);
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
        Number key = keyHolder.getKey();
        if (key == null) {
            throw new IllegalStateException("생성된 키가 없습니다.");
        }
        return key.longValue();
    }
}
