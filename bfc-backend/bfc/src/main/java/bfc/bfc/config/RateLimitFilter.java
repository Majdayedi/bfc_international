package bfc.bfc.config;

import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

@Component
@Order(1)
public class RateLimitFilter implements Filter {

    private static final int MAX_REQUESTS_PER_MINUTE = 4;
    // Login needs more tries (password step + code step + resend).
    private static final int LOGIN_REQUESTS_PER_MINUTE = 10;
    private static final long WINDOW_MS = 60_000;

    private final ConcurrentHashMap<String, RequestCounter> counters = new ConcurrentHashMap<>();

    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        HttpServletRequest httpRequest = (HttpServletRequest) request;
        HttpServletResponse httpResponse = (HttpServletResponse) response;

        // Only rate-limit login and public form submissions.
        if (!isLimited(httpRequest)) {
            chain.doFilter(request, response);
            return;
        }

        String clientIp = getClientIp(httpRequest);
        String key = clientIp + "|" + httpRequest.getMethod() + "|" + httpRequest.getRequestURI();
        RequestCounter counter = counters.compute(key, (k, existing) -> {
            long now = System.currentTimeMillis();
            if (existing == null || (now - existing.windowStart) > WINDOW_MS) {
                return new RequestCounter(now);
            }
            return existing;
        });

        int limit = "/api/auth/login".equals(httpRequest.getRequestURI())
                ? LOGIN_REQUESTS_PER_MINUTE
                : MAX_REQUESTS_PER_MINUTE;

        synchronized (counter) {
            counter.count++;
            if (counter.count > limit) {
                httpResponse.setStatus(429);
                httpResponse.setHeader("Retry-After", "60");
                httpResponse.setContentType("application/json");
                httpResponse.getWriter().write("{\"error\":\"Too many requests. Please try again later.\"}");
                return;
            }
        }

        chain.doFilter(request, response);
    }

    private boolean isLimited(HttpServletRequest request) {
        String method = request.getMethod();
        if (!"POST".equalsIgnoreCase(method)) {
            return false;
        }
        String uri = request.getRequestURI();
        if ("/api/auth/login".equals(uri)) {
            return true;
        }
        if (uri.equals("/api/contact/submit") || uri.equals("/api/enrollments/submit")) {
            return true;
        }
        // Password recovery and TOTP setup are also rate limited.
        if (uri.equals("/api/auth/forgot-password")
                || uri.equals("/api/auth/reset-password")
                || uri.equals("/api/auth/totp/setup")) {
            return true;
        }
        return false;
    }

    private String getClientIp(HttpServletRequest request) {
        // Trust only the header set by the reverse proxy (nginx sets X-Real-IP
        // to $remote_addr, overwriting any value sent by the client). Do not
        // trust X-Forwarded-For: a client can prepend a fake IP to it.
        String realIp = request.getHeader("X-Real-IP");
        if (realIp != null && !realIp.isBlank()) {
            return realIp.trim();
        }
        return request.getRemoteAddr();
    }

    private static class RequestCounter {
        final long windowStart;
        int count;

        RequestCounter(long windowStart) {
            this.windowStart = windowStart;
            this.count = 0;
        }
    }
}