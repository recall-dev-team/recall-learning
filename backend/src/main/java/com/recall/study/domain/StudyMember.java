package com.recall.study.domain;

import com.recall.global.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import java.util.Objects;

/**
 * 스터디 참여 관계.
 *
 * <p>{@code activeFlag}는 {@code ACTIVE}일 때만 1이고 탈퇴하면 null입니다. DB 고유 제약 (user_id, active_flag)이
 * 한 사용자가 동시에 두 스터디에 활동 중으로 들어가는 것을 막습니다 (1인 1스터디, docs/ERD.md "고유 제약").
 * 탈퇴 기록은 null끼리 겹쳐도 되므로 몇 개든 남습니다.
 */
@Entity
public class StudyMember extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "study_id", nullable = false)
    private Study study;

    @Column(nullable = false)
    private Long userId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private StudyRole role;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private StudyMemberStatus status;

    private Byte activeFlag;

    protected StudyMember() {
    }

    private StudyMember(Study study, Long userId, StudyRole role) {
        this.study = Objects.requireNonNull(study);
        this.userId = Objects.requireNonNull(userId);
        this.role = Objects.requireNonNull(role);
        this.status = StudyMemberStatus.ACTIVE;
        this.activeFlag = 1;
    }

    /** 스터디를 만든 사람을 스터디장으로 넣습니다. */
    public static StudyMember leader(Study study, Long userId) {
        return new StudyMember(study, userId, StudyRole.LEADER);
    }

    /** 초대 코드로 가입한 사람을 구성원으로 넣습니다. */
    public static StudyMember member(Study study, Long userId) {
        return new StudyMember(study, userId, StudyRole.MEMBER);
    }

    /**
     * 탈퇴합니다. 상태를 {@code LEFT}로, {@code activeFlag}를 null로 바꿉니다.
     *
     * @throws IllegalStateException 이미 탈퇴했을 때 (사용자용 오류 변환은 서비스 몫)
     */
    public void leave() {
        if (status == StudyMemberStatus.LEFT) {
            throw new IllegalStateException("이미 탈퇴한 구성원입니다.");
        }
        this.status = StudyMemberStatus.LEFT;
        this.activeFlag = null;
    }

    public boolean isActive() {
        return status == StudyMemberStatus.ACTIVE;
    }

    public Study getStudy() {
        return study;
    }

    public Long getUserId() {
        return userId;
    }

    public StudyRole getRole() {
        return role;
    }

    public StudyMemberStatus getStatus() {
        return status;
    }

    public Byte getActiveFlag() {
        return activeFlag;
    }
}
