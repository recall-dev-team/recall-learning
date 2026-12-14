package com.recall.study.application;

import com.recall.global.error.BusinessException;
import com.recall.study.application.dto.MembershipInfo;
import com.recall.study.domain.StudyErrorCode;
import com.recall.study.domain.StudyMember;
import com.recall.study.domain.StudyMemberRepository;
import com.recall.study.domain.StudyMemberStatus;
import com.recall.study.domain.StudyRole;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Component;

/**
 * 다른 도메인에 제공하는 study 계약: 구성원·스터디장 확인, 소속 스터디, 활동 중인 구성원 목록.
 *
 * <p>공통 규칙: 새 트랜잭션을 열지 않고 부르는 쪽 트랜잭션에 참여합니다. 결과가 없으면 예외 대신
 * {@link Optional#empty()} 또는 빈 목록을 돌려주며, 예외를 던지는 것은 {@code require~} 메서드뿐입니다.
 * 탈퇴한(LEFT) 구성원은 모든 메서드에서 구성원이 아닌 것으로 봅니다.
 */
@Component
public class StudyAccessReader {

    private final StudyMemberRepository studyMemberRepository;

    public StudyAccessReader(StudyMemberRepository studyMemberRepository) {
        this.studyMemberRepository = studyMemberRepository;
    }

    /**
     * {@code userId}가 {@code studyId}의 활동 중인 구성원인지 확인합니다.
     *
     * @throws BusinessException 구성원이 아니면 403 {@code NOT_STUDY_MEMBER}
     */
    public void requireMember(Long userId, Long studyId) {
        if (!studyMemberRepository.existsByStudyIdAndUserIdAndStatus(studyId, userId, StudyMemberStatus.ACTIVE)) {
            throw new BusinessException(StudyErrorCode.NOT_STUDY_MEMBER);
        }
    }

    /**
     * {@code userId}가 {@code studyId}의 스터디장인지 확인합니다. 구성원이 아닌 사람도 {@code NOT_STUDY_LEADER}입니다.
     *
     * @throws BusinessException 스터디장이 아니면 403 {@code NOT_STUDY_LEADER}
     */
    public void requireLeader(Long userId, Long studyId) {
        if (!studyMemberRepository.existsByStudyIdAndUserIdAndStatusAndRole(
                studyId, userId, StudyMemberStatus.ACTIVE, StudyRole.LEADER)) {
            throw new BusinessException(StudyErrorCode.NOT_STUDY_LEADER);
        }
    }

    /** 사용자가 속한 스터디의 id. 경로에 studyId가 없는 API(예: {@code GET /api/learning/today})가 씁니다. 없으면 empty. */
    public Optional<Long> currentStudyId(Long userId) {
        return studyMemberRepository.findActiveWithStudyByUserId(userId)
                .map(member -> member.getStudy().getId());
    }

    /** 사용자가 속한 스터디의 이름과 역할. {@code GET /api/users/me}가 씁니다. 없으면 empty. */
    public Optional<MembershipInfo> currentMembership(Long userId) {
        return studyMemberRepository.findActiveWithStudyByUserId(userId)
                .map(StudyAccessReader::toMembershipInfo);
    }

    /** 스터디의 활동 중인(ACTIVE) 구성원 id 목록(가입 순서). 없으면 빈 목록. */
    public List<Long> activeMemberIds(Long studyId) {
        return studyMemberRepository.findActiveUserIdsByStudyId(studyId);
    }

    private static MembershipInfo toMembershipInfo(StudyMember member) {
        return new MembershipInfo(member.getStudy().getId(), member.getStudy().getName(), member.getRole().name());
    }
}
