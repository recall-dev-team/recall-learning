package com.recall.study.domain;

import java.util.List;
import java.util.Optional;

public interface StudyMemberRepository {

    StudyMember save(StudyMember studyMember);

    /** {@code userId}에게 그 상태인 참여 관계가 있는지. 이미 스터디에 속해 있는지 확인할 때 씁니다. */
    boolean existsByUserIdAndStatus(Long userId, StudyMemberStatus status);

    /** {@code userId}가 {@code studyId}에서 그 상태인 참여 관계가 있는지. */
    boolean existsByStudyIdAndUserIdAndStatus(Long studyId, Long userId, StudyMemberStatus status);

    /** {@code userId}가 {@code studyId}에서 그 상태와 역할인 참여 관계가 있는지. */
    boolean existsByStudyIdAndUserIdAndStatusAndRole(Long studyId, Long userId, StudyMemberStatus status,
            StudyRole role);

    /** 사용자의 활동 중인(ACTIVE) 참여 관계와 스터디. 1인 1스터디라 많아야 하나입니다. */
    Optional<StudyMember> findActiveWithStudyByUserId(Long userId);

    /** 스터디의 활동 중인(ACTIVE) 구성원 id를 가입 순서로. */
    List<Long> findActiveUserIdsByStudyId(Long studyId);

    /** 스터디의 활동 중인(ACTIVE) 참여 관계를 가입 순서로. */
    List<StudyMember> findActiveByStudyId(Long studyId);
}
