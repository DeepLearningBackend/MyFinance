package com.myfinance.model;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * CashEntry entity representing physical cash spending (Innovation: Cash Tracker).
 * Tracks cash expenditures reducing the user's physical cash-in-hand baseline.
 */
public class CashEntry extends BaseEntity {

    private int userId;
    private BigDecimal amount;
    private String category;
    private LocalDate entryDate;
    private String description;

    public CashEntry() {
        super();
        this.entryDate = LocalDate.now();
    }

    public CashEntry(int userId, BigDecimal amount, String category, LocalDate entryDate, String description) {
        super();
        this.userId = userId;
        this.amount = amount != null ? amount.setScale(2, RoundingMode.HALF_UP) : null;
        this.category = category;
        this.entryDate = entryDate != null ? entryDate : LocalDate.now();
        this.description = description;
    }

    public CashEntry(int id, int userId, BigDecimal amount, String category, LocalDate entryDate, String description, LocalDateTime createdAt) {
        super(id, createdAt);
        this.userId = userId;
        this.amount = amount != null ? amount.setScale(2, RoundingMode.HALF_UP) : null;
        this.category = category;
        this.entryDate = entryDate != null ? entryDate : LocalDate.now();
        this.description = description;
    }

    @Override
    public boolean validate() {
        if (userId <= 0) {
            return false;
        }
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            return false;
        }
        if (category == null || category.trim().isEmpty() || category.trim().length() > 50) {
            return false;
        }
        if (entryDate == null) {
            return false;
        }
        return true;
    }

    public int getUserId() {
        return userId;
    }

    public void setUserId(int userId) {
        this.userId = userId;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public BigDecimal getAmountBigDecimal() {
        return amount;
    }

    public void setAmount(BigDecimal amount) {
        this.amount = amount != null ? amount.setScale(2, RoundingMode.HALF_UP) : null;
    }

    public String getCategory() {
        return category;
    }

    public void setCategory(String category) {
        this.category = category;
    }

    public LocalDate getEntryDate() {
        return entryDate;
    }

    public void setEntryDate(LocalDate entryDate) {
        this.entryDate = entryDate;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    @Override
    public String toString() {
        return "CashEntry{" +
                "id=" + id +
                ", userId=" + userId +
                ", amount=" + amount +
                ", category='" + category + '\'' +
                ", entryDate=" + entryDate +
                ", description='" + description + '\'' +
                ", createdAt=" + createdAt +
                '}';
    }
}
