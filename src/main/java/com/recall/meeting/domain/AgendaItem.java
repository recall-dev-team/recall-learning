package com.recall.meeting.domain;

import com.recall.global.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Objects;

/**
 * 모임의 안건 하나입니다. 확정할 때의 첫 풀이 통계(스냅샷)와 토론 결과를 남깁니다.
 *
 * <p>다시 확정하면 결과가 없는 안건만 스냅샷을 새로 만들고, 결과가 있는 안건은 바꾸지 않습니다. 학습 전에 확정한 안건도 회의 전에
 * 숫자를 채울 수 있게 하면서, 토론한 안건은 회의에서 본 숫자를 기록으로 남기려는 것입니다.
 *
 * <p>{@code criterionBefore}·{@code criterionAfter}는 토론 결과로 O 기준을 바꿨을 때만 채웁니다. {@code criterionBefore}는
 * 이 안건에서 처음 바꾸기 전의 기준이라, 결과를 다시 저장해도 그대로입니다. 이 둘이 O 기준 변경 이력입니다.
 */
@Entity
public class AgendaItem extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "meeting_id", nullable = false)
    private Meeting meeting;

    @Column(nullable = false)
    private Long questionId;

    @Column(nullable = false)
    private Integer snapshotFirstAttempts;

    @Column(nullable = false, precision = 5, scale = 4)
    private BigDecimal snapshotCorrectRate;

    @Column(nullable = false)
    private Integer snapshotConfidentWrong;

    @Convert(converter = CandidateReasonsConverter.class)
    @Column(nullable = false, length = 100)
    private List<CandidateReason> snapshotReasons;

    @Column(columnDefinition = "TEXT")
    private String conclusion;

    @Column(columnDefinition = "TEXT")
    private String criterionBefore;

    @Column(columnDefinition = "TEXT")
    private String criterionAfter;

    protected AgendaItem() {
    }

    private AgendaItem(Meeting meeting, Long questionId, int firstAttempts, double correctRate, int confidentWrong,
                       List<CandidateReason> reasons) {
        this.meeting = Objects.requireNonNull(meeting);
        this.questionId = Objects.requireNonNull(questionId);
        applySnapshot(firstAttempts, correctRate, confidentWrong, reasons);
    }

    /** 확정하는 순간의 통계로 안건을 만듭니다. */
    public static AgendaItem create(Meeting meeting, Long questionId, int firstAttempts, double correctRate,
                                    int confidentWrong, List<CandidateReason> reasons) {
        return new AgendaItem(meeting, questionId, firstAttempts, correctRate, confidentWrong, reasons);
    }

    /**
     * 다시 확정하는 순간의 통계로 스냅샷을 바꿉니다.
     *
     * @throws IllegalStateException 토론 결과가 있으면. 회의에서 본 숫자는 바꾸지 않습니다
     */
    public void refreshSnapshot(int firstAttempts, double correctRate, int confidentWrong,
                                List<CandidateReason> reasons) {
        if (hasResult()) {
            throw new IllegalStateException("토론 결과가 있는 안건의 스냅샷은 바꾸지 않습니다.");
        }
        applySnapshot(firstAttempts, correctRate, confidentWrong, reasons);
    }

    private void applySnapshot(int firstAttempts, double correctRate, int confidentWrong,
                               List<CandidateReason> reasons) {
        this.snapshotFirstAttempts = firstAttempts;
        // 열이 DECIMAL(5,4)라 넷째 자리로 맞춘다
        this.snapshotCorrectRate = BigDecimal.valueOf(correctRate).setScale(4, RoundingMode.HALF_UP);
        this.snapshotConfidentWrong = confidentWrong;
        this.snapshotReasons = List.copyOf(reasons);
    }

    /**
     * 토론 결과를 통째로 바꿉니다. 기준을 바꿨으면 {@code criterionBefore}(처음 기준)와 {@code criterionAfter}를 채우고,
     * 아니면 둘 다 비웁니다. 문제의 O 기준 자체는 서비스가 problemset 계약으로 바꿉니다.
     *
     * @param originalCriterion 이 안건에서 바꾸기 전의 기준({@link #originalCriterion(String)})
     * @param newCriterion      바꾼 기준. 바꾸지 않으면 null
     */
    public void recordResult(String conclusion, String originalCriterion, String newCriterion) {
        this.conclusion = Objects.requireNonNull(conclusion);
        this.criterionBefore = newCriterion == null ? null : Objects.requireNonNull(originalCriterion);
        this.criterionAfter = newCriterion;
    }

    /** 이 안건에서 기준을 바꾸기 전의 기준. 바꾼 적이 없으면 문제의 지금 기준입니다. */
    public String originalCriterion(String currentCriterion) {
        return criterionBefore != null ? criterionBefore : currentCriterion;
    }

    public boolean hasResult() {
        return conclusion != null;
    }

    public boolean isCriterionChanged() {
        return criterionAfter != null;
    }

    public Meeting getMeeting() {
        return meeting;
    }

    public Long getQuestionId() {
        return questionId;
    }

    public int getSnapshotFirstAttempts() {
        return snapshotFirstAttempts;
    }

    public double getSnapshotCorrectRate() {
        return snapshotCorrectRate.doubleValue();
    }

    public int getSnapshotConfidentWrong() {
        return snapshotConfidentWrong;
    }

    public List<CandidateReason> getSnapshotReasons() {
        return snapshotReasons;
    }

    public String getConclusion() {
        return conclusion;
    }

    public String getCriterionBefore() {
        return criterionBefore;
    }

    public String getCriterionAfter() {
        return criterionAfter;
    }
}
