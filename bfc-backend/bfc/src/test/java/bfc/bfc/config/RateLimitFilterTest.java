package bfc.bfc.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.io.IOException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

class RateLimitFilterTest {

    private final RateLimitFilter filter = new RateLimitFilter();
    private final FilterChain chain = (req, res) -> { };

    @Test
    void getImagesLoadWithout429() throws ServletException, IOException {
        for (int i = 0; i < 150; i++) {
            MockHttpServletRequest req = new MockHttpServletRequest("GET", "/uploads/team/img" + i + ".png");
            req.setRemoteAddr("10.0.0.1");
            MockHttpServletResponse res = new MockHttpServletResponse();
            filter.doFilter(req, res, chain);
            assertNotEquals(429, res.getStatus());
        }
    }

    @Test
    void repeatedFailedLoginsGet429() throws ServletException, IOException {
        MockHttpServletResponse last = null;
        for (int i = 0; i < 10; i++) {
            MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/auth/login");
            req.setRemoteAddr("10.0.0.2");
            MockHttpServletResponse res = new MockHttpServletResponse();
            filter.doFilter(req, res, chain);
            last = res;
        }
        assertEquals(429, last.getStatus());
    }

    @Test
    void twoVisitorsHaveSeparateLimits() throws ServletException, IOException {
        // Visitor A uses all allowed requests.
        for (int i = 0; i < 4; i++) {
            MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/auth/login");
            req.setRemoteAddr("10.0.0.3");
            MockHttpServletResponse res = new MockHttpServletResponse();
            filter.doFilter(req, res, chain);
            assertNotEquals(429, res.getStatus());
        }
        // Visitor B's first request must still be allowed.
        MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/auth/login");
        req.setRemoteAddr("10.0.0.4");
        MockHttpServletResponse res = new MockHttpServletResponse();
        filter.doFilter(req, res, chain);
        assertNotEquals(429, res.getStatus());
    }

    @Test
    void fakingXForwardedForDoesNotResetLimit() throws ServletException, IOException {
        String ip = "10.0.0.5";
        for (int i = 0; i < 5; i++) {
            MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/auth/login");
            req.setRemoteAddr(ip);
            MockHttpServletResponse res = new MockHttpServletResponse();
            filter.doFilter(req, res, chain);
        }
        // Attacker tries to reset the limit by sending a fake X-Forwarded-For.
        MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/auth/login");
        req.setRemoteAddr(ip);
        req.addHeader("X-Forwarded-For", "9.9.9.9");
        MockHttpServletResponse res = new MockHttpServletResponse();
        filter.doFilter(req, res, chain);
        assertEquals(429, res.getStatus());
    }

    @Test
    void endpointsHaveSeparateCounters() throws ServletException, IOException {
        String ip = "10.0.0.6";
        // Use up login attempts.
        for (int i = 0; i < 5; i++) {
            MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/auth/login");
            req.setRemoteAddr(ip);
            MockHttpServletResponse res = new MockHttpServletResponse();
            filter.doFilter(req, res, chain);
        }
        // A form submission from the same IP must still be allowed.
        MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/contact/submit");
        req.setRemoteAddr(ip);
        MockHttpServletResponse res = new MockHttpServletResponse();
        filter.doFilter(req, res, chain);
        assertNotEquals(429, res.getStatus());
    }
}
