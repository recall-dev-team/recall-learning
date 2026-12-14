package com.recall.learning.domain;

import com.recall.global.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import java.time.LocalDateTime;
import java.util.Objects;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * 한 번의 풀이. 제출 시각은 {@code createdAt}입니다.
 *
 * <p>{@code firstFlag}는 첫 풀이만 1, {@code openFlag}는 채점 전에만 1이고 나머지는 null입니다.
 * 두 값은 DB 고유 제약(user_id, question_id, flag)이 중복 제출을 막는 데 쓰입니다 (docs/ERD.md "고유 제약").
 */
@Entity
public class Attempt extends BaseEntity {

    @Column(nullable = false)
    private Long userId;

    @Column(nullable = false)
    private Long questionId;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String answer;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Confidence confidence;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String criterionSnapshot;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private AttemptStatus status;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(length = 1)
    private GradeResult result;

    private LocalDateTime gradedAt;

    private Byte firstFlag;

    private Byte openFlag;

    protected Attempt() {
    }

    private Attempt(Long userId, Long questionId, String answer, Confidence confidence,
            String criterionSnapshot, boolean first) {
        this.userId = Objects.requireNonNull(userId);
        this.questionId = Objects.requireNonNull(questionId);
        this.answer = Objects.requireNonNull(answer);
        this.confidence = Objects.requireNonNull(confidence);
        this.criterionSnapshot = Objects.requireNonNull(criterionSnapshot);
        this.status = AttemptStatus.SUBMITTED;
        this.firstFlag = first ? Byte.valueOf((byte) 1) : null;
        this.openFlag = 1;
    }

    /** 풀이를 제출합니다. {@code first}는 이 사용자의 그 문제 첫 풀이인지 여부입니다. */
    public static Attempt submit(Long userId, Long questionId, String answer, Confidence confidence,
            String criterionSnapshot, boolean first) {
        return new Attempt(userId, questionId, answer, confidence, criterionSnapshot, first);
    }

    /**
     * 채점합니다. result, gradedAt, status, openFlag만 바뀌고 firstFlag는 유지됩니다.
     *
     * @throws IllegalStateException 이미 채점된 풀이일 때 (사용자용 오류 변환은 서비스 몫)
     */
    public void grade(GradeResult result, LocalDateTime gradedAt) {
        if (status == AttemptStatus.GRADED) {
            throw new IllegalStateException("이미 채점된 풀이입니다: " + getId());
        }
        this.result = Objects.requireNonNull(result);
        this.gradedAt = Objects.requireNonNull(gradedAt);
        this.status = AttemptStatus.GRADED;
        this.openFlag = null;
    }

    /** 확신 오답: 확신했지만 틀린 경우. 채점 전에는 false입니다. */
    public boolean isConfidentWrong() {
        return confidence == Confidence.CONFIDENT && result == GradeResult.X;
    }

    public boolean isFirst() {
        return firstFlag != null;
    }

    public Long getUserId() {
        return userId;
    }

    public Long getQuestionId() {
        return questionId;
    }

    public String getAnswer() {
        return answer;
    }

    public Confidence getConfidence() {
        return confidence;
    }

    public String getCriterionSnapshot() {
        return criterionSnapshot;
    }

    public AttemptStatus getStatus() {
        return status;
    }

    public GradeResult getResult() {
        return result;
    }

    public LocalDateTime getGradedAt() {
        return gradedAt;
    }

    public Byte getFirstFlag() {
        return firstFlag;
    }

    public Byte getOpenFlag() {
        return openFlag;
    }
}
