package com.docker.setudockpk.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Set;

/**
 * Guards the local web UI/API. The API can run commands in containers, delete data and
 * control WSL, so being bound to 127.0.0.1 is not enough on its own:
 *
 * <ul>
 *   <li><b>Host check</b> - only {@code localhost}/{@code 127.0.0.1}/{@code [::1]} are accepted,
 *       which defeats DNS-rebinding attacks from websites the user visits.</li>
 *   <li><b>Origin check</b> - a browser request carrying an Origin must come from this server
 *       itself; there is no CORS, so other sites can neither call nor read the API.</li>
 *   <li><b>Per-launch token</b> - every {@code /api/**} call needs a random token generated at
 *       startup, sent as the {@value #TOKEN_HEADER} header (or a {@code token} query parameter for
 *       EventSource streams and download links). The UI fetches it from {@value #TOKEN_PATH},
 *       which only same-origin pages can read.</li>
 * </ul>
 */
@Slf4j
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class LocalAccessSecurityFilter extends OncePerRequestFilter {

    public static final String TOKEN_HEADER = "X-SetuDock-Token";
    public static final String TOKEN_QUERY_PARAM = "token";
    public static final String TOKEN_PATH = "/api/session/token";

    private static final Set<String> ALLOWED_HOSTS = Set.of("localhost", "127.0.0.1", "[::1]");

    private final String token;

    public LocalAccessSecurityFilter() {
        byte[] bytes = new byte[32];
        new SecureRandom().nextBytes(bytes);
        this.token = HexFormat.of().formatHex(bytes);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {

        String host = request.getHeader("Host");
        if (!isAllowedHost(host)) {
            reject(response, "Host not allowed", request, host);
            return;
        }

        String origin = request.getHeader("Origin");
        if (origin != null && !origin.equalsIgnoreCase(request.getScheme() + "://" + host)) {
            reject(response, "Cross-origin request not allowed", request, origin);
            return;
        }

        String path = request.getRequestURI().substring(request.getContextPath().length());
        if (path.startsWith("/api/")) {
            if (TOKEN_PATH.equals(path) && "GET".equals(request.getMethod())) {
                response.setContentType("application/json");
                response.setHeader("Cache-Control", "no-store");
                response.getWriter().write("{\"token\":\"" + token + "\"}");
                return;
            }
            String supplied = request.getHeader(TOKEN_HEADER);
            if (supplied == null) {
                supplied = request.getParameter(TOKEN_QUERY_PARAM);
            }
            if (!tokenMatches(supplied)) {
                reject(response, "Missing or invalid API token", request, null);
                return;
            }
        }

        chain.doFilter(request, response);
    }

    private static boolean isAllowedHost(String hostHeader) {
        if (hostHeader == null || hostHeader.isBlank()) {
            return false;
        }
        String h = hostHeader.trim().toLowerCase(Locale.ROOT);
        String name;
        if (h.startsWith("[")) {
            int end = h.indexOf(']');
            if (end < 0) {
                return false;
            }
            name = h.substring(0, end + 1);
        } else {
            int colon = h.indexOf(':');
            name = colon >= 0 ? h.substring(0, colon) : h;
        }
        return ALLOWED_HOSTS.contains(name);
    }

    private boolean tokenMatches(String supplied) {
        if (supplied == null) {
            return false;
        }
        return MessageDigest.isEqual(
            token.getBytes(StandardCharsets.UTF_8),
            supplied.getBytes(StandardCharsets.UTF_8));
    }

    private static void reject(HttpServletResponse response, String reason, HttpServletRequest request, String detail)
            throws IOException {
        log.warn("Blocked {} {}: {}{}", request.getMethod(), request.getRequestURI(), reason,
            detail != null ? " (" + detail + ")" : "");
        response.setStatus(HttpStatus.FORBIDDEN.value());
        response.setContentType("application/json");
        response.getWriter().write("{\"success\":false,\"message\":\"" + reason + "\"}");
    }
}
