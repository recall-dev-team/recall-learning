package com.recall.problemset.domain;

import com.recall.global.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import java.util.Objects;

/**
 * 스터디 보관함에 올린 문제집입니다 (docs/ERD.md).
 *
 * <p>MVP에서 문제집은 올린 스터디 하나에만 속하므로 {@code studyId}로 둡니다. 스터디와 올린 사람은 다른 도메인이라 id(Long)만
 * 저장합니다 (docs/DOMAIN_RULES.md "문제집", docs/CONVENTIONS.md "계층").
 *
 * <p>{@code inUse}는 이 문제집의 문제가 모임 범위에 쓰였는지 표시합니다. meeting이 {@code ProblemSetWriter}로 켜고 끕니다.
 */
@Entity
public class ProblemSet extends BaseEntity {

    @Column(nullable = false)
    private Long studyId;

    @Column(nullable = false)
    private Long uploaderId;

    @Column(nullable = false, length = 100)
    private String title;

    @Column(nullable = false)
    private boolean inUse;

    protected ProblemSet() {
    }

    private ProblemSet(Long studyId, Long uploaderId, String title) {
        this.studyId = Objects.requireNonNull(studyId);
        this.uploaderId = Objects.requireNonNull(uploaderId);
        this.title = Objects.requireNonNull(title);
        this.inUse = false;
    }

    public static ProblemSet create(Long studyId, Long uploaderId, String title) {
        return new ProblemSet(studyId, uploaderId, title);
    }

    public void markInUse() {
        this.inUse = true;
    }

    public void unmarkInUse() {
        this.inUse = false;
    }

    public Long getStudyId() {
        return studyId;
    }

    public Long getUploaderId() {
        return uploaderId;
    }

    public String getTitle() {
        return title;
    }

    public boolean isInUse() {
        return inUse;
    }
}
