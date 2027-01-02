package com.rethere.user;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

public interface UserRepository extends JpaRepository<User, Integer> {

    boolean existsByFriendCode(String friendCode);

    boolean existsByTag(String tag);

    @Query(nativeQuery = true, value = "SELECT user_id FROM user_logins"
            + " WHERE provider = :provider AND provider_user_id = :providerUserId")
    Optional<Integer> findIdByLogin(String provider, String providerUserId);

    /** 사용자와 로그인 수단을 한 번에 만든다. 하나만 남는 일이 없다. */
    @Transactional
    @Query(nativeQuery = true, value = "WITH created AS (INSERT INTO users DEFAULT VALUES RETURNING id)"
            + " INSERT INTO user_logins (provider, provider_user_id, user_id)"
            + " SELECT :provider, :providerUserId, id FROM created RETURNING user_id")
    Integer createWithLogin(String provider, String providerUserId);

    @Query(nativeQuery = true, value = "SELECT provider FROM user_logins WHERE user_id = :id ORDER BY provider")
    List<String> findProviders(Integer id);

    @Query(nativeQuery = true, value = "SELECT provider_user_id FROM user_logins"
            + " WHERE user_id = :id AND provider = 'KAKAO'")
    List<String> findKakaoIds(Integer id);

    /** 카카오에서 연결을 끊었다. 이미 적었으면 처음 때를 둔다. 다른 회사로도 로그인할 수 있으면 적지 않는다. */
    @Transactional
    @Modifying
    @Query(nativeQuery = true, value = "UPDATE users u SET unlinked_at = now() FROM user_logins l"
            + " WHERE l.user_id = u.id AND l.provider = 'KAKAO' AND l.provider_user_id = :kakaoId AND u.unlinked_at IS NULL"
            + " AND NOT EXISTS (SELECT 1 FROM user_logins o WHERE o.user_id = u.id AND o.provider <> 'KAKAO')")
    void markUnlinked(String kakaoId);

    @Transactional
    @Modifying(clearAutomatically = true)
    @Query(nativeQuery = true, value = "UPDATE users SET unlinked_at = NULL WHERE id = :id AND unlinked_at IS NOT NULL")
    void clearUnlinked(Integer id);

    /** 이미 가입했으면 0을 돌려준다. 두 번 눌러 함께 들어와도 한 번만 된다. */
    @Modifying(clearAutomatically = true)
    @Query("UPDATE User u SET u.nickname = :nickname, u.friendCode = :friendCode, u.tag = :tag,"
            + " u.joinedAt = :now WHERE u.id = :id AND u.joinedAt IS NULL")
    int join(Integer id, String nickname, String friendCode, String tag, Instant now);

    @Transactional
    @Modifying(clearAutomatically = true)
    @Query("UPDATE User u SET u.nickname = :nickname WHERE u.id = :id")
    void rename(Integer id, String nickname);

    @Modifying
    @Query(nativeQuery = true, value = "INSERT INTO user_consents (user_id, item, agreed_at)"
            + " VALUES (:id, 'AGE_14', :now), (:id, 'TERMS', :now), (:id, 'PRIVACY', :now)")
    void saveConsents(Integer id, Instant now);

    /** 한국 시각으로 이번 주에 그 채널로 가입한 수에 1을 더한다. */
    @Modifying
    @Query(nativeQuery = true, value = "INSERT INTO signup_counts AS c (week, channel, signups)"
            + " VALUES (CAST(date_trunc('week', now() AT TIME ZONE 'Asia/Seoul') AS date), :channel, 1)"
            + " ON CONFLICT (week, channel) DO UPDATE SET signups = c.signups + 1")
    void countSignup(String channel);

    @Query(nativeQuery = true, value = "SELECT EXISTS (SELECT 1 FROM user_consents"
            + " WHERE user_id = :id AND item = 'NAVER_MAP')")
    boolean hasMapConsent(Integer id);

    /** 이미 동의했으면 처음 동의한 때를 그대로 둔다. */
    @Transactional
    @Modifying
    @Query(nativeQuery = true, value = "INSERT INTO user_consents (user_id, item, agreed_at)"
            + " VALUES (:id, 'NAVER_MAP', :now) ON CONFLICT DO NOTHING")
    void saveMapConsent(Integer id, Instant now);

    @Transactional
    @Modifying
    @Query(nativeQuery = true, value = "DELETE FROM user_consents WHERE user_id = :id AND item = 'NAVER_MAP'")
    void deleteMapConsent(Integer id);

    @Query(nativeQuery = true, value = "SELECT EXISTS (SELECT 1 FROM user_consents"
            + " WHERE user_id = :id AND item = 'USAGE')")
    boolean hasUsageConsent(Integer id);

    /** 이미 동의했으면 처음 동의한 때를 그대로 둔다. */
    @Transactional
    @Modifying
    @Query(nativeQuery = true, value = "INSERT INTO user_consents (user_id, item, agreed_at)"
            + " VALUES (:id, 'USAGE', :now) ON CONFLICT DO NOTHING")
    void saveUsageConsent(Integer id, Instant now);

    @Transactional
    @Modifying
    @Query(nativeQuery = true, value = "DELETE FROM user_consents WHERE user_id = :id AND item = 'USAGE'")
    void deleteUsageConsent(Integer id);
}
