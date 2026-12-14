package com.recall.learning.domain;

import com.recall.global.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Version;
import java.time.LocalDate;
import java.util.Objects;

/**
 * 사용자·문제별 복습 상태. 첫 채점 때 만들어지고 이후 채점마다 갱신됩니다.
 * {@code version}으로 채점과 공동 복습 반영이 겹칠 때 낙관적 락 충돌을 감지합니다.
 */
@Entity
public class ReviewState extends BaseEntity {

    @Column(nullable = false)
    private Long userId;

    @Column(nullable = false)
    private Long questionId;

    @Column(nullable = false)
    private int step;

    @Column(nullable = false)
    private LocalDate nextReviewDate;

    @Column(nullable = false)
    private boolean lastConfidentWrong;

    @Version
    @Column(nullable = false)
    private Long version;

    protected ReviewState() {
    }

    private ReviewState(Long userId, Long questionId) {
        this.userId = Objects.requireNonNull(userId);
        this.questionId = Objects.requireNonNull(questionId);
    }

    /** 첫 채점 결과로 복습 상태를 만듭니다. 처음엔 0단계에서 시작해 채점을 반영합니다(O면 1단계). */
    public static ReviewState firstGrade(Long userId, Long questionId, GradeResult result,
            boolean confidentWrong, LocalDate gradedDate) {
        ReviewState state = new ReviewState(userId, questionId);
        state.applyGrade(result, confidentWrong, gradedDate);
        return state;
    }

    /** 채점 결과를 반영합니다: 단계, 다음 복습일(채점일 + 간격), 마지막 확신 오답 여부. */
    public void applyGrade(GradeResult result, boolean confidentWrong, LocalDate gradedDate) {
        this.step = ReviewIntervalPolicy.nextStep(this.step, result);
        this.nextReviewDate = ReviewIntervalPolicy.nextReviewDate(gradedDate, this.step);
        this.lastConfidentWrong = confidentWrong;
    }

    /**
     * 공동 복습: 다음 복습일을 {@code min(기존, latest)}로 당깁니다. 단계는 유지합니다.
     * +3일 같은 날짜 계산은 호출자 몫입니다.
     *
     * @return 다음 복습일이 실제로 바뀌었는지
     */
    public boolean pullForward(LocalDate latest) {
        Objects.requireNonNull(latest);
        if (latest.isBefore(nextReviewDate)) {
            this.nextReviewDate = latest;
            return true;
        }
        return false;
    }

    public Long getUserId() {
        return userId;
    }

    public Long getQuestionId() {
        return questionId;
    }

    public int getStep() {
        return step;
    }

    public LocalDate getNextReviewDate() {
        return nextReviewDate;
    }

    public boolean isLastConfidentWrong() {
        return lastConfidentWrong;
    }

    public Long getVersion() {
        return version;
    }
}
