package com.myfinance.model;

import org.json.JSONObject;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Model representing a Spend Guard alert evaluation (Innovation 1).
 * Raised before inserting or confirming an expense when prospective spending
 * approaches or breaches the category budget limit.
 */
public class SpendGuardAlert {

    public static final String LEVEL_NEAR_LIMIT = "near limit";
    public static final String LEVEL_OVER_LIMIT = "over limit";

    private String level; // "near limit" or "over limit"
    private String message;
    private String formula;
    private String category;
    private BigDecimal spentAmount;
    private BigDecimal newAmount;
    private BigDecimal limitAmount;
    private BigDecimal prospectiveTotal;
    private double prospectivePercent;

    public SpendGuardAlert() {
    }

    public SpendGuardAlert(String level, String message, String formula, String category,
                           BigDecimal spentAmount, BigDecimal newAmount, BigDecimal limitAmount,
                           BigDecimal prospectiveTotal, double prospectivePercent) {
        this.level = level;
        this.message = message;
        this.formula = formula;
        this.category = category;
        this.spentAmount = spentAmount != null ? spentAmount.setScale(2, RoundingMode.HALF_UP) : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        this.newAmount = newAmount != null ? newAmount.setScale(2, RoundingMode.HALF_UP) : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        this.limitAmount = limitAmount != null ? limitAmount.setScale(2, RoundingMode.HALF_UP) : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        this.prospectiveTotal = prospectiveTotal != null ? prospectiveTotal.setScale(2, RoundingMode.HALF_UP) : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        this.prospectivePercent = prospectivePercent;
    }

    public static String formatCurrency(BigDecimal val) {
        if (val == null) {
            return "₹0";
        }
        val = val.setScale(2, RoundingMode.HALF_UP);
        if (val.stripTrailingZeros().scale() <= 0) {
            return String.format("₹%,.0f", val.doubleValue());
        } else {
            return String.format("₹%,.2f", val.doubleValue());
        }
    }

    public static String buildFormula(BigDecimal spent, BigDecimal newAmt, BigDecimal total, BigDecimal limit) {
        return String.format("%s spent + %s new = %s of %s limit",
                formatCurrency(spent), formatCurrency(newAmt), formatCurrency(total), formatCurrency(limit));
    }

    public boolean isOverLimit() {
        return LEVEL_OVER_LIMIT.equalsIgnoreCase(level) || "over_limit".equalsIgnoreCase(level);
    }

    public boolean isNearLimit() {
        return LEVEL_NEAR_LIMIT.equalsIgnoreCase(level) || "near_limit".equalsIgnoreCase(level);
    }

    public JSONObject toJSON() {
        JSONObject obj = new JSONObject();
        obj.put("level", level);
        obj.put("isOverLimit", isOverLimit());
        obj.put("isNearLimit", isNearLimit());
        obj.put("message", message);
        obj.put("formula", formula);
        obj.put("category", category);
        obj.put("spentAmount", spentAmount != null ? spentAmount.doubleValue() : 0.0);
        obj.put("newAmount", newAmount != null ? newAmount.doubleValue() : 0.0);
        obj.put("limitAmount", limitAmount != null ? limitAmount.doubleValue() : 0.0);
        obj.put("prospectiveTotal", prospectiveTotal != null ? prospectiveTotal.doubleValue() : 0.0);
        obj.put("prospectivePercent", prospectivePercent);
        return obj;
    }

    // Getters and Setters
    public String getLevel() {
        return level;
    }

    public void setLevel(String level) {
        this.level = level;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }

    public String getFormula() {
        return formula;
    }

    public void setFormula(String formula) {
        this.formula = formula;
    }

    public String getCategory() {
        return category;
    }

    public void setCategory(String category) {
        this.category = category;
    }

    public BigDecimal getSpentAmount() {
        return spentAmount;
    }

    public void setSpentAmount(BigDecimal spentAmount) {
        this.spentAmount = spentAmount != null ? spentAmount.setScale(2, RoundingMode.HALF_UP) : null;
    }

    public BigDecimal getNewAmount() {
        return newAmount;
    }

    public void setNewAmount(BigDecimal newAmount) {
        this.newAmount = newAmount != null ? newAmount.setScale(2, RoundingMode.HALF_UP) : null;
    }

    public BigDecimal getLimitAmount() {
        return limitAmount;
    }

    public void setLimitAmount(BigDecimal limitAmount) {
        this.limitAmount = limitAmount != null ? limitAmount.setScale(2, RoundingMode.HALF_UP) : null;
    }

    public BigDecimal getProspectiveTotal() {
        return prospectiveTotal;
    }

    public void setProspectiveTotal(BigDecimal prospectiveTotal) {
        this.prospectiveTotal = prospectiveTotal != null ? prospectiveTotal.setScale(2, RoundingMode.HALF_UP) : null;
    }

    public double getProspectivePercent() {
        return prospectivePercent;
    }

    public void setProspectivePercent(double prospectivePercent) {
        this.prospectivePercent = prospectivePercent;
    }

    @Override
    public String toString() {
        return "SpendGuardAlert{" +
                "level='" + level + '\'' +
                ", message='" + message + '\'' +
                ", formula='" + formula + '\'' +
                ", category='" + category + '\'' +
                ", spentAmount=" + spentAmount +
                ", newAmount=" + newAmount +
                ", limitAmount=" + limitAmount +
                ", prospectiveTotal=" + prospectiveTotal +
                ", prospectivePercent=" + prospectivePercent +
                '}';
    }
}
