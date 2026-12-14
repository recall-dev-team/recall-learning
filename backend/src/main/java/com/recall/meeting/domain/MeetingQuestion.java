package com.recall.meeting.domain;

import com.recall.global.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import java.util.Objects;

/**
 * 모임의 학습 범위에 든 문제 한 줄입니다. {@code orderNo}는 범위 안 순서(1부터)이고, 문제집 안 번호가 아닙니다.
 *
 * <p>{@link Meeting}이 컬렉션으로 들고 있지 않고 {@link MeetingQuestionRepository}로 따로 저장·삭제합니다.
 * 범위를 통째로 바꿀 때 컬렉션 교체에 맡기면 Hibernate가 INSERT를 DELETE보다 먼저 보내 고유 제약
 * (question_id), (meeting_id, order_no)에 걸리기 때문에, 지우고 → flush → 넣는 순서를 서비스 코드에 드러냅니다.
 */
@Entity
public class MeetingQuestion extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "meeting_id", nullable = false)
    private Meeting meeting;

    @Column(nullable = false)
    private Long questionId;

    @Column(nullable = false)
    private Integer orderNo;

    protected MeetingQuestion() {
    }

    private MeetingQuestion(Meeting meeting, Long questionId, Integer orderNo) {
        this.meeting = Objects.requireNonNull(meeting);
        this.questionId = Objects.requireNonNull(questionId);
        this.orderNo = Objects.requireNonNull(orderNo);
    }

    public static MeetingQuestion create(Meeting meeting, Long questionId, int orderNo) {
        return new MeetingQuestion(meeting, questionId, orderNo);
    }

    public Meeting getMeeting() {
        return meeting;
    }

    public Long getQuestionId() {
        return questionId;
    }

    public Integer getOrderNo() {
        return orderNo;
    }
}
