package com.recall.meeting.domain;

import com.recall.global.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Version;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Objects;

/**
 * 모임. 학습 범위는 {@link MeetingQuestion}으로 따로 저장합니다 (컬렉션으로 들고 있지 않음).
 *
 * <p>{@code inProgressFlag}는 진행 중일 때만 1이고 완료하면 null입니다. DB 고유 제약 (study_id, in_progress_flag)이
 * 한 스터디에 진행 중인 모임이 둘 생기는 것을 막습니다 (docs/ERD.md "고유 제약"). 완료된 모임은 null끼리 겹쳐도 되므로 몇 개든 남습니다.
 *
 * <p>{@code version}은 모임 수정·완료가 동시에 일어날 때 나중 쪽을 충돌로 막는 낙관적 락입니다. 범위 변경, 안건 확정, 토론 결과
 * 저장은 이 Entity의 값을 바꾸지 않으므로 서비스가 버전을 직접 올립니다({@code MeetingVersionLock}).
 */
@Entity
public class Meeting extends BaseEntity {

    @Column(nullable = false)
    private Long studyId;

    @Column(nullable = false, length = 100)
    private String title;

    @Column(nullable = false)
    private LocalDate meetingDate;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private MeetingStatus status;

    private Byte inProgressFlag;

    private LocalDateTime completedAt;

    @Version
    @Column(nullable = false)
    private Long version;

    protected Meeting() {
    }

    private Meeting(Long studyId, String title, LocalDate meetingDate) {
        this.studyId = Objects.requireNonNull(studyId);
        this.title = Objects.requireNonNull(title);
        this.meetingDate = Objects.requireNonNull(meetingDate);
        this.status = MeetingStatus.IN_PROGRESS;
        this.inProgressFlag = 1;
    }

    /** 진행 중인 모임을 만듭니다. 제목·날짜 검증과 진행 중 모임 중복 오류 변환은 모임 API의 몫입니다. */
    public static Meeting create(Long studyId, String title, LocalDate meetingDate) {
        return new Meeting(studyId, title, meetingDate);
    }

    /**
     * 제목을 바꿉니다. 학습이 시작된 뒤에도 바꿀 수 있습니다. 길이 검증은 요청에서 합니다.
     *
     * @throws IllegalStateException 완료한 모임일 때 (사용자용 오류 변환은 서비스 몫)
     */
    public void changeTitle(String title) {
        requireInProgress();
        this.title = Objects.requireNonNull(title);
    }

    /**
     * 모임 날짜를 바꿉니다(모임 연기). 학습이 시작된 뒤에도 바꿀 수 있습니다. 오늘 이후인지는 서비스가 확인합니다.
     *
     * @throws IllegalStateException 완료한 모임일 때 (사용자용 오류 변환은 서비스 몫)
     */
    public void changeMeetingDate(LocalDate meetingDate) {
        requireInProgress();
        this.meetingDate = Objects.requireNonNull(meetingDate);
    }

    /**
     * 완료합니다. 상태를 {@code COMPLETED}로, {@code inProgressFlag}를 null로 바꾸고 완료 시각을 남깁니다.
     *
     * @param now 서비스가 주입받은 {@code Clock}으로 구한 현재 시각
     * @throws IllegalStateException 이미 완료했을 때 (사용자용 오류 변환은 서비스 몫)
     */
    public void complete(LocalDateTime now) {
        if (status == MeetingStatus.COMPLETED) {
            throw new IllegalStateException("이미 완료한 모임입니다.");
        }
        this.status = MeetingStatus.COMPLETED;
        this.inProgressFlag = null;
        this.completedAt = Objects.requireNonNull(now);
    }

    public boolean isInProgress() {
        return status == MeetingStatus.IN_PROGRESS;
    }

    private void requireInProgress() {
        if (!isInProgress()) {
            throw new IllegalStateException("완료한 모임은 바꿀 수 없습니다.");
        }
    }

    public Long getStudyId() {
        return studyId;
    }

    public String getTitle() {
        return title;
    }

    public LocalDate getMeetingDate() {
        return meetingDate;
    }

    public MeetingStatus getStatus() {
        return status;
    }

    public Byte getInProgressFlag() {
        return inProgressFlag;
    }

    public LocalDateTime getCompletedAt() {
        return completedAt;
    }

    public Long getVersion() {
        return version;
    }
}
