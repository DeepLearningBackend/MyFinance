package com.myfinance.util;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * Utility class for generating, storing, and validating CSRF tokens.
 */
public final class CsrfUtil {

    public static final String CSRF_TOKEN_ATTR = "csrfToken";
    private static final int TOKEN_BYTES = 32;
    private static final SecureRandom RANDOM = new SecureRandom();

    private CsrfUtil() {}

    /**
     * Generates a 32-byte URL-safe base64-encoded random token.
     */
    public static String generateToken() {
        byte[] bytes = new byte[TOKEN_BYTES];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    /**
     * Retrieves the existing CSRF token from the session or generates and stores a new one.
     */
    public static String getOrCreateToken(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session == null) {
            session = request.getSession(true);
        }
        String token = (String) session.getAttribute(CSRF_TOKEN_ATTR);
        if (token == null) {
            token = generateToken();
            session.setAttribute(CSRF_TOKEN_ATTR, token);
        }
        return token;
    }

    /**
     * Resets / replaces the CSRF token stored in the current session.
     */
    public static void resetToken(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session != null) {
            session.setAttribute(CSRF_TOKEN_ATTR, generateToken());
        }
    }

    /**
     * Validates a submitted CSRF token against the one stored in session using constant-time comparison.
     */
    public static boolean validateToken(HttpServletRequest request, String submitted) {
        if (submitted == null) {
            return false;
        }
        HttpSession session = request.getSession(false);
        if (session == null) {
            return false;
        }
        String stored = (String) session.getAttribute(CSRF_TOKEN_ATTR);
        if (stored == null) {
            return false;
        }
        return MessageDigest.isEqual(stored.getBytes(), submitted.getBytes());
    }
}
