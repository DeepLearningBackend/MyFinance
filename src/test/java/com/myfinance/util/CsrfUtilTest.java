package com.myfinance.util;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class CsrfUtilTest {

    @Test
    void testTokenGeneration() {
        String token = CsrfUtil.generateToken();
        assertNotNull(token);
        assertFalse(token.isEmpty());
        // 32 bytes URL-safe base64 without padding is 43 characters
        assertEquals(43, token.length());
    }

    @Test
    void testValidToken() {
        Map<String, Object> sessionAttrs = new HashMap<>();
        String token = CsrfUtil.generateToken();
        sessionAttrs.put(CsrfUtil.CSRF_TOKEN_ATTR, token);

        HttpServletRequest req = createMockRequest(sessionAttrs);
        assertTrue(CsrfUtil.validateToken(req, token));
    }

    @Test
    void testInvalidToken() {
        Map<String, Object> sessionAttrs = new HashMap<>();
        String token = CsrfUtil.generateToken();
        sessionAttrs.put(CsrfUtil.CSRF_TOKEN_ATTR, token);

        HttpServletRequest req = createMockRequest(sessionAttrs);
        assertFalse(CsrfUtil.validateToken(req, "invalid-token-value"));
    }

    @Test
    void testMissingToken() {
        Map<String, Object> sessionAttrs = new HashMap<>();
        String token = CsrfUtil.generateToken();
        sessionAttrs.put(CsrfUtil.CSRF_TOKEN_ATTR, token);

        HttpServletRequest req = createMockRequest(sessionAttrs);
        assertFalse(CsrfUtil.validateToken(req, null));

        // Also test when session has no stored token
        sessionAttrs.clear();
        assertFalse(CsrfUtil.validateToken(req, token));

        // Also test when request has no session
        HttpServletRequest reqNoSession = (HttpServletRequest) Proxy.newProxyInstance(
            CsrfUtilTest.class.getClassLoader(),
            new Class<?>[]{HttpServletRequest.class},
            (proxy, method, args) -> null
        );
        assertFalse(CsrfUtil.validateToken(reqNoSession, token));
    }

    @Test
    void testGetOrCreateTokenAndResetToken() {
        Map<String, Object> sessionAttrs = new HashMap<>();
        HttpServletRequest req = createMockRequest(sessionAttrs);

        // First call should generate and store token
        String token1 = CsrfUtil.getOrCreateToken(req);
        assertNotNull(token1);
        assertEquals(token1, sessionAttrs.get(CsrfUtil.CSRF_TOKEN_ATTR));

        // Second call should return the same token
        String token2 = CsrfUtil.getOrCreateToken(req);
        assertEquals(token1, token2);

        // Reset should generate a new token
        CsrfUtil.resetToken(req);
        String token3 = (String) sessionAttrs.get(CsrfUtil.CSRF_TOKEN_ATTR);
        assertNotNull(token3);
        assertNotEquals(token1, token3);
    }

    private static HttpServletRequest createMockRequest(Map<String, Object> sessionAttrs) {
        HttpSession session = (HttpSession) Proxy.newProxyInstance(
            CsrfUtilTest.class.getClassLoader(),
            new Class<?>[]{HttpSession.class},
            (proxy, method, args) -> {
                String name = method.getName();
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
            CsrfUtilTest.class.getClassLoader(),
            new Class<?>[]{HttpServletRequest.class},
            (proxy, method, args) -> {
                String name = method.getName();
                if ("getSession".equals(name)) {
                    return session;
                }
                return null;
            }
        );
    }
}
