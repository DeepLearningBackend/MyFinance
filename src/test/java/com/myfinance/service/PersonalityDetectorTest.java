package com.myfinance.service;

import com.myfinance.model.PersonalityReport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("PersonalityDetector Unit and Edge Case Tests")
class PersonalityDetectorTest {

    private PersonalityDetector detector;

    @BeforeEach
    void setUp() {
        detector = new PersonalityDetector();
    }

    @Test
    @DisplayName("Empty or zero aggregates returns default Planner")
    void testZeroOrEmptyAggregatesReturnsDefaultPlanner() {
        Map<String, Object> aggregates = new HashMap<>();
        aggregates.put("category_totals", new HashMap<String, BigDecimal>());
        aggregates.put("weekend_total", BigDecimal.ZERO);
        aggregates.put("weekday_total", BigDecimal.ZERO);
        aggregates.put("total_expenses", 0);

        PersonalityReport report = detector.detect(1, aggregates, 0, 11, 2026);

        assertNotNull(report);
        assertEquals("Planner", report.getPersonalityType());
        assertEquals("—", report.getTopCategory());
        assertEquals(0.0, report.getTopCategoryPercent(), 0.001);
    }

    @Test
    @DisplayName("Food dominant spend produces Foodie personality")
    void testFoodDominantSpendProducesFoodie() {
        Map<String, BigDecimal> categoryTotals = new LinkedHashMap<>();
        categoryTotals.put("Food & Dining", new BigDecimal("4000.00")); // 40%
        categoryTotals.put("Bills & Utilities", new BigDecimal("3000.00"));
        categoryTotals.put("Other", new BigDecimal("3000.00"));

        Map<String, Object> aggregates = new HashMap<>();
        aggregates.put("category_totals", categoryTotals);
        aggregates.put("weekend_total", new BigDecimal("2000.00"));
        aggregates.put("weekday_total", new BigDecimal("8000.00"));
        aggregates.put("total_expenses", 15);

        PersonalityReport report = detector.detect(1, aggregates, 10, 11, 2026);

        assertNotNull(report);
        assertEquals("Foodie", report.getPersonalityType());
        assertEquals("Food & Dining", report.getTopCategory());
        assertEquals(40.0, report.getTopCategoryPercent(), 0.1);
        assertTrue(report.getScores().get("Foodie") >= 40);
    }

    @Test
    @DisplayName("Shopping dominant spend produces Impulsive Shopper")
    void testShoppingDominantSpendProducesImpulsiveShopper() {
        Map<String, BigDecimal> categoryTotals = new LinkedHashMap<>();
        categoryTotals.put("Shopping", new BigDecimal("5000.00")); // 50%
        categoryTotals.put("Transport", new BigDecimal("2000.00"));
        categoryTotals.put("Food & Dining", new BigDecimal("3000.00"));

        Map<String, Object> aggregates = new HashMap<>();
        aggregates.put("category_totals", categoryTotals);
        aggregates.put("weekend_total", new BigDecimal("3000.00"));
        aggregates.put("weekday_total", new BigDecimal("7000.00"));
        aggregates.put("total_expenses", 20);

        PersonalityReport report = detector.detect(1, aggregates, 12, 11, 2026);

        assertNotNull(report);
        assertEquals("Impulsive Shopper", report.getPersonalityType());
        assertEquals("Shopping", report.getTopCategory());
        assertEquals(50.0, report.getTopCategoryPercent(), 0.1);
    }

    @Test
    @DisplayName("Equal weekend and weekday totals calculate percentages properly without false bonus")
    void testEqualWeekendAndWeekdayTotals() {
        Map<String, BigDecimal> categoryTotals = new LinkedHashMap<>();
        categoryTotals.put("Food & Dining", new BigDecimal("2500.00"));
        categoryTotals.put("Rent & Housing", new BigDecimal("7500.00"));

        Map<String, Object> aggregates = new HashMap<>();
        aggregates.put("category_totals", categoryTotals);
        // Equal weekend and weekday: 5000 each = 50% weekend, so no >= 55% weekend bonus
        aggregates.put("weekend_total", new BigDecimal("5000.00"));
        aggregates.put("weekday_total", new BigDecimal("5000.00"));
        aggregates.put("total_expenses", 10);

        PersonalityReport report = detector.detect(1, aggregates, 8, 11, 2026);

        assertNotNull(report);
        assertEquals("Foodie", report.getPersonalityType());
        // Food & Dining has 25% -> +20, Planner has base 10 -> Foodie wins
        assertEquals(20, report.getScores().get("Foodie"));
        assertEquals(10, report.getScores().get("Planner"));
    }

    @Test
    @DisplayName("Weekend spend >= 55% awards 20 points bonus to leader")
    void testWeekendSpendBonusAppliedWhenOverFiftyFivePercent() {
        Map<String, BigDecimal> categoryTotals = new LinkedHashMap<>();
        categoryTotals.put("Food & Dining", new BigDecimal("4000.00")); // 40% -> +40
        categoryTotals.put("Other", new BigDecimal("6000.00"));

        Map<String, Object> aggregates = new HashMap<>();
        aggregates.put("category_totals", categoryTotals);
        // Weekend 6000 vs Weekday 4000 -> 60% weekend >= 55%
        aggregates.put("weekend_total", new BigDecimal("6000.00"));
        aggregates.put("weekday_total", new BigDecimal("4000.00"));
        aggregates.put("total_expenses", 15);

        PersonalityReport report = detector.detect(1, aggregates, 10, 11, 2026);

        assertNotNull(report);
        assertEquals("Foodie", report.getPersonalityType());
        // Foodie score: 40 (category) + 20 (weekend bonus) = 60
        assertEquals(60, report.getScores().get("Foodie"));
    }

    @Test
    @DisplayName("Backward compatibility: works seamlessly if legacy Double values are provided in map")
    void testBackwardCompatibilityWithDoubleValues() {
        Map<String, Object> aggregates = new HashMap<>();
        Map<String, Double> legacyTotals = new HashMap<>();
        legacyTotals.put("Food & Dining", 4000.0);
        legacyTotals.put("Other", 6000.0);
        aggregates.put("category_totals", legacyTotals);
        aggregates.put("weekend_total", 2000.0);
        aggregates.put("weekday_total", 8000.0);
        aggregates.put("total_expenses", 8);

        PersonalityReport report = detector.detect(1, aggregates, 7, 11, 2026);

        assertNotNull(report);
        assertEquals("Foodie", report.getPersonalityType());
    }
}
