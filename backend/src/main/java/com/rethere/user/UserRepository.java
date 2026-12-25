package com.rethere.user;

import java.time.Instant;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface UserRepository extends JpaRepository<User, Integer> {

    boolean existsByFriendCode(String friendCode);

    @Query(nativeQuery = true, value = "SELECT provider FROM user_logins WHERE user_id = :id ORDER BY provider")
    List<String> findProviders(Integer id);

    /** 이미 가입했으면 0을 돌려준다. 두 번 눌러 함께 들어와도 한 번만 된다. */
    @Modifying(clearAutomatically = true)
    @Query("UPDATE User u SET u.nickname = :nickname, u.friendCode = :friendCode, u.joinedAt = :now"
            + " WHERE u.id = :id AND u.joinedAt IS NULL")
    int join(Integer id, String nickname, String friendCode, Instant now);

    @Modifying
    @Query(nativeQuery = true, value = "INSERT INTO user_consents (user_id, item, agreed_at)"
            + " VALUES (:id, 'AGE_14', :now), (:id, 'TERMS', :now), (:id, 'PRIVACY', :now)")
    void saveConsents(Integer id, Instant now);
}
