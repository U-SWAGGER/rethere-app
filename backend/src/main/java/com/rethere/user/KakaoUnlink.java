package com.rethere.user;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.server.ResponseStatusException;

/**
 * 탈퇴하는 사람과 카카오의 연결을 끊는다. 토큰을 저장하지 않으므로 어드민 키로 부른다.
 * 이 키로 누구의 연결이든 끊을 수 있다. 키와 회원 번호는 로그와 오류에 남기지 않는다.
 * https://developers.kakao.com/docs/ko/kakaologin/rest-api
 */
@Component
class KakaoUnlink {

    private static final Logger log = LoggerFactory.getLogger(KakaoUnlink.class);
    private static final Pattern CODE = Pattern.compile("\"code\"\\s*:\\s*(-?\\d+)");
    /** 우리 앱과 연결되지 않은 사람이다. */
    private static final String NOT_LINKED = "-101";

    private final UserRepository users;
    private final String uri;
    private final String adminKey;
    private final RestClient http;

    KakaoUnlink(UserRepository users, @Value("${rethere.kakao-unlink-uri}") String uri,
            @Value("${rethere.kakao-admin-key}") String adminKey) {
        this.users = users;
        this.uri = uri;
        this.adminKey = adminKey;
        var factory = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build());
        factory.setReadTimeout(Duration.ofSeconds(5));
        this.http = RestClient.builder().requestFactory(factory).build();
    }

    /**
     * 카카오로 가입하지 않았으면 아무것도 하지 않는다. 끊지 못했으면 502다. 카카오의 답을 기다리므로 줄을 잠그기 전에 부른다.
     * 이미 끊긴 사람은 끊은 것으로 본다. 끊은 뒤에 탈퇴가 멈췄으면 다시 눌렀을 때 여기로 온다.
     */
    void unlink(int userId) {
        for (String memberId : users.findKakaoIds(userId)) {
            if (adminKey.isBlank()) {
                log.warn("KAKAO_ADMIN_KEY가 없어서 카카오 연결을 끊지 않고 탈퇴한다");
                return;
            }
            var form = new LinkedMultiValueMap<String, String>();
            form.add("target_id_type", "user_id");
            form.add("target_id", memberId);
            try {
                http.post().uri(uri).header(HttpHeaders.AUTHORIZATION, "KakaoAK " + adminKey)
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED).body(form).retrieve().toBodilessEntity();
            } catch (RestClientResponseException e) {
                Matcher body = CODE.matcher(e.getResponseBodyAsString());
                String code = body.find() ? body.group(1) : "없음";
                if (!code.equals(NOT_LINKED)) {
                    throw failed("상태 " + e.getStatusCode().value() + ", 코드 " + code);
                }
            } catch (RestClientException e) {
                throw failed("답을 받지 못했다");
            }
        }
    }

    private static ResponseStatusException failed(String why) {
        log.warn("카카오 연결을 끊지 못해서 탈퇴를 멈췄다: {}", why);
        return new ResponseStatusException(HttpStatus.BAD_GATEWAY, "카카오 연결을 끊지 못했다");
    }
}
