package com.myfinance.filter;

import com.myfinance.util.CsrfUtil;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("CsrfFilter and SmsSync CSRF Authentication Tests")
class CsrfFilterSmsSyncTest {

    private CsrfFilter filter;

    @BeforeEach
    void setUp() {
        filter = new CsrfFilter();
    }

    @Test
    @DisplayName("Token-authenticated request to /api/sms-sync passes without CSRF token")
    void testTokenAuthenticatedRequestPassesWithoutCsrfToken() throws ServletException, IOException {
        Map<String, String> headers = new HashMap<>();
        headers.put("X-API-Token", "valid-macro-droid-token-12345");

        Map<String, String> params = new HashMap<>();
        Map<String, Object> sessionAttrs = new HashMap<>();

        AtomicInteger statusSent = new AtomicInteger(0);
        AtomicBoolean chainInvoked = new AtomicBoolean(false);

        HttpServletRequest req = createMockRequest("POST", "/api/sms-sync", headers, params, sessionAttrs);
        HttpServletResponse resp = createMockResponse(statusSent);
        FilterChain chain = (request, response) -> chainInvoked.set(true);

        filter.doFilter(req, resp, chain);

        assertTrue(chainInvoked.get(), "FilterChain must be invoked for request with valid X-API-Token header");
        assertEquals(0, statusSent.get(), "No error status code should be sent");
    }

    @Test
    @DisplayName("Session-only request to /api/sms-sync without CSRF token is rejected with 403 Forbidden")
    void testSessionOnlyRequestWithoutCsrfTokenIsRejected() throws ServletException, IOException {
        Map<String, String> headers = new HashMap<>(); // No X-API-Token header
        Map<String, String> params = new HashMap<>();
        Map<String, Object> sessionAttrs = new HashMap<>();
        // Pre-populate session with a valid CSRF token
        String storedCsrfToken = CsrfUtil.generateToken();
        sessionAttrs.put(CsrfUtil.CSRF_TOKEN_ATTR, storedCsrfToken);

        AtomicInteger statusSent = new AtomicInteger(0);
        AtomicBoolean chainInvoked = new AtomicBoolean(false);

        HttpServletRequest req = createMockRequest("POST", "/api/sms-sync", headers, params, sessionAttrs);
        HttpServletResponse resp = createMockResponse(statusSent);
        FilterChain chain = (request, response) -> chainInvoked.set(true);

        filter.doFilter(req, resp, chain);

        assertFalse(chainInvoked.get(), "FilterChain must NOT be invoked when CSRF token is missing");
        assertEquals(HttpServletResponse.SC_FORBIDDEN, statusSent.get(), "Should return 403 Forbidden");
    }

    @Test
    @DisplayName("Session request to /api/sms-sync with valid CSRF token passes successfully")
    void testSessionRequestWithValidCsrfTokenPasses() throws ServletException, IOException {
        String validCsrfToken = CsrfUtil.generateToken();

        Map<String, String> headers = new HashMap<>();
        headers.put("X-CSRF-Token", validCsrfToken); // Sent via header as in sms-sync.js

        Map<String, String> params = new HashMap<>();
        Map<String, Object> sessionAttrs = new HashMap<>();
        sessionAttrs.put(CsrfUtil.CSRF_TOKEN_ATTR, validCsrfToken);

        AtomicInteger statusSent = new AtomicInteger(0);
        AtomicBoolean chainInvoked = new AtomicBoolean(false);

        HttpServletRequest req = createMockRequest("POST", "/api/sms-sync", headers, params, sessionAttrs);
        HttpServletResponse resp = createMockResponse(statusSent);
        FilterChain chain = (request, response) -> chainInvoked.set(true);

        filter.doFilter(req, resp, chain);

        assertTrue(chainInvoked.get(), "FilterChain must be invoked when valid CSRF token is provided");
        assertEquals(0, statusSent.get(), "No error status code should be sent");
    }

    @Test
    @DisplayName("Session request to /api/sms-sync with valid CSRF token in parameter passes")
    void testSessionRequestWithValidCsrfTokenInParamPasses() throws ServletException, IOException {
        String validCsrfToken = CsrfUtil.generateToken();

        Map<String, String> headers = new HashMap<>();
        Map<String, String> params = new HashMap<>();
        params.put("csrfToken", validCsrfToken);

        Map<String, Object> sessionAttrs = new HashMap<>();
        sessionAttrs.put(CsrfUtil.CSRF_TOKEN_ATTR, validCsrfToken);

        AtomicInteger statusSent = new AtomicInteger(0);
        AtomicBoolean chainInvoked = new AtomicBoolean(false);

        HttpServletRequest req = createMockRequest("POST", "/api/sms-sync", headers, params, sessionAttrs);
        HttpServletResponse resp = createMockResponse(statusSent);
        FilterChain chain = (request, response) -> chainInvoked.set(true);

        filter.doFilter(req, resp, chain);

        assertTrue(chainInvoked.get(), "FilterChain must be invoked when valid CSRF token is provided in parameter");
        assertEquals(0, statusSent.get(), "No error status code should be sent");
    }

    @Test
    @DisplayName("GET request to /api/sms-sync passes without CSRF token")
    void testGetRequestPassesWithoutCsrf() throws ServletException, IOException {
        Map<String, String> headers = new HashMap<>();
        Map<String, String> params = new HashMap<>();
        Map<String, Object> sessionAttrs = new HashMap<>();

        AtomicInteger statusSent = new AtomicInteger(0);
        AtomicBoolean chainInvoked = new AtomicBoolean(false);

        HttpServletRequest req = createMockRequest("GET", "/api/sms-sync", headers, params, sessionAttrs);
        HttpServletResponse resp = createMockResponse(statusSent);
        FilterChain chain = (request, response) -> chainInvoked.set(true);

        filter.doFilter(req, resp, chain);

        assertTrue(chainInvoked.get(), "GET requests should not be blocked by CSRF filter");
        assertEquals(0, statusSent.get());
    }

    private static HttpServletRequest createMockRequest(
            String method,
            String servletPath,
            Map<String, String> headers,
            Map<String, String> params,
            Map<String, Object> sessionAttrs) {

        Map<String, Object> requestAttrs = new HashMap<>();

        HttpSession session = (HttpSession) Proxy.newProxyInstance(
                CsrfFilterSmsSyncTest.class.getClassLoader(),
                new Class<?>[]{HttpSession.class},
                (proxy, m, args) -> {
                    String name = m.getName();
                    if ("getAttribute".equals(name)) {
                        return sessionAttrs.get(args[0]);
                    } else if ("setAttribute".equals(name)) {
                        sessionAttrs.put((String) args[0], args[1]);
                        return null;
                    }
                    return null;
                }
        );

        return (HttpServletRequest) Proxy.newProxyInstance(
                CsrfFilterSmsSyncTest.class.getClassLoader(),
                new Class<?>[]{HttpServletRequest.class},
                (proxy, m, args) -> {
                    String name = m.getName();
                    if ("getMethod".equals(name)) {
                        return method;
                    } else if ("getServletPath".equals(name)) {
                        return servletPath;
                    } else if ("getHeader".equals(name)) {
                        return headers.get(args[0]);
                    } else if ("getParameter".equals(name)) {
                        return params.get(args[0]);
                    } else if ("getSession".equals(name)) {
                        return session;
                    } else if ("setAttribute".equals(name)) {
                        requestAttrs.put((String) args[0], args[1]);
                        return null;
                    } else if ("getAttribute".equals(name)) {
                        return requestAttrs.get(args[0]);
                    }
                    return null;
                }
        );
    }

    private static HttpServletResponse createMockResponse(AtomicInteger statusSent) {
        return (HttpServletResponse) Proxy.newProxyInstance(
                CsrfFilterSmsSyncTest.class.getClassLoader(),
                new Class<?>[]{HttpServletResponse.class},
                (proxy, m, args) -> {
                    String name = m.getName();
                    if ("sendError".equals(name)) {
                        statusSent.set((int) args[0]);
                        return null;
                    } else if ("setStatus".equals(name)) {
                        statusSent.set((int) args[0]);
                        return null;
                    }
                    return null;
                }
        );
    }
}
