package com.recall.study.application;

import com.recall.global.error.BusinessException;
import com.recall.study.application.dto.CreateStudyRequest;
import com.recall.study.application.dto.JoinStudyRequest;
import com.recall.study.application.dto.MemberResponse;
import com.recall.study.application.dto.StudyDetailResponse;
import com.recall.study.application.dto.StudyResponse;
import com.recall.study.domain.InviteCodeGenerator;
import com.recall.study.domain.Study;
import com.recall.study.domain.StudyErrorCode;
import com.recall.study.domain.StudyMember;
import com.recall.study.domain.StudyMemberRepository;
import com.recall.study.domain.StudyMemberStatus;
import com.recall.study.domain.StudyRepository;
import com.recall.study.domain.StudyRole;
import com.recall.user.application.UserProfileReader;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 스터디 만들기, 초대 코드로 가입, 스터디 정보 조회 (docs/API_SPEC.md "스터디").
 *
 * <p>1인 1스터디는 DB 고유 제약 (user_id, active_flag)이 최종으로 지킵니다. 동시 요청 때문에 그 제약이 깨지면
 * 400 {@code ALREADY_IN_STUDY}로 바꿉니다. 고유 제약 위반이 난 트랜잭션과 영속성 컨텍스트는 더 쓸 수 없어서,
 * 저장 트랜잭션을 {@link TransactionTemplate}으로 감싸고 그 밖에서 예외를 잡습니다 (learning의 {@code AttemptService}와 같은 방식).
 *
 * <p>가입의 (study_id, user_id) 제약 위반은 제약 이름만으로 바꾸지 않고 실제 소속으로 나눕니다. 같은 코드로 동시에
 * 가입하면 새 행이 두 제약을 모두 어기는데 MySQL은 (study_id, user_id) 쪽 이름으로 보고합니다. 이때 사용자는 이미 그 스터디의
 * 활동 중인 구성원이므로 400 {@code ALREADY_IN_STUDY}입니다. 활동 중인 소속이 없으면 탈퇴자의 재가입이라 바꾸지 않습니다(500).
 * 재가입 처리는 탈퇴 API(P1)에서 함께 정합니다 (#69).
 */
@Service
public class StudyService {

    static final String ACTIVE_MEMBER_CONSTRAINT = "uk_study_member_user_id_active_flag";
    static final String STUDY_MEMBER_CONSTRAINT = "uk_study_member_study_id_user_id";
    static final String INVITE_CODE_CONSTRAINT = "uk_study_invite_code";
    static final int MAX_INVITE_CODE_TRIES = 5;
    private static final int MAX_TRIES = 3;
    private static final String DEADLOCK_SQL_STATE = "40001";

    private final StudyRepository studyRepository;
    private final StudyMemberRepository studyMemberRepository;
    private final InviteCodeGenerator inviteCodeGenerator;
    private final UserProfileReader userProfileReader;
    private final StudyJoinRateLimiter joinRateLimiter;
    private final TransactionTemplate tx;

    public StudyService(StudyRepository studyRepository, StudyMemberRepository studyMemberRepository,
            InviteCodeGenerator inviteCodeGenerator, UserProfileReader userProfileReader,
            StudyJoinRateLimiter joinRateLimiter, PlatformTransactionManager transactionManager) {
        this.studyRepository = studyRepository;
        this.joinRateLimiter = joinRateLimiter;
        this.studyMemberRepository = studyMemberRepository;
        this.inviteCodeGenerator = inviteCodeGenerator;
        this.userProfileReader = userProfileReader;
        this.tx = new TransactionTemplate(transactionManager);
    }

    /**
     * 스터디를 만들고 만든 사람을 스터디장으로 넣습니다.
     *
     * @throws BusinessException 이미 스터디에 속해 있으면 400 {@code ALREADY_IN_STUDY}
     */
    public StudyResponse create(Long userId, CreateStudyRequest request) {
        return withRetry(() -> {
            try {
                return tx.execute(status -> createInTransaction(userId, request.name()));
            } catch (DataIntegrityViolationException e) {
                if (violates(e, ACTIVE_MEMBER_CONSTRAINT)) {
                    throw new BusinessException(StudyErrorCode.ALREADY_IN_STUDY);
                }
                throw e;
            }
        });
    }

    /**
     * 초대 코드로 가입합니다. 코드는 앞뒤 공백을 지우고 대문자로 바꿔 찾습니다.
     * 같은 코드로 동시에 들어온 중복 요청도 진 쪽은 400 {@code ALREADY_IN_STUDY}입니다.
     * 다른 검사보다 먼저 계정별 가입 요청 횟수를 확인합니다({@link StudyJoinRateLimiter}).
     *
     * @throws JoinRateLimitedException 가입 요청 한도를 넘으면 429 {@code JOIN_RATE_LIMITED}
     * @throws BusinessException 이미 스터디에 속해 있으면 400 {@code ALREADY_IN_STUDY},
     *         없는 코드면 404 {@code INVALID_INVITE_CODE}
     */
    public StudyDetailResponse join(Long userId, JoinStudyRequest request) {
        long retryAfterSeconds = joinRateLimiter.retryAfterSeconds(userId);
        if (retryAfterSeconds > 0) {
            throw new JoinRateLimitedException(retryAfterSeconds);
        }
        String inviteCode = InviteCodeGenerator.normalize(request.inviteCode());
        return withRetry(() -> {
            try {
                return tx.execute(status -> joinInTransaction(userId, inviteCode));
            } catch (DataIntegrityViolationException e) {
                if (violates(e, ACTIVE_MEMBER_CONSTRAINT)
                        || (violates(e, STUDY_MEMBER_CONSTRAINT) && hasActiveStudy(userId))) {
                    throw new BusinessException(StudyErrorCode.ALREADY_IN_STUDY);
                }
                throw e;
            }
        });
    }

    /**
     * 스터디 정보와 활동 중인 구성원. 구성원이 아니면 스터디가 없어도 같은 403이라 다른 스터디의 존재 여부를 드러내지 않습니다.
     *
     * @throws BusinessException 활동 중인 구성원이 아니면 403 {@code NOT_STUDY_MEMBER}
     */
    @Transactional(readOnly = true)
    public StudyDetailResponse getDetail(Long userId, Long studyId) {
        if (!studyMemberRepository.existsByStudyIdAndUserIdAndStatus(studyId, userId, StudyMemberStatus.ACTIVE)) {
            throw new BusinessException(StudyErrorCode.NOT_STUDY_MEMBER);
        }
        Study study = studyRepository.findById(studyId)
                .orElseThrow(() -> new BusinessException(StudyErrorCode.NOT_STUDY_MEMBER));
        return toDetail(study, userId);
    }

    private StudyResponse createInTransaction(Long userId, String name) {
        requireNoActiveStudy(userId);
        Study study = studyRepository.save(Study.create(name, newInviteCode()));
        studyMemberRepository.save(StudyMember.leader(study, userId));
        return new StudyResponse(study.getId(), study.getName(), study.getInviteCode(), StudyRole.LEADER);
    }

    private StudyDetailResponse joinInTransaction(Long userId, String inviteCode) {
        requireNoActiveStudy(userId);
        Study study = studyRepository.findByInviteCode(inviteCode)
                .orElseThrow(() -> new BusinessException(StudyErrorCode.INVALID_INVITE_CODE));
        studyMemberRepository.save(StudyMember.member(study, userId));
        return toDetail(study, userId);
    }

    private void requireNoActiveStudy(Long userId) {
        if (hasActiveStudy(userId)) {
            throw new BusinessException(StudyErrorCode.ALREADY_IN_STUDY);
        }
    }

    /** 실패한 저장 트랜잭션 밖에서 부르면 새로 조회하므로, 먼저 커밋한 다른 요청의 소속도 보입니다. */
    private boolean hasActiveStudy(Long userId) {
        return studyMemberRepository.existsByUserIdAndStatus(userId, StudyMemberStatus.ACTIVE);
    }

    /** 겹치지 않는 초대 코드. 정한 횟수 안에 못 만들면 서버 오류(500)입니다. */
    private String newInviteCode() {
        for (int i = 0; i < MAX_INVITE_CODE_TRIES; i++) {
            String code = inviteCodeGenerator.generate();
            if (!studyRepository.existsByInviteCode(code)) {
                return code;
            }
        }
        throw new IllegalStateException("겹치지 않는 초대 코드를 만들지 못했습니다.");
    }

    private StudyDetailResponse toDetail(Study study, Long userId) {
        List<StudyMember> members = studyMemberRepository.findActiveByStudyId(study.getId());
        Map<Long, String> nicknames = userProfileReader.nicknames(
                members.stream().map(StudyMember::getUserId).toList());
        boolean leader = members.stream()
                .anyMatch(m -> m.getUserId().equals(userId) && m.getRole() == StudyRole.LEADER);
        List<MemberResponse> memberResponses = members.stream()
                .map(m -> new MemberResponse(nicknames.get(m.getUserId()), m.getRole()))
                .toList();
        return new StudyDetailResponse(study.getId(), study.getName(), leader ? study.getInviteCode() : null,
                memberResponses);
    }

    /**
     * 다시 하면 풀리는 실패만 다시 시도합니다: 교착 상태, 그리고 확인과 저장 사이에 다른 요청이 같은 초대 코드를 먼저 저장한 경우.
     * 각 시도는 새 트랜잭션입니다.
     */
    private <T> T withRetry(Supplier<T> action) {
        for (int tries = 1;; tries++) {
            try {
                return action.get();
            } catch (RuntimeException e) {
                if (tries >= MAX_TRIES || !isRetryable(e)) {
                    throw e;
                }
            }
        }
    }

    private static boolean isRetryable(RuntimeException e) {
        if (e instanceof DataIntegrityViolationException dive && violates(dive, INVITE_CODE_CONSTRAINT)) {
            return true;
        }
        for (Throwable t = e; t != null; t = t.getCause() == t ? null : t.getCause()) {
            if (t instanceof SQLException sql && DEADLOCK_SQL_STATE.equals(sql.getSQLState())) {
                return true;
            }
        }
        return false;
    }

    /** 원인 예외 어디에든 그 고유 제약 이름이 있으면 true. MySQL은 "study.uk_..."처럼 테이블 이름을 붙이기도 합니다. */
    private static boolean violates(DataIntegrityViolationException e, String constraintName) {
        for (Throwable t = e; t != null; t = t.getCause() == t ? null : t.getCause()) {
            String message = t.getMessage();
            if (message != null && message.contains(constraintName)) {
                return true;
            }
        }
        return false;
    }
}
