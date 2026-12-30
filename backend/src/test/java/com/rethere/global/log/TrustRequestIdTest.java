package com.rethere.global.log;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

/** Caddy가 준 요청 번호를 언제 믿는지 본다. 끈 채로 앱을 켰을 때는 RequestLogFilterTest가 본다. */
class TrustRequestIdTest {

    private static final String FROM_CADDY = "123e4567-e89b-42d3-a456-426614174000";

    @Test
    void 켜면_Caddy가_준_번호를_쓴다() throws Exception {
        assertThat(answered(true, FROM_CADDY)).isEqualTo(FROM_CADDY);
    }

    @Test
    void 끄면_모양이_맞아도_새로_만든다() throws Exception {
        assertThat(answered(false, FROM_CADDY)).isNotEqualTo(FROM_CADDY).matches("[0-9a-f-]{36}");
    }

    @Test
    void 켜도_없거나_여러_개면_새로_만든다() throws Exception {
        assertThat(answered(true)).matches("[0-9a-f-]{36}");
        assertThat(answered(true, FROM_CADDY, FROM_CADDY)).isNotEqualTo(FROM_CADDY).matches("[0-9a-f-]{36}");
        assertThat(answered(true, FROM_CADDY, "지어낸 글")).isNotEqualTo(FROM_CADDY).matches("[0-9a-f-]{36}");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "1-1-1-1-1", "지어낸 글", "123E4567-E89B-42D3-A456-426614174000",
        FROM_CADDY + "0", FROM_CADDY + "\n", FROM_CADDY + ", " + FROM_CADDY, "{" + FROM_CADDY + "}",
        "123e4567e89b42d3a456426614174000", "123e4567-e89b-42d3-a456-42661417400g"})
    void 켜도_UUID_모양이_아니면_새로_만든다(String sent) throws Exception {
        assertThat(answered(true, sent)).isNotEqualTo(sent).isNotEqualTo(FROM_CADDY).matches("[0-9a-f-]{36}");
    }

    private static String answered(boolean trust, String... sent) throws Exception {
        var request = new MockHttpServletRequest("GET", "/");
        for (String value : sent) {
            request.addHeader(RequestLogFilter.HEADER, value);
        }
        var response = new MockHttpServletResponse();
        new RequestLogFilter(trust).doFilter(request, response, new MockFilterChain());
        assertThat(response.getHeaders(RequestLogFilter.HEADER)).hasSize(1);
        return response.getHeader(RequestLogFilter.HEADER);
    }
}
