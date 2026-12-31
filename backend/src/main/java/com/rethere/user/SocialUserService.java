package com.rethere.user;

import java.util.Locale;
import java.util.Map;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserRequest;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.userinfo.DefaultOAuth2UserService;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserRequest;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.oidc.OidcUserInfo;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.oauth2.core.user.DefaultOAuth2User;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.stereotype.Service;

/**
 * 로그인 회사의 회원 번호로 우리 사용자를 찾고, 처음이면 만든다.
 * 회사가 다르면 다른 사람으로 본다. 이메일은 받지 않으므로 같은 사람인지 짐작해서 합치지 않는다.
 * 돌려주는 사용자의 이름은 우리 번호다. CurrentUser가 이것을 읽는다.
 */
@Service
class SocialUserService extends DefaultOAuth2UserService {

    private static final String ID = "id";

    private final UserRepository users;

    SocialUserService(UserRepository users) {
        this.users = users;
    }

    /** 카카오와 네이버. 회사가 준 응답은 버리고 우리 번호만 세션에 둔다. */
    @Override
    public OAuth2User loadUser(OAuth2UserRequest request) {
        Map<String, Object> answer = super.loadUser(request).getAttributes();
        // 네이버는 {"response": {"id": ...}}, 카카오는 {"id": ...}로 준다
        Object memberId = answer.get("response") instanceof Map<?, ?> naver ? naver.get(ID) : answer.get(ID);
        return new DefaultOAuth2User(AuthorityUtils.NO_AUTHORITIES,
                Map.of(ID, findOrCreate(request.getClientRegistration(), memberId)), ID);
    }

    /** 구글. 회원 번호는 서명을 확인한 ID 토큰에 있어서 더 물어볼 것이 없다. */
    OidcUser loadGoogleUser(OidcUserRequest request) {
        Integer id = findOrCreate(request.getClientRegistration(), request.getIdToken().getSubject());
        return new DefaultOidcUser(AuthorityUtils.NO_AUTHORITIES, request.getIdToken(),
                new OidcUserInfo(Map.of(ID, id)), ID);
    }

    private Integer findOrCreate(ClientRegistration company, Object memberId) {
        // 번호가 없을 때 넘어가면 번호 없는 사람이 모두 한 계정이 된다
        if (memberId == null || memberId.toString().isBlank()) {
            throw new OAuth2AuthenticationException("missing_member_id");
        }
        String provider = company.getRegistrationId().toUpperCase(Locale.ROOT);
        Integer id = users.findIdByLogin(provider, memberId.toString())
                .orElseGet(() -> users.createWithLogin(provider, memberId.toString()));
        // 정지한 사람도 카카오에 다시 연결됐으므로 비운다
        users.clearUnlinked(id);
        if (users.findById(id).filter(User::isBlocked).isPresent()) {
            throw new BlockedException(id);
        }
        return id;
    }
}
