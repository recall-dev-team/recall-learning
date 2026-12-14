package com.recall.user.domain;

import com.recall.global.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.LocalDateTime;

/**
 * 회원입니다 (docs/DOMAIN_RULES.md "회원"). 사용자를 찾는 기준은 (provider, providerId)이고, 이메일은 쓰지 않습니다.
 *
 * <p>{@code user}가 MySQL 예약어라 테이블 이름은 {@code users}입니다.
 */
@Entity
@Table(name = "users")
public class User extends BaseEntity {

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Provider provider;

    @Column(nullable = false, length = 100)
    private String providerId;

    private String email;

    @Column(nullable = false, length = 20)
    private String nickname;

    @Column(nullable = false)
    private LocalDateTime lastLoginAt;

    protected User() {
    }

    private User(Provider provider, String providerId, String email, String nickname, LocalDateTime lastLoginAt) {
        this.provider = provider;
        this.providerId = providerId;
        this.email = email;
        this.nickname = nickname;
        this.lastLoginAt = lastLoginAt;
    }

    /** 처음 로그인(=가입)한 사용자를 만듭니다. */
    public static User create(Provider provider, String providerId, String email, String nickname, LocalDateTime now) {
        return new User(provider, providerId, email, nickname, now);
    }

    /** 소셜 로그인할 때마다 제공자가 준 이메일로 바꿉니다. 닉네임은 바꾸지 않습니다 (docs/DOMAIN_RULES.md "회원"). */
    public void updateEmail(String email) {
        this.email = email;
    }

    /** 로그인할 때마다 마지막 로그인 시각을 남깁니다. */
    public void recordLogin(LocalDateTime now) {
        this.lastLoginAt = now;
    }

    public Provider getProvider() {
        return provider;
    }

    public String getProviderId() {
        return providerId;
    }

    public String getEmail() {
        return email;
    }

    public String getNickname() {
        return nickname;
    }

    public LocalDateTime getLastLoginAt() {
        return lastLoginAt;
    }
}
