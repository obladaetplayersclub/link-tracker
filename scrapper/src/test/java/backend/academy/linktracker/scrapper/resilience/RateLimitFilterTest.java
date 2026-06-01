package backend.academy.linktracker.scrapper.resilience;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import backend.academy.linktracker.scrapper.configuration.RateLimitFilter;
import backend.academy.linktracker.scrapper.properties.RateLimitProperties;
import jakarta.servlet.FilterChain;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletResponse;

class RateLimitFilterTest {

    @Test
    void overLimit_returns429() throws Exception {
        RateLimitProperties props = new RateLimitProperties();
        props.setCapacity(3);
        props.setRefillPeriod(Duration.ofMinutes(1));
        RateLimitFilter filter = new RateLimitFilter(props);

        HttpServletRequest request = mock(HttpServletRequest.class);
        when(request.getRemoteAddr()).thenReturn("10.0.0.1");
        FilterChain chain = mock(FilterChain.class);

        for (int i = 0; i < 3; i++) {
            MockHttpServletResponse response = new MockHttpServletResponse();
            filter.doFilter(request, response, chain);
            assertThat(response.getStatus())
                    .as("within limit, attempt %d", i + 1)
                    .isEqualTo(200);
        }

        MockHttpServletResponse over = new MockHttpServletResponse();
        filter.doFilter(request, over, chain);

        assertThat(over.getStatus()).isEqualTo(429);
        assertThat(over.getHeader("Retry-After")).isEqualTo("60");
        verify(chain, times(3)).doFilter(any(), any());
    }

    @Test
    void differentIps_doNotShareLimit() throws Exception {
        RateLimitProperties props = new RateLimitProperties();
        props.setCapacity(1);
        props.setRefillPeriod(Duration.ofMinutes(1));
        RateLimitFilter filter = new RateLimitFilter(props);

        FilterChain chain = mock(FilterChain.class);

        HttpServletRequest req1 = mock(HttpServletRequest.class);
        when(req1.getRemoteAddr()).thenReturn("10.0.0.1");
        MockHttpServletResponse res1 = new MockHttpServletResponse();
        filter.doFilter(req1, res1, chain);

        HttpServletRequest req2 = mock(HttpServletRequest.class);
        when(req2.getRemoteAddr()).thenReturn("10.0.0.2");
        MockHttpServletResponse res2 = new MockHttpServletResponse();
        filter.doFilter(req2, res2, chain);

        assertThat(res1.getStatus()).isEqualTo(200);
        assertThat(res2.getStatus()).isEqualTo(200);
        verify(chain, times(2)).doFilter(any(), any());
    }

    @Test
    void forwardedFor_isUsedForIp() throws Exception {
        RateLimitProperties props = new RateLimitProperties();
        props.setCapacity(1);
        props.setRefillPeriod(Duration.ofMinutes(1));
        RateLimitFilter filter = new RateLimitFilter(props);

        FilterChain chain = mock(FilterChain.class);

        HttpServletRequest req = mock(HttpServletRequest.class);
        when(req.getHeader("X-Forwarded-For")).thenReturn("203.0.113.5, 10.0.0.1");
        when(req.getRemoteAddr()).thenReturn("10.0.0.1");

        MockHttpServletResponse first = new MockHttpServletResponse();
        filter.doFilter(req, first, chain);
        MockHttpServletResponse second = new MockHttpServletResponse();
        filter.doFilter(req, second, chain);

        assertThat(first.getStatus()).isEqualTo(200);
        assertThat(second.getStatus()).isEqualTo(429);
        verify(chain, never()).doFilter(any(), eq(second));
    }

    private static jakarta.servlet.http.HttpServletResponse mockResponseMatcher() {
        return org.mockito.ArgumentMatchers.any(jakarta.servlet.http.HttpServletResponse.class);
    }

    private static <T> T any() {
        return org.mockito.ArgumentMatchers.any();
    }

    private static <T> T eq(T value) {
        return org.mockito.ArgumentMatchers.eq(value);
    }
}
