package com.myfinance.model;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Budget entity representing monthly spending limits set by users per category.
 */
public class Budget extends BaseEntity {

    private int userId;
    private String category;
    private BigDecimal limitAmount;
    private BigDecimal spentAmount;
    private LocalDate startDate;
    private LocalDate endDate;

    public Budget() {
        super();
        this.spentAmount = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
    }

    public Budget(int userId, String category, BigDecimal limitAmount, BigDecimal spentAmount, LocalDate startDate, LocalDate endDate) {
        super();
        this.userId = userId;
        this.category = category;
        this.limitAmount = limitAmount != null ? limitAmount.setScale(2, RoundingMode.HALF_UP) : null;
        this.spentAmount = spentAmount != null ? spentAmount.setScale(2, RoundingMode.HALF_UP) : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        this.startDate = startDate;
        this.endDate = endDate;
    }

    public Budget(int id, int userId, String category, BigDecimal limitAmount, BigDecimal spentAmount, LocalDate startDate, LocalDate endDate, LocalDateTime createdAt) {
        super(id, createdAt);
        this.userId = userId;
        this.category = category;
        this.limitAmount = limitAmount != null ? limitAmount.setScale(2, RoundingMode.HALF_UP) : null;
        this.spentAmount = spentAmount != null ? spentAmount.setScale(2, RoundingMode.HALF_UP) : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        this.startDate = startDate;
        this.endDate = endDate;
    }

    @Override
    public boolean validate() {
        if (userId <= 0) {
            return false;
        }
        if (category == null || category.trim().isEmpty() || category.trim().length() > 50) {
            return false;
        }
        if (limitAmount == null || limitAmount.compareTo(BigDecimal.ZERO) <= 0) {
            return false;
        }
        if (startDate == null || endDate == null) {
            return false;
        }
        if (startDate.isAfter(endDate)) {
            return false;
        }
        return true;
    }

    /**
     * Calculates the percentage of budget spent.
     *
     * @return usage percentage (0.0 to 100.0+)
     */
    public double getUsagePercent() {
        if (limitAmount == null || limitAmount.compareTo(BigDecimal.ZERO) <= 0 || spentAmount == null) {
            return 0.0;
        }
        return spentAmount.divide(limitAmount, 4, RoundingMode.HALF_UP).doubleValue() * 100.0;
    }

    /**
     * Calculates the remaining funds under this budget limit.
     *
     * @return remaining amount (can be negative if over budget)
     */
    public BigDecimal getRemainingAmount() {
        return getRemainingAmountBigDecimal();
    }

    public BigDecimal getRemainingAmountBigDecimal() {
        BigDecimal lim = limitAmount != null ? limitAmount : BigDecimal.ZERO;
        BigDecimal sp = spentAmount != null ? spentAmount : BigDecimal.ZERO;
        return lim.subtract(sp).setScale(2, RoundingMode.HALF_UP);
    }

    /**
     * Checks whether the budget limit has been exceeded.
     *
     * @return true if spent amount is greater than or equal to limit
     */
    public boolean isOverBudget() {
        if (limitAmount == null || spentAmount == null) {
            return false;
        }
        return spentAmount.compareTo(limitAmount) >= 0;
    }

    public int getUserId() {
        return userId;
    }

    public void setUserId(int userId) {
        this.userId = userId;
    }

    public String getCategory() {
        return category;
    }

    public void setCategory(String category) {
        this.category = category;
    }

    public BigDecimal getLimitAmount() {
        return limitAmount;
    }

    public BigDecimal getLimitAmountBigDecimal() {
        return limitAmount;
    }

    public void setLimitAmount(BigDecimal limitAmount) {
        this.limitAmount = limitAmount != null ? limitAmount.setScale(2, RoundingMode.HALF_UP) : null;
    }

    public BigDecimal getSpentAmount() {
        return spentAmount;
    }

    public BigDecimal getSpentAmountBigDecimal() {
        return spentAmount;
    }

    public void setSpentAmount(BigDecimal spentAmount) {
        this.spentAmount = spentAmount != null ? spentAmount.setScale(2, RoundingMode.HALF_UP) : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
    }

    public LocalDate getStartDate() {
        return startDate;
    }

    public void setStartDate(LocalDate startDate) {
        this.startDate = startDate;
    }

    public LocalDate getEndDate() {
        return endDate;
    }

    public void setEndDate(LocalDate endDate) {
        this.endDate = endDate;
    }

    @Override
    public String toString() {
        return "Budget{" +
                "id=" + id +
                ", userId=" + userId +
                ", category='" + category + '\'' +
                ", limitAmount=" + limitAmount +
                ", spentAmount=" + spentAmount +
                ", startDate=" + startDate +
                ", endDate=" + endDate +
                ", usagePercent=" + String.format("%.1f", getUsagePercent()) + "%" +
                ", createdAt=" + createdAt +
                '}';
    }
}
