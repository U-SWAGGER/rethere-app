package com.rethere.user;

import jakarta.servlet.DispatcherType;
import java.util.function.Predicate;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.authorization.AuthorizationManager;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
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

    // 로그인 없이 보는 것. 여기에 적은 주소는 누구나 부른다
    private static final String[] PUBLIC_GET = {
        "/api/works", "/api/works/*",
        "/api/places", "/api/places/*", "/api/places/*/nearby", "/api/places/*/reviews", "/api/places/*/parking",
        "/api/map/pins", "/api/search",
        "/api/shared/*", "/api/invites/*", "/api/logs/*",
    };

    @Bean
    SecurityFilterChain security(HttpSecurity http, CurrentUser currentUser) throws Exception {
        return http
                .authorizeHttpRequests(requests -> requests
                        // 404나 500을 만드는 내부 이동까지 막으면 모두 401로 바뀐다
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .requestMatchers("/actuator/health").permitAll()
                        .requestMatchers(HttpMethod.GET, PUBLIC_GET).permitAll()
                        // 가입을 끝내지 않은 사람도 부르는 것은 이 둘뿐이다
                        .requestMatchers(HttpMethod.GET, "/api/me").access(only(currentUser, user -> true))
                        .requestMatchers(HttpMethod.POST, "/api/signup").access(only(currentUser, user -> true))
                        .requestMatchers("/api/admin/**").access(only(currentUser, User::isAdmin))
                        .requestMatchers("/api/**").access(only(currentUser, User::isJoined))
                        .anyRequest().denyAll())
                // 화면은 XSRF-TOKEN 쿠키의 값을 X-XSRF-TOKEN 머리말에 넣어 보낸다. GET에는 필요 없다
                .csrf(csrf -> csrf.spa())
                .logout(logout -> logout
                        .logoutUrl("/api/logout")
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
