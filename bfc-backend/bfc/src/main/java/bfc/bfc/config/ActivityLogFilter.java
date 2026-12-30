package bfc.bfc.config;

import bfc.bfc.entities.User;
import bfc.bfc.service.ActivityService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.ContentCachingRequestWrapper;

import java.io.IOException;
import java.util.List;
import java.util.Locale;

/**
 * Records dashboard changes (add / update / delete) in the activity log.
 * Placed after the JWT filter inside the Spring Security chain, so the
 * authenticated user is known. Runs only for successful (2xx) writes.
 */
public class ActivityLogFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(ActivityLogFilter.class);
    private static final int MAX_BODY_BYTES = 100_000;

    private final ActivityService activityService;
    private final ObjectMapper objectMapper;

    public ActivityLogFilter(ActivityService activityService, ObjectMapper objectMapper) {
        this.activityService = activityService;
        this.objectMapper = objectMapper;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI();
        String method = request.getMethod();
        if (!path.startsWith("/api/")) {
            return true;
        }
        if (!("POST".equals(method) || "PUT".equals(method) || "DELETE".equals(method) || "PATCH".equals(method))) {
            return true;
        }
        // Auth actions are not content changes.
        if (path.startsWith("/api/auth/")) {
            return true;
        }
        // File upload is a helper step, not a content change by itself.
        if (path.startsWith("/api/upload")) {
            return true;
        }
        return false;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        boolean cacheJson = isSmallJson(request);
        HttpServletRequest wrapped = cacheJson ? new ContentCachingRequestWrapper(request, MAX_BODY_BYTES) : request;

        try {
            filterChain.doFilter(wrapped, response);
        } finally {
            try {
                int status = response.getStatus();
                if (status >= 200 && status < 300) {
                    Authentication auth = SecurityContextHolder.getContext().getAuthentication();
                    if (auth != null && auth.getPrincipal() instanceof User user) {
                        String path = request.getRequestURI();
                        String action = actionFor(request.getMethod());
                        String section = sectionFor(path);
                        if (section != null) {
                            String label = ("profile".equals(section) || !cacheJson)
                                    ? null
                                    : extractLabel(((ContentCachingRequestWrapper) wrapped).getContentAsByteArray());
                            activityService.record(user, action, section, label);
                        }
                    }
                }
            } catch (Exception e) {
                log.warn("Could not record activity: {}", e.getMessage());
            }
        }
    }

    private boolean isSmallJson(HttpServletRequest request) {
        String contentType = request.getContentType();
        if (contentType == null || !contentType.toLowerCase(Locale.ROOT).contains("application/json")) {
            return false;
        }
        return request.getContentLengthLong() <= MAX_BODY_BYTES;
    }

    private static String actionFor(String method) {
        return switch (method) {
            case "POST" -> "CREATED";
            case "DELETE" -> "DELETED";
            default -> "UPDATED";
        };
    }

    private static String sectionFor(String path) {
        String rest = path.substring("/api/".length());
        int slash = rest.indexOf('/');
        String first = slash >= 0 ? rest.substring(0, slash) : rest;
        if ("users".equals(first)) {
            return rest.equals("users/me") ? "profile" : "user";
        }
        return switch (first) {
            case "articles" -> "article";
            case "courses" -> "course";
            case "projects" -> "project";
            case "team-members" -> "team member";
            case "services" -> "service";
            case "history-events" -> "history event";
            case "representatives" -> "representative";
            case "partners" -> "partner";
            case "clients" -> "client logo";
            case "contact" -> "contact option";
            case "enrollments" -> "enrollment";
            default -> null;
        };
    }

    private String extractLabel(byte[] body) {
        if (body == null || body.length == 0) {
            return null;
        }
        try {
            JsonNode node = objectMapper.readTree(body);
            if (node == null || !node.isObject()) {
                return null;
            }
            for (String field : List.of("title", "name", "displayName", "email", "slug")) {
                JsonNode value = node.get(field);
                if (value != null && value.isTextual() && !value.asText().isBlank()) {
                    String text = value.asText().trim();
                    return text.length() > 120 ? text.substring(0, 120) + "…" : text;
                }
            }
        } catch (Exception ignored) {
            // Body is not JSON we can read; use no label.
        }
        return null;
    }
}
