package com.rethere.user;

import com.rethere.global.access.AdminAccess;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.Collection;
import java.util.Map;
import java.util.Objects;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.HandlerMapping;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * 관리자의 접속 기록 (docs/22 6장). /api/admin의 요청은 컨트롤러가 일하기 전에 남긴다. 남기지 못하면 500이고 아무 일도 하지 않는다.
 * 주소에 {userId}가 있으면 그 회원도 함께 적는다. 답에 회원이 나오는 API는 {@link AdminAccess#members}를 부른다.
 * 로그인과 로그아웃은 SecurityConfig가 부른다.
 */
@Component
class AdminAccessLog implements AdminAccess, HandlerInterceptor {

    private static final String ACCESS = AdminAccessLog.class.getName();

    private final JdbcClient jdbc;
    private final CurrentUser currentUser;
    // 지금 처리하는 요청을 가리킨다
    private final HttpServletRequest request;

    AdminAccessLog(JdbcClient jdbc, CurrentUser currentUser, HttpServletRequest request) {
        this.jdbc = jdbc;
        this.currentUser = currentUser;
        this.request = request;
    }

    private record Access(int admin, Instant at, String ip, String action) {
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        // 없는 주소는 컨트롤러가 없고 답에도 아무것도 없다
        if (handler instanceof HandlerMethod) {
            Access access = access(currentUser.get(), request, request.getMethod() + " "
                    + request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE));
            request.setAttribute(ACCESS, access);
            save(access, memberInPath(request));
        }
        return true;
    }

    @Override
    public void members(Collection<Integer> ids) {
        if (!(request.getAttribute(ACCESS) instanceof Access access)) {
            throw new IllegalStateException("관리자 API에서만 부른다");
        }
        ids.stream().filter(Objects::nonNull).distinct().sorted().forEach(id -> save(access, id));
    }

    /** 관리자가 아니면 남기지 않는다. */
    void login(HttpServletRequest request) {
        session(request, "로그인");
    }

    /** 세션을 지우기 전에 부른다. 시간이 지나 저절로 끝난 로그인은 알 수 없다. */
    void logout(HttpServletRequest request) {
        session(request, "로그아웃");
    }

    private void session(HttpServletRequest request, String action) {
        currentUser.find().filter(User::isAdmin).ifPresent(admin -> save(access(admin, request, action), null));
    }

    private static Access access(User admin, HttpServletRequest request, String action) {
        // DB는 마이크로초까지만 둔다. IP는 배포용 구성에서 Caddy가 알려 준 사용자의 것이다
        return new Access(admin.getId(), Instant.now().truncatedTo(ChronoUnit.MICROS), request.getRemoteAddr(), action);
    }

    private static Integer memberInPath(HttpServletRequest request) {
        Object id = request.getAttribute(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE) instanceof Map<?, ?> path
                ? path.get("userId") : null;
        try {
            return id == null ? null : Integer.valueOf(id.toString());
        } catch (NumberFormatException e) {
            // 번호가 아니면 컨트롤러가 400으로 막는다
            return null;
        }
    }

    private void save(Access access, Integer member) {
        jdbc.sql("INSERT INTO admin_access_logs (admin_id, accessed_at, ip, action, member_id) VALUES (?, ?, ?, ?, ?)")
                .params(Arrays.asList(access.admin(), access.at().atOffset(ZoneOffset.UTC), access.ip(),
                        access.action(), member)).update();
    }

    @Configuration
    static class Config implements WebMvcConfigurer {

        private final AdminAccessLog log;

        Config(AdminAccessLog log) {
            this.log = log;
        }

        @Override
        public void addInterceptors(InterceptorRegistry registry) {
            registry.addInterceptor(log).addPathPatterns("/api/admin/**");
        }
    }
}
