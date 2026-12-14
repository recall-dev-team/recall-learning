package com.recall.study.domain;

import com.recall.global.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import java.util.Objects;

/**
 * 스터디. 스터디장은 {@link StudyMember#getRole()}로만 둡니다.
 *
 * <p>{@code inviteCode}는 DB 고유 제약으로 겹치지 않게 지킵니다. 코드는 {@link InviteCodeGenerator}가 만듭니다.
 */
@Entity
public class Study extends BaseEntity {

    @Column(nullable = false, length = 50)
    private String name;

    @Column(nullable = false, length = 6)
    private String inviteCode;

    protected Study() {
    }

    private Study(String name, String inviteCode) {
        this.name = Objects.requireNonNull(name);
        this.inviteCode = Objects.requireNonNull(inviteCode);
    }

    public static Study create(String name, String inviteCode) {
        return new Study(name, inviteCode);
    }

    public String getName() {
        return name;
    }

    public String getInviteCode() {
        return inviteCode;
    }
}
