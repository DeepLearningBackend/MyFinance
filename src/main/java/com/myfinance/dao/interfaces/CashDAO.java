package com.myfinance.dao.interfaces;

import com.myfinance.model.CashEntry;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;

/**
 * Data Access Object for {@link CashEntry} entities and the users.cash_in_hand baseline.
 * Innovation 2: Cash Tracker.
 */
public interface CashDAO {

    /** Save a new cash entry and atomically decrement users.cash_in_hand. */
    boolean save(CashEntry entry) throws SQLException;

    /** Save a new cash entry using an existing connection. */
    default boolean save(Connection conn, CashEntry entry) throws SQLException {
        return save(entry);
    }

    /** Find an entry by primary key. */
    CashEntry findById(int id) throws SQLException;

    /** Find an entry by primary key using an existing connection. */
    default CashEntry findById(Connection conn, int id) throws SQLException {
        return findById(id);
    }

    /** All cash entries for a user, newest first. */
    List<CashEntry> findByUserId(int userId) throws SQLException;

    /** Cash entries for a specific calendar month / year. */
    List<CashEntry> findByUserIdAndMonth(int userId, int month, int year) throws SQLException;

    /** Update description / category of an existing entry. */
    boolean update(CashEntry entry) throws SQLException;

    /** Update description / category of an existing entry using an existing connection. */
    default boolean update(Connection conn, CashEntry entry) throws SQLException {
        return update(entry);
    }

    /** Delete one cash entry and restore its amount to users.cash_in_hand. */
    boolean delete(int id, int userId) throws SQLException;

    /** Delete one cash entry using an existing connection. */
    default boolean delete(Connection conn, int id, int userId) throws SQLException {
        return delete(id, userId);
    }

    // ── cash_in_hand helpers ──────────────────────────────────────────────

    /** Set the users.cash_in_hand to an absolute amount (beginning-of-month reset). */
    boolean setCashInHand(int userId, BigDecimal amount) throws SQLException;

    /** Deduct amount from users.cash_in_hand using an existing connection. */
    boolean deductCashInHand(Connection conn, int userId, BigDecimal amount) throws SQLException;

    /** Adjust amount in users.cash_in_hand using an existing connection. */
    boolean adjustCashInHand(Connection conn, int userId, BigDecimal amount) throws SQLException;

    /** Read the current cash_in_hand for a user. */
    BigDecimal getCashInHand(int userId) throws SQLException;
    default BigDecimal getCashInHandBigDecimal(int userId) throws SQLException {
        return getCashInHand(userId);
    }

    /** Read the current cash_in_hand for a user using an existing connection. */
    BigDecimal getCashInHand(Connection conn, int userId) throws SQLException;
    default BigDecimal getCashInHandBigDecimal(Connection conn, int userId) throws SQLException {
        return getCashInHand(conn, userId);
    }

    // ── aggregates ────────────────────────────────────────────────────────

    /** Total cash spent in a given month / year. */
    BigDecimal getTotalSpentByMonth(int userId, int month, int year) throws SQLException;
    default BigDecimal getTotalSpentBigDecimalByMonth(int userId, int month, int year) throws SQLException {
        return getTotalSpentByMonth(userId, month, year);
    }

    /** Total cash spent across all time. */
    BigDecimal getTotalSpentAllTime(int userId) throws SQLException;
    default BigDecimal getTotalSpentBigDecimalAllTime(int userId) throws SQLException {
        return getTotalSpentAllTime(userId);
    }
}
