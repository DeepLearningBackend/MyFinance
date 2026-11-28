package com.myfinance.filter;

import com.myfinance.util.CsrfUtil;
import jakarta.servlet.*;
import jakarta.servlet.annotation.WebFilter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Set;

/**
 * Filter that enforces CSRF validation on all state-changing HTTP requests (POST, PUT, DELETE).
 */
@WebFilter(urlPatterns = "/*", filterName = "CsrfFilter")
public class CsrfFilter implements Filter {

    /**
     * Paths exempt from CSRF checking on POST/PUT/DELETE:
     * - /auth         : login and register forms have no session token yet
     * - /login        : alias
     * - /register     : alias
     * Note: /api/sms-sync is exempt ONLY when authenticated by a non-blank X-API-Token header.
     */
    private static final Set<String> EXEMPT_PATHS = Set.of(
        "/auth",
        "/login",
        "/register"
    );

    @Override
    public void doFilter(ServletRequest req, ServletResponse res, FilterChain chain)
            throws IOException, ServletException {

        HttpServletRequest request = (HttpServletRequest) req;
        HttpServletResponse response = (HttpServletResponse) res;

        // Expose CSRF token as request attribute for JSPs
        String token = CsrfUtil.getOrCreateToken(request);
        request.setAttribute(CsrfUtil.CSRF_TOKEN_ATTR, token);

        String method = request.getMethod().toUpperCase();
        if ("POST".equals(method) || "PUT".equals(method) || "DELETE".equals(method)) {
            String path = request.getServletPath();
            if (path == null) {
                path = "";
            }

            // CSRF exemption check: exempt static public auth endpoints and phone sync webhook with valid API token
            boolean isSmsSyncWithApiToken = false;
            if ("/api/sms-sync".equals(path)) {
                String apiToken = request.getHeader("X-API-Token");
                if (apiToken == null || apiToken.trim().isEmpty()) {
                    apiToken = request.getHeader("x-api-token");
                }
                if (apiToken != null && !apiToken.trim().isEmpty()) {
                    isSmsSyncWithApiToken = true;
                }
            }

            // Enforce CSRF token verification for all non-exempt state-changing requests
            if (!EXEMPT_PATHS.contains(path) && !isSmsSyncWithApiToken) {
                // Check parameter first, then header
                String submitted = request.getParameter("csrfToken");
                if (submitted == null || submitted.isBlank()) {
                    submitted = request.getHeader("X-CSRF-Token");
                }
                if (!CsrfUtil.validateToken(request, submitted)) {
                    response.sendError(HttpServletResponse.SC_FORBIDDEN, "CSRF token missing or invalid.");
                    return;
                }
            }
        }

        chain.doFilter(request, response);
    }
}
