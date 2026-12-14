package com.recall.problemset.domain;

import com.recall.global.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import java.util.Objects;

/**
 * 문제집 안의 문제 하나입니다 (docs/ERD.md §3.1).
 *
 * <p>{@code criterion}은 <b>현재</b> O 기준입니다. 모임 토론에서 기준이 바뀌면 meeting이 {@code QuestionWriter}로 바꾸고,
 * 바뀌기 전 기준은 meeting의 안건 기록과 learning의 풀이 기록(제출 당시 기준)에 남습니다.
 */
@Entity
public class Question extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "problem_set_id", nullable = false)
    private ProblemSet problemSet;

    /** 문제집 안 순서. 1부터 시작하고, 문제집 안에서 겹치지 않습니다(고유 제약). */
    @Column(nullable = false)
    private int orderNo;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String content;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String modelAnswer;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String criterion;

    protected Question() {
    }

    private Question(ProblemSet problemSet, int orderNo, String content, String modelAnswer, String criterion) {
        this.problemSet = Objects.requireNonNull(problemSet);
        this.orderNo = orderNo;
        this.content = Objects.requireNonNull(content);
        this.modelAnswer = Objects.requireNonNull(modelAnswer);
        this.criterion = Objects.requireNonNull(criterion);
    }

    public static Question create(ProblemSet problemSet, int orderNo, String content, String modelAnswer,
                                  String criterion) {
        return new Question(problemSet, orderNo, content, modelAnswer, criterion);
    }

    /** 현재 O 기준을 바꿉니다. 모임 토론의 기준 변경에서만 부릅니다. */
    public void changeCriterion(String newCriterion) {
        this.criterion = Objects.requireNonNull(newCriterion);
    }

    public ProblemSet getProblemSet() {
        return problemSet;
    }

    public int getOrderNo() {
        return orderNo;
    }

    public String getContent() {
        return content;
    }

    public String getModelAnswer() {
        return modelAnswer;
    }

    public String getCriterion() {
        return criterion;
    }
}
