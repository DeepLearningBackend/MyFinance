package com.myfinance.service;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.math.RoundingMode;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("BigDecimal Precision & Arithmetic Edge Case Tests")
class BigDecimalEdgeCaseTest {

    @Test
    @DisplayName("Verify exact currency addition: 0.10 + 0.20 == 0.30 without binary float errors")
    void testExactAddition() {
        BigDecimal a = new BigDecimal("0.10");
        BigDecimal b = new BigDecimal("0.20");
        BigDecimal result = a.add(b);

        assertEquals(0, result.compareTo(new BigDecimal("0.30")));
        assertEquals("0.30", result.setScale(2, RoundingMode.HALF_UP).toPlainString());
    }

    @Test
    @DisplayName("Verify HALF_UP division and rounding edge cases")
    void testDivisionRounding() {
        // 100 / 3 = 33.33
        BigDecimal total = new BigDecimal("100.00");
        BigDecimal parts = new BigDecimal("3");
        BigDecimal result = total.divide(parts, 2, RoundingMode.HALF_UP);
        assertEquals(0, result.compareTo(new BigDecimal("33.33")));

        // 1 / 8 = 0.125 -> 0.13 with HALF_UP
        BigDecimal one = new BigDecimal("1.00");
        BigDecimal eight = new BigDecimal("8");
        BigDecimal rounded = one.divide(eight, 2, RoundingMode.HALF_UP);
        assertEquals(0, rounded.compareTo(new BigDecimal("0.13")));
    }

    @Test
    @DisplayName("Verify compareTo works independently of scale whereas equals does not")
    void testCompareToVsEquals() {
        BigDecimal val1 = new BigDecimal("50.0");
        BigDecimal val2 = new BigDecimal("50.00");

        // Financial equality must use compareTo == 0
        assertEquals(0, val1.compareTo(val2));
        assertNotEquals(val1, val2, "BigDecimal.equals compares scale and must never be used for money amounts");
    }

    @Test
    @DisplayName("Verify negative daily allowance division is unclamped")
    void testNegativeAllowanceDivision() {
        BigDecimal remaining = new BigDecimal("-100.00");
        int daysLeft = 7;
        BigDecimal daily = remaining.divide(BigDecimal.valueOf(daysLeft), 2, RoundingMode.HALF_UP);

        assertTrue(daily.compareTo(BigDecimal.ZERO) < 0, "Negative allowance must remain negative");
        assertEquals(0, daily.compareTo(new BigDecimal("-14.29")));
    }
}
