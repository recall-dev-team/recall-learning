package com.recall.global.entity;

import jakarta.persistence.Column;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.MappedSuperclass;
import java.time.LocalDateTime;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

/**
 * 모든 Entity의 공통 필드 {@code id}, {@code createdAt}, {@code updatedAt}입니다 (docs/ERD.md §2).
 *
 * <p>{@code createdAt}, {@code updatedAt}은 기록용 시각이며 JPA Auditing이 채웁니다. 시각은
 * {@link com.recall.global.config.JpaAuditingConfig}가 주입된 {@code Clock}(Asia/Seoul)으로 만듭니다.
 * 서비스 규칙에 쓰는 시각(예: {@code completedAt})은 각 Entity에 따로 둡니다.
 *
 * <p>벌크 UPDATE(JPQL {@code update})는 {@code updatedAt}을 바꾸지 않으므로 쿼리에 직접 넣습니다.
 */
@MappedSuperclass
@EntityListeners(AuditingEntityListener.class)
public abstract class BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @CreatedDate
    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @LastModifiedDate
    @Column(nullable = false)
    private LocalDateTime updatedAt;

    protected BaseEntity() {
    }

    public Long getId() {
        return id;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }
}
