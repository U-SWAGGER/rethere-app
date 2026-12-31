package com.rethere.user;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "users")
public class User {

    public enum Role { USER, ADMIN }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    private String nickname;

    @Enumerated(EnumType.STRING)
    private Role role = Role.USER;

    private Instant joinedAt;

    private String friendCode;

    private String tag;

    private Instant blockedAt;

    private Instant unlinkedAt;

    protected User() {
    }

    public Integer getId() {
        return id;
    }

    /** 가입을 끝내기 전에는 null이다. */
    public String getNickname() {
        return nickname;
    }

    /** 가입을 끝내기 전에는 null이다. 본인에게만 보여준다. */
    public String getFriendCode() {
        return friendCode;
    }

    public boolean isJoined() {
        return joinedAt != null;
    }

    /** 관리자가 정지한 계정이다. */
    boolean isBlocked() {
        return blockedAt != null;
    }

    /** 카카오에서 연결을 끊었고 그 뒤로 로그인하지 않았다. */
    boolean isUnlinked() {
        return unlinkedAt != null;
    }

    public boolean isAdmin() {
        return isJoined() && role == Role.ADMIN;
    }
}
