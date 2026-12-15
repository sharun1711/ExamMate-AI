package com.exammate.backend.security;

import com.exammate.backend.config.RateLimitProperties;
import com.exammate.backend.service.RateLimitService;
import com.exammate.backend.service.RateLimitService.RateLimitDecision;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Instant;
import java.util.Locale;

/**
 * Enforces per-endpoint rate limits after JWT authentication so authenticated callers
 * are isolated per user while unauthenticated/auth callers are bounded by resolved client IP.
 */
public class RateLimitFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(RateLimitFilter.class);

    private final RateLimitProperties properties;
    private final RateLimitService rateLimitService;
    private final ClientIpResolver clientIpResolver;

    public RateLimitFilter(RateLimitProperties properties, RateLimitService rateLimitService) {
        this.properties = properties;
        this.rateLimitService = rateLimitService;
        this.clientIpResolver = new ClientIpResolver(properties.getTrustedProxyList());
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {

        if (!properties.isEnabled() || HttpMethod.OPTIONS.matches(request.getMethod())) {
            filterChain.doFilter(request, response);
            return;
        }

        ProtectedRoute route = resolveProtectedRoute(request);
        if (route == null) {
            filterChain.doFilter(request, response);
            return;
        }

        String bucketKey = buildBucketKey(route, request);
        RateLimitDecision decision = rateLimitService.tryConsume(
                bucketKey,
                route.limit().getMaxRequests(),
                route.limit().getWindowSeconds()
        );

        response.setHeader("X-RateLimit-Limit", String.valueOf(decision.limit()));
        response.setHeader("X-RateLimit-Remaining", String.valueOf(decision.remaining()));
        response.setHeader("X-RateLimit-Reset", String.valueOf(decision.resetEpochSeconds()));

        if (!decision.allowed()) {
            long retryAfter = Math.max(1L, decision.retryAfterSeconds());
            response.setHeader("Retry-After", String.valueOf(retryAfter));
            log.warn("Rate limit exceeded on {} ({} req/{}s); retry in {}s.",
                    route.bucketPrefix(), decision.limit(), route.limit().getWindowSeconds(), retryAfter);
            writeTooManyRequestsResponse(response, route.friendlyMessage(retryAfter));
            return;
        }

        filterChain.doFilter(request, response);
    }

    private ProtectedRoute resolveProtectedRoute(HttpServletRequest request) {
        String method = request.getMethod();
        String path = normalizePath(request);

        if (HttpMethod.POST.matches(method) && "/api/auth/login".equals(path)) {
            return new ProtectedRoute("auth-login", properties.getLogin(), false,
                    "Too many login attempts. Please wait %d seconds before trying again.");
        }
        if (HttpMethod.POST.matches(method) && "/api/auth/register".equals(path)) {
            return new ProtectedRoute("auth-register", properties.getRegister(), false,
                    "Too many registration attempts. Please wait %d seconds before trying again.");
        }
        if (HttpMethod.POST.matches(method) && "/api/answers/generate".equals(path)) {
            return new ProtectedRoute("answers-generate", properties.getGenerate(), true,
                    "You have reached the answer generation rate limit. Please wait %d seconds and try again.");
        }
        if (HttpMethod.POST.matches(method) && "/api/question-paper/upload".equals(path)) {
            return new ProtectedRoute("paper-upload", properties.getUpload(), true,
                    "Too many PDF uploads in a short time. Please wait %d seconds and try again.");
        }
        if (HttpMethod.GET.matches(method) && "/api/ai/health".equals(path)) {
            return new ProtectedRoute("ai-health", properties.getAiHealth(), true,
                    "Too many provider health check requests. Please wait %d seconds and try again.");
        }
        return null;
    }

    private String normalizePath(HttpServletRequest request) {
        String uri = request.getRequestURI();
        if (uri == null) {
            return "";
        }
        String contextPath = request.getContextPath();
        if (contextPath != null && !contextPath.isEmpty() && uri.startsWith(contextPath)) {
            uri = uri.substring(contextPath.length());
        }
        if (uri.length() > 1 && uri.endsWith("/")) {
            uri = uri.substring(0, uri.length() - 1);
        }
        return uri;
    }

    private String buildBucketKey(ProtectedRoute route, HttpServletRequest request) {
        if (route.preferUserKey()) {
            Authentication auth = SecurityContextHolder.getContext().getAuthentication();
            if (auth != null
                    && auth.isAuthenticated()
                    && !(auth instanceof AnonymousAuthenticationToken)
                    && auth.getName() != null
                    && !auth.getName().isBlank()) {
                return route.bucketPrefix() + ":user:" + auth.getName().trim().toLowerCase(Locale.ROOT);
            }
        }
        return route.bucketPrefix() + ":ip:" + clientIpResolver.resolveClientIp(request);
    }

    private void writeTooManyRequestsResponse(HttpServletResponse response, String message) throws IOException {
        response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        String escapedMessage = message
                .replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\r", "\\r")
                .replace("\n", "\\n")
                .replace("\t", "\\t");
        String body = "{\"timestamp\":\"" + Instant.now()
                + "\",\"status\":429,\"error\":\"Too Many Requests\",\"message\":\""
                + escapedMessage + "\"}";
        response.getWriter().write(body);
    }

    private record ProtectedRoute(
            String bucketPrefix,
            RateLimitProperties.EndpointLimit limit,
            boolean preferUserKey,
            String messageTemplate) {
        String friendlyMessage(long retryAfterSeconds) {
            return String.format(messageTemplate, retryAfterSeconds);
        }
    }
}
