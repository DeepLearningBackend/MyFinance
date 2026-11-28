package com.myfinance.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;

/**
 * Pure-math helper: computes the daily allowance remaining from a monthly budget.
 *
 * <p>Formula (Innovation 4 – Allowance Engine):
 * <pre>
 *   pool           = sum of this month's budget limits
 *   spent          = this month's spending (digital + cash) ONLY in categories that have a budget
 *   remaining      = pool − spent
 *   daysLeft       = daysInMonth − today.dayOfMonth + 1   (includes today)
 *   dailyAllowance = (pool − spent) ÷ daysLeft            (never clamped: negative when over budget)
 * </pre>
 */
public class AllowanceCalculator {

    private final BigDecimal pool;
    private final BigDecimal budgetedDigitalSpend;
    private final BigDecimal budgetedCashSpend;
    private final BigDecimal unbudgetedSpend;
    private final int    month;
    private final int    year;
    private final boolean hasBudgets;

    /**
     * Full constructor with budgeted category breakdown and unbudgeted spending.
     */
    public AllowanceCalculator(BigDecimal pool,
                               BigDecimal budgetedDigitalSpend,
                               BigDecimal budgetedCashSpend,
                               BigDecimal unbudgetedSpend,
                               int month,
                               int year,
                               boolean hasBudgets) {
        this.pool                 = pool != null ? pool.setScale(2, RoundingMode.HALF_UP) : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        this.budgetedDigitalSpend = budgetedDigitalSpend != null ? budgetedDigitalSpend.setScale(2, RoundingMode.HALF_UP) : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        this.budgetedCashSpend    = budgetedCashSpend != null ? budgetedCashSpend.setScale(2, RoundingMode.HALF_UP) : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        this.unbudgetedSpend      = unbudgetedSpend != null ? unbudgetedSpend.setScale(2, RoundingMode.HALF_UP) : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        this.month                = month;
        this.year                 = year;
        this.hasBudgets           = hasBudgets;
    }

    /**
     * Constructor for testing / callers.
     */
    public AllowanceCalculator(BigDecimal totalMonthlyLimit,
                               BigDecimal digitalSpend,
                               BigDecimal cashSpend,
                               int month,
                               int year) {
        this(totalMonthlyLimit, digitalSpend, cashSpend, BigDecimal.ZERO, month, year,
                totalMonthlyLimit != null && totalMonthlyLimit.compareTo(BigDecimal.ZERO) > 0);
    }

    /** Total money spent this month in categories that have a budget (digital + cash). */
    public BigDecimal getBudgetedSpent() {
        return budgetedDigitalSpend.add(budgetedCashSpend).setScale(2, RoundingMode.HALF_UP);
    }

    /** Total money spent in budgeted categories (alias for backward compatibility). */
    public BigDecimal getTotalSpent() {
        return getBudgetedSpent();
    }

    /** Money left from the total monthly budget in budgeted categories (pool − spent). */
    public BigDecimal getMonthlyRemaining() {
        return pool.subtract(getBudgetedSpent()).setScale(2, RoundingMode.HALF_UP);
    }

    /**
     * Days remaining in the month, including today (in Asia/Kolkata).
     * Returns 1 minimum so division by zero never occurs.
     */
    public int getDaysLeft() {
        int daysInMonth = YearMonth.of(year, month).lengthOfMonth();
        // Resolves current day of month in Asia/Kolkata timezone to avoid date rollover skew
        int today       = LocalDate.now(ZoneId.of("Asia/Kolkata")).getDayOfMonth();
        int left        = daysInMonth - today + 1;
        return Math.max(left, 1);
    }

    /**
     * Daily allowance = (pool − spent) ÷ daysLeft.
     * When spent > pool, returns negative per-day value (never clamped to 0.00).
     */
    public BigDecimal getDailyAllowance() {
        if (!hasBudgets) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        // Daily allowance formula: unclamped (pool − budgetedSpent) ÷ daysLeft
        return getMonthlyRemaining().divide(BigDecimal.valueOf(getDaysLeft()), 2, RoundingMode.HALF_UP);
    }

    /**
     * One-line transparency formula with real numbers.
     * Example: "₹200 budget − ₹250 spent in budgeted categories = −₹50 ÷ 22 days"
     * Example: "₹200 budget − ₹150 spent in budgeted categories = ₹50 left ÷ 22 days"
     */
    public String getFormula() {
        if (!hasBudgets) {
            return "Set a budget to see your daily allowance";
        }
        BigDecimal remaining = getMonthlyRemaining();
        String remainingPart = remaining.compareTo(BigDecimal.ZERO) < 0
                ? String.format("−\u20b9%,.0f", remaining.abs().doubleValue())
                : String.format("\u20b9%,.0f left", remaining.doubleValue());

        return String.format(
                "\u20b9%,.0f budget \u2212 \u20b9%,.0f spent in budgeted categories = %s \u00f7 %d day%s",
                pool.doubleValue(),
                getBudgetedSpent().doubleValue(),
                remainingPart,
                getDaysLeft(),
                getDaysLeft() == 1 ? "" : "s");
    }

    // ── Getters (for JSP EL / transparency display) ───────────────────────

    public BigDecimal getPool()                 { return pool; }
    public BigDecimal getTotalMonthlyLimit()    { return pool; }
    public BigDecimal getBudgetedDigitalSpend() { return budgetedDigitalSpend; }
    public BigDecimal getDigitalSpend()         { return budgetedDigitalSpend; }
    public BigDecimal getBudgetedCashSpend()    { return budgetedCashSpend; }
    public BigDecimal getCashSpend()            { return budgetedCashSpend; }
    public BigDecimal getUnbudgetedSpend()      { return unbudgetedSpend; }
    public boolean isHasBudgets()               { return hasBudgets; }
    public boolean getHasBudgets()              { return hasBudgets; }
    public int getMonth()                       { return month; }
    public int getYear()                        { return year; }
}
