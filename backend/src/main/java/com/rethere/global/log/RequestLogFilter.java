package com.rethere.global.log;

import jakarta.servlet.AsyncEvent;
import jakarta.servlet.AsyncListener;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.spi.LoggingEventBuilder;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerMapping;
import org.springframework.web.util.DisconnectedClientHelper;

/**
 * 요청마다 번호를 붙이고, 끝나면 한 줄을 남긴다. 칸의 뜻은 docs/22에 있다. Spring Security보다 먼저 돌아서 401과 403도 남긴다.
 *
 * <p>주소에는 보기 링크의 열쇠, 검색어, 로그인 코드가 들어 있다. <b>받은 주소와 머리말은 남기지 않고,</b> 우리가 코드에 적은
 * 주소의 틀(route)만 남긴다. 회원 번호와 IP도 남기지 않는다.
 *
 * <p>처리하지 못한 예외를 여기서 끝낸다. Tomcat까지 가면 예외의 글을 그대로 적기 때문이다. Tomcat의 다른 오류 기록은 끄지 않는다.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
class RequestLogFilter extends OncePerRequestFilter {

    static final String HEADER = "X-Request-Id";
    private static final String ENTRY = RequestLogFilter.class.getName() + ".entry";
    private static final String UNMATCHED = "unmatched";
    // 뒤의 것은 배포용 구성에서 Caddy와 Docker가 몇 초마다 부른다 (application.yaml)
    private static final Set<String> HEALTH = Set.of("/actuator/health", "/healthz");
    private static final Logger log = LoggerFactory.getLogger(RequestLogFilter.class);

    // UUID.fromString은 "1-1-1-1-1"도 받아 준다
    private static final Pattern REQUEST_ID = Pattern.compile("[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}");

    private final boolean trustRequestId;

    RequestLogFilter(@Value("${rethere.trust-request-id}") boolean trustRequestId) {
        this.trustRequestId = trustRequestId;
    }

    /** 요청 하나의 기록. 비동기 요청은 다른 스레드에서 끝난다. */
    private static final class Entry {
        private final String id;
        private final long startedAt = System.nanoTime();
        // 비동기 요청이 실패하면 Tomcat이 끝났다고 두 번 알리기도 한다
        private final AtomicBoolean finished = new AtomicBoolean();
        private volatile boolean aborted;
        private volatile boolean failed;
        private String method;
        private String route;
        private String feature;

        private Entry(String id) {
            this.id = id;
        }
    }

    @Override
    protected boolean shouldNotFilterAsyncDispatch() {
        return false;
    }

    @Override
    protected boolean shouldNotFilterErrorDispatch() {
        return false;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Entry entry = (Entry) request.getAttribute(ENTRY);
        boolean first = entry == null;
        if (first) {
            entry = new Entry(requestId(request));
            request.setAttribute(ENTRY, entry);
            response.setHeader(HEADER, entry.id);
        }
        try (RequestId.Scope scope = RequestId.open(entry.id)) {
            try {
                chain.doFilter(request, response);
            } catch (VirtualMachineError e) {
                throw e;
            } catch (Throwable e) {
                fail(entry, e, request, response);
            } finally {
                if (first) {
                    describe(entry, request);
                }
                if (request.isAsyncStarted()) {
                    // 다시 비동기로 바뀌면 앞에 붙인 것은 불리지 않는다. 그래서 매번 붙인다
                    request.getAsyncContext().addListener(new Finish(entry), request, response);
                } else if (first) {
                    finish(entry, response);
                }
            }
        }
    }

    /**
     * 밖에서 보낸 X-Request-Id를 믿으면 남의 번호를 흉내 내거나 아무 글이나 로그에 넣을 수 있다. Caddy가 늘 덮어쓰는
     * 배포용 구성에서만 읽고, 그때도 UUID 하나가 아니면 새로 만든다.
     */
    private String requestId(HttpServletRequest request) {
        if (trustRequestId) {
            List<String> sent = Collections.list(request.getHeaders(HEADER));
            if (sent.size() == 1 && REQUEST_ID.matcher(sent.getFirst()).matches()) {
                return sent.getFirst();
            }
        }
        return UUID.randomUUID().toString();
    }

    private static void fail(Entry entry, Throwable e, HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        if (DisconnectedClientHelper.isClientDisconnectedException(e)) {
            // 화면을 닫았다. 답을 받을 사람이 없고 고칠 것도 없다
            entry.aborted = true;
            return;
        }
        entry.failed = true;
        Throwable root = root(e);
        LoggingEventBuilder line = log.atError().setCause(e).addKeyValue("errorType", root.getClass().getName());
        String code = SafeStackTracePrinter.sqlState(root);
        if (code != null) {
            line = line.addKeyValue("errorCode", code);
        }
        line.log("처리하지 못한 예외");
        if (response.isCommitted()) {
            // 여기서 끝내면 보내다 만 답이 멀쩡해 보인다. 연결을 끊게 하되, 원래 예외는 넘기지 않는다
            throw new ServletException("답을 보내던 중에 실패했다");
        }
        if (request.getDispatcherType() == DispatcherType.ERROR) {
            response.setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
        } else {
            // 예외를 그대로 넘겼을 때와 같은 오류 화면으로 간다
            response.sendError(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
        }
    }

    /** 원인이 돌고 돌아도 끝나게 한다. */
    private static Throwable root(Throwable e) {
        Throwable root = e;
        for (int i = 0; i < 20 && root.getCause() != null; i++) {
            root = root.getCause();
        }
        return root;
    }

    private static void describe(Entry entry, HttpServletRequest request) {
        // 메서드도 보내는 사람이 아무 글이나 적을 수 있다
        HttpMethod method = HttpMethod.valueOf(request.getMethod());
        entry.method = List.of(HttpMethod.values()).contains(method) ? method.name() : "OTHER";
        Object pattern = request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE);
        if (pattern != null) {
            entry.route = pattern.toString();
            entry.feature = feature(request.getAttribute(HandlerMapping.BEST_MATCHING_HANDLER_ATTRIBUTE));
        } else {
            entry.route = securityRoute(request.getServletPath());
            entry.feature = entry.route.equals(UNMATCHED) ? "none" : "user";
        }
    }

    /** 컨트롤러까지 가지 않고 Spring Security가 처리하는 주소다 (SecurityConfig). 나머지는 무엇을 열었는지 적지 않는다. */
    private static String securityRoute(String path) {
        if (path.startsWith("/api/login/callback/")) {
            return "/api/login/callback/*";
        }
        if (path.startsWith("/api/login/")) {
            return "/api/login/*";
        }
        return path.equals("/api/logout") ? path : UNMATCHED;
    }

    /** com.rethere.trip의 컨트롤러가 처리했으면 trip이다. */
    private static String feature(Object handler) {
        if (handler instanceof HandlerMethod method) {
            String[] names = method.getBeanType().getPackageName().split("\\.");
            if (names.length > 2 && names[1].equals("rethere")) {
                return names[2];
            }
        }
        return "none";
    }

    private static void finish(Entry entry, HttpServletResponse response) {
        if (!entry.finished.compareAndSet(false, true)) {
            return;
        }
        int status = response.getStatus();
        if (HEALTH.contains(entry.route) && status < 400) {
            // 몇 초마다 물어봐서 다른 기록이 묻힌다. 상태가 나쁠 때는 남긴다
            return;
        }
        long millis = (System.nanoTime() - entry.startedAt) / 1_000_000;
        log.atInfo().addKeyValue("feature", entry.feature).addKeyValue("method", entry.method)
                .addKeyValue("route", entry.route).addKeyValue("status", status)
                .addKeyValue("result", result(entry, response, status)).addKeyValue("durationMs", millis)
                .log("{} {} {} {}ms", entry.method, entry.route, status, millis);
    }

    private static String result(Entry entry, HttpServletResponse response, int status) {
        if (entry.failed || status >= 500) {
            return "error";
        }
        String type = response.getContentType();
        if (type != null && type.startsWith(MediaType.TEXT_EVENT_STREAM_VALUE)) {
            return "stream";
        }
        if (entry.aborted) {
            return "aborted";
        }
        return status >= 400 ? "rejected" : "ok";
    }

    /** 비동기 요청이 끝날 때 한 번 남긴다. 실시간 연결은 화면을 닫을 때 끝난다. */
    private record Finish(Entry entry) implements AsyncListener {

        @Override
        public void onComplete(AsyncEvent event) {
            try (RequestId.Scope scope = RequestId.open(entry.id)) {
                finish(entry, (HttpServletResponse) event.getSuppliedResponse());
            }
        }

        @Override
        public void onTimeout(AsyncEvent event) {
        }

        @Override
        public void onError(AsyncEvent event) {
        }

        @Override
        public void onStartAsync(AsyncEvent event) {
        }
    }
}
