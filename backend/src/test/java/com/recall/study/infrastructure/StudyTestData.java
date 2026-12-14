package com.recall.study.infrastructure;

import com.recall.study.domain.Study;
import com.recall.study.domain.StudyMember;
import com.recall.study.domain.StudyMemberRepository;
import com.recall.study.domain.StudyRepository;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;

/**
 * study 통합 테스트용 선행 데이터 도우미입니다. 사용자는 다른 도메인 테이블이라 JDBC로 넣고,
 * 스터디와 구성원은 실제 Repository로 저장합니다. 보통 테스트 트랜잭션 안에서 쓰고 롤백으로 정리하며,
 * 커밋되는 동시성 테스트는 {@link #deleteUsersAndTheirStudies}로 정리합니다.
 */
public final class StudyTestData {

    private final JdbcTemplate jdbc;
    private final StudyRepository studyRepository;
    private final StudyMemberRepository studyMemberRepository;

    public StudyTestData(JdbcTemplate jdbc, StudyRepository studyRepository,
            StudyMemberRepository studyMemberRepository) {
        this.jdbc = jdbc;
        this.studyRepository = studyRepository;
        this.studyMemberRepository = studyMemberRepository;
    }

    public long insertUser() {
        return insertUser("테스트");
    }

    public long insertUser(String nickname) {
        String providerId = "study-" + UUID.randomUUID();
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbc.update(con -> {
            PreparedStatement ps = con.prepareStatement(
                    "INSERT INTO users (provider, provider_id, nickname, last_login_at, created_at, updated_at) "
                            + "VALUES ('DEV', ?, ?, NOW(6), NOW(6), NOW(6))",
                    Statement.RETURN_GENERATED_KEYS);
            ps.setString(1, providerId);
            ps.setString(2, nickname);
            return ps;
        }, keyHolder);
        Number key = keyHolder.getKey();
        if (key == null) {
            throw new IllegalStateException("생성된 사용자 키가 없습니다.");
        }
        return key.longValue();
    }

    /** 겹치지 않는 초대 코드로 스터디를 만듭니다. */
    public Study saveStudy(String name) {
        String inviteCode = UUID.randomUUID().toString().replace("-", "").substring(0, 6).toUpperCase();
        return studyRepository.save(Study.create(name, inviteCode));
    }

    public StudyMember saveLeader(Study study, long userId) {
        return studyMemberRepository.save(StudyMember.leader(study, userId));
    }

    public StudyMember saveMember(Study study, long userId) {
        return studyMemberRepository.save(StudyMember.member(study, userId));
    }

    /** 커밋되는 테스트용: 그 사용자들이 만든 참여 관계와, 그들이 속했던 스터디, 사용자를 지웁니다. */
    public void deleteUsersAndTheirStudies(Collection<Long> userIds) {
        for (Long userId : userIds) {
            List<Long> studyIds = jdbc.queryForList(
                    "SELECT study_id FROM study_member WHERE user_id = ?", Long.class, userId);
            for (Long studyId : studyIds) {
                jdbc.update("DELETE FROM study_member WHERE study_id = ?", studyId);
                jdbc.update("DELETE FROM study WHERE id = ?", studyId);
            }
        }
        for (Long userId : userIds) {
            jdbc.update("DELETE FROM users WHERE id = ?", userId);
        }
    }
}
