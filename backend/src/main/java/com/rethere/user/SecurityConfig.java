package com.rethere.user;

import jakarta.servlet.DispatcherType;
import java.util.Set;
import java.util.function.Predicate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.authorization.AuthorizationManager;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.logout.HttpStatusReturningLogoutSuccessHandler;
import org.springframework.security.web.savedrequest.NullRequestCache;

/**
 * 누가 어떤 API를 부를 수 있는지 여기 한 곳에서 정한다. 적지 않은 /api는 가입을 끝낸 사람만 부른다.
 * 로그인하지 않았으면 401, 로그인했지만 권한이 없으면 403이다.
 */
@Configuration
class SecurityConfig {

    private static final Logger log = LoggerFactory.getLogger(SecurityConfig.class);

    // 로그에 적는 로그인 오류. 회사가 주소로 보내는 OAuth 2.0의 코드와 Spring Security가 정한 코드다
    private static final Set<String> LOGIN_ERRORS = Set.of("access_denied", "invalid_request",
            "unauthorized_client", "unsupported_response_type", "invalid_scope", "server_error",
            "temporarily_unavailable", "invalid_client", "invalid_grant", "unsupported_grant_type", "invalid_token",
            "insufficient_scope", "authorization_request_not_found", "invalid_state_parameter",
            "invalid_redirect_uri", "client_registration_not_found", "invalid_token_response",
            "invalid_user_info_response", "missing_user_info_uri", "missing_user_name_attribute", "invalid_id_token",
            "invalid_nonce");

    // 로그인 없이 보는 것. 여기에 적은 주소는 누구나 부른다
    private static final String[] PUBLIC_GET = {
        "/api/works", "/api/works/*",
        "/api/places", "/api/places/*", "/api/places/*/nearby", "/api/places/*/reviews", "/api/places/*/parking",
        "/api/search",
        "/api/shared/*", "/api/logs/*", "/api/photos/*",
    };

    // 검색엔진도 읽는 화면(PageController). HEAD로 먼저 물어보는 곳이 있어서 함께 연다
    private static final String[] PAGES = {"/works", "/works/*", "/places/*", "/sitemap.xml"};

    @Bean
    SecurityFilterChain security(HttpSecurity http, CurrentUser currentUser, SocialUserService socialUsers,
            AdminAccessLog adminAccess) throws Exception {
        return http
                .authorizeHttpRequests(requests -> requests
                        // 404나 500을 만드는 내부 이동까지 막으면 모두 401로 바뀐다.
                        // ASYNC는 이미 허락한 연결(TripEvents)이 끝날 때 한 번 더 지나가는 것이다
                        .dispatcherTypeMatchers(DispatcherType.ERROR, DispatcherType.ASYNC).permitAll()
                        .requestMatchers("/actuator/health").permitAll()
                        .requestMatchers(HttpMethod.GET, PUBLIC_GET).permitAll()
                        .requestMatchers(HttpMethod.GET, PAGES).permitAll()
                        .requestMatchers(HttpMethod.HEAD, PAGES).permitAll()
                        // 카카오의 서버가 부른다. 카카오인지는 컨트롤러가 키로 확인한다
                        .requestMatchers(HttpMethod.POST, KakaoWebhookController.PATH).permitAll()
                        // 가입을 끝내지 않은 사람도 부르는 것은 이 둘뿐이다
                        .requestMatchers(HttpMethod.GET, "/api/me").access(only(currentUser, user -> true))
                        .requestMatchers(HttpMethod.POST, "/api/signup").access(only(currentUser, user -> true))
                        .requestMatchers("/api/admin/**").access(only(currentUser, User::isAdmin))
                        .requestMatchers("/api/**").access(only(currentUser, User::isJoined))
                        .anyRequest().denyAll())
                // /api/login/kakao로 가면 카카오로 보내고, 카카오는 /api/login/callback/kakao로 돌려보낸다. 네이버, 구글도 같다.
                // 그다음은 늘 /login/done이다. 보던 화면은 브라우저가 기억하므로 서버는 돌아갈 주소를 받지 않는다
                .oauth2Login(login -> login
                        .authorizationEndpoint(start -> start.baseUri("/api/login"))
                        .redirectionEndpoint(callback -> callback.baseUri("/api/login/callback/*"))
                        .userInfoEndpoint(info -> info
                                .userService(socialUsers)
                                .oidcUserService(socialUsers::loadGoogleUser))
                        .successHandler((request, response, user) -> {
                            adminAccess.login(request);
                            response.sendRedirect("/login/done");
                        })
                        .failureHandler((request, response, error) -> {
                            if (error instanceof BlockedException blocked) {
                                // 이름은 겹칠 수 있어서, 문의할 때 알려 줄 계정 번호를 본인에게 보여준다
                                response.sendRedirect("/login/done?failed=blocked&account=" + blocked.userId());
                                return;
                            }
                            // 오류 종류만 남긴다. 주소로 받은 값이라 아는 것이 아니면 적지 않는다
                            String code = error instanceof OAuth2AuthenticationException e
                                    ? LOGIN_ERRORS.contains(e.getError().getErrorCode()) ? e.getError().getErrorCode() : "other"
                                    : error.getClass().getSimpleName();
                            // 세 회사 모두 사용자가 취소하면 access_denied를 보낸다
                            boolean cancelled = code.equals("access_denied");
                            if (!cancelled) {
                                log.warn("로그인 실패: {}", code);
                            }
                            response.sendRedirect("/login/done?failed" + (cancelled ? "=cancelled" : ""));
                        }))
                // 화면은 XSRF-TOKEN 쿠키의 값을 X-XSRF-TOKEN 머리말에 넣어 보낸다. GET에는 필요 없다
                .csrf(csrf -> csrf.spa().ignoringRequestMatchers(KakaoWebhookController.PATH))
                .logout(logout -> logout
                        .logoutUrl("/api/logout")
                        .addLogoutHandler((request, response, user) -> adminAccess.logout(request))
                        .deleteCookies("JSESSIONID")
                        .logoutSuccessHandler(new HttpStatusReturningLogoutSuccessHandler(HttpStatus.NO_CONTENT)))
                .exceptionHandling(errors -> errors
                        .authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)))
                // 거절한 요청을 기억하려고 로그인하지 않은 사람의 세션을 만들지 않는다
                .requestCache(cache -> cache.requestCache(new NullRequestCache()))
                .build();
    }

    private static AuthorizationManager<RequestAuthorizationContext> only(CurrentUser currentUser, Predicate<User> rule) {
        return (login, request) -> new AuthorizationDecision(rule.test(currentUser.get()));
    }
}
