package com.rethere.user;

import java.util.Locale;
import java.util.Map;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.oauth2.client.userinfo.DefaultOAuth2UserService;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserRequest;
import org.springframework.security.oauth2.core.user.DefaultOAuth2User;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.stereotype.Service;

/** 로그인 회사의 회원 번호로 우리 사용자를 찾고, 처음이면 만든다. */
@Service
class SocialUserService extends DefaultOAuth2UserService {

    private final UserRepository users;

    SocialUserService(UserRepository users) {
        this.users = users;
    }

    @Override
    public OAuth2User loadUser(OAuth2UserRequest request) {
        String provider = request.getClientRegistration().getRegistrationId().toUpperCase(Locale.ROOT);
        String providerUserId = super.loadUser(request).getName();
        Integer id = users.findIdByLogin(provider, providerUserId)
                .orElseGet(() -> users.createWithLogin(provider, providerUserId));
        // 회사가 준 응답은 버리고 우리 번호만 세션에 둔다. CurrentUser가 이 이름을 읽는다
        return new DefaultOAuth2User(AuthorityUtils.NO_AUTHORITIES, Map.of("id", id), "id");
    }
}
