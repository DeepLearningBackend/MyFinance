package com.myfinance.dao.impl;

import com.myfinance.dao.interfaces.CashDAO;
import com.myfinance.exception.DatabaseException;
import com.myfinance.model.CashEntry;
import com.myfinance.util.DBConnection;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Raw JDBC implementation of {@link CashDAO}.
 * <p>
 * Every write that changes a user's physical cash balance also updates
 * {@code users.cash_in_hand} atomically so the running balance is always
 * consistent (no separate recalculation step needed).
 * </p>
 * Follows project golden rules:
 * <ul>
 *   <li>PreparedStatement for every query — no string concatenation in SQL</li>
 *   <li>try-with-resources on every Connection and PreparedStatement</li>
 *   <li>Throws {@link DatabaseException} (RuntimeException) on unexpected failure</li>
 * </ul>
 */
public class CashDAOImpl implements CashDAO {

    // ── INSERT ────────────────────────────────────────────────────────────

    @Override
    public boolean save(CashEntry entry) throws SQLException {
        // Atomic transaction: inserts cash entry and updates cash_in_hand baseline
        try (Connection conn = DBConnection.getConnection()) {
            conn.setAutoCommit(false);
            try {
                boolean result = save(conn, entry);
                if (result) {
                    conn.commit();
                } else {
                    conn.rollback();
                }
                return result;
            } catch (Exception e) {
                conn.rollback();
                throw e;
            } finally {
                conn.setAutoCommit(true);
            }
        }
    }

    @Override
    public boolean save(Connection conn, CashEntry entry) throws SQLException {
        // 1. Insert the cash_entry row
        String insertSql = "INSERT INTO cash_entries (user_id, amount, category, entry_date, description) "
                + "VALUES (?, ?, ?, ?, ?)";
        try (PreparedStatement ps = conn.prepareStatement(insertSql, Statement.RETURN_GENERATED_KEYS)) {

            ps.setInt(1, entry.getUserId());
            ps.setBigDecimal(2, entry.getAmountBigDecimal() != null ? entry.getAmountBigDecimal().setScale(2, RoundingMode.HALF_UP) : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
            ps.setString(3, entry.getCategory());
            ps.setDate(4, Date.valueOf(entry.getEntryDate()));
            ps.setString(5, entry.getDescription());

            int rows = ps.executeUpdate();
            if (rows > 0) {
                try (ResultSet rs = ps.getGeneratedKeys()) {
                    if (rs.next()) {
                        entry.setId(rs.getInt(1));
                    }
                }
                // 2. Deduct from users.cash_in_hand
                deductCashInHand(conn, entry.getUserId(), entry.getAmount());
                return true;
            }
            return false;
        }
    }

    // ── SELECT ────────────────────────────────────────────────────────────

    @Override
    public CashEntry findById(int id) throws SQLException {
        try (Connection conn = DBConnection.getConnection()) {
            return findById(conn, id);
        }
    }

    @Override
    public CashEntry findById(Connection conn, int id) throws SQLException {
        String sql = "SELECT id, user_id, amount, category, entry_date, description, created_at "
                + "FROM cash_entries WHERE id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return mapRow(rs);
                }
            }
        }
        return null;
    }

    @Override
    public List<CashEntry> findByUserId(int userId) throws SQLException {
        String sql = "SELECT id, user_id, amount, category, entry_date, description, created_at "
                + "FROM cash_entries WHERE user_id = ? ORDER BY entry_date DESC, created_at DESC";
        List<CashEntry> list = new ArrayList<>();
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(mapRow(rs));
                }
            }
        }
        return list;
    }

    @Override
    public List<CashEntry> findByUserIdAndMonth(int userId, int month, int year) throws SQLException {
        String sql = "SELECT id, user_id, amount, category, entry_date, description, created_at "
                + "FROM cash_entries "
                + "WHERE user_id = ? AND MONTH(entry_date) = ? AND YEAR(entry_date) = ? "
                + "ORDER BY entry_date DESC, created_at DESC";
        List<CashEntry> list = new ArrayList<>();
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, userId);
            ps.setInt(2, month);
            ps.setInt(3, year);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(mapRow(rs));
                }
            }
        }
        return list;
    }

    // ── UPDATE ────────────────────────────────────────────────────────────

    @Override
    public boolean update(CashEntry entry) throws SQLException {
        try (Connection conn = DBConnection.getConnection()) {
            conn.setAutoCommit(false);
            try {
                boolean result = update(conn, entry);
                if (result) {
                    conn.commit();
                } else {
                    conn.rollback();
                }
                return result;
            } catch (Exception e) {
                conn.rollback();
                throw e;
            } finally {
                conn.setAutoCommit(true);
            }
        }
    }

    @Override
    public boolean update(Connection conn, CashEntry entry) throws SQLException {
        // Fetch old amount first so we can reconcile cash_in_hand
        CashEntry old = findById(conn, entry.getId());
        if (old == null || old.getUserId() != entry.getUserId()) {
            return false; // security: must own the row
        }

        String sql = "UPDATE cash_entries SET amount = ?, category = ?, entry_date = ?, description = ? "
                + "WHERE id = ? AND user_id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setBigDecimal(1, entry.getAmountBigDecimal() != null ? entry.getAmountBigDecimal().setScale(2, RoundingMode.HALF_UP) : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
            ps.setString(2, entry.getCategory());
            ps.setDate(3, Date.valueOf(entry.getEntryDate()));
            ps.setString(4, entry.getDescription());
            ps.setInt(5, entry.getId());
            ps.setInt(6, entry.getUserId());

            int rows = ps.executeUpdate();
            if (rows > 0) {
                // Adjust cash_in_hand: restore old amount then deduct new
                BigDecimal oldAmt = old.getAmountBigDecimal() != null ? old.getAmountBigDecimal() : BigDecimal.ZERO;
                BigDecimal newAmt = entry.getAmountBigDecimal() != null ? entry.getAmountBigDecimal() : BigDecimal.ZERO;
                BigDecimal diff = oldAmt.subtract(newAmt).setScale(2, RoundingMode.HALF_UP);
                if (diff.compareTo(BigDecimal.ZERO) != 0) {
                    adjustCashInHand(conn, entry.getUserId(), diff); // positive diff → restore balance
                }
                return true;
            }
            return false;
        }
    }

    // ── DELETE ────────────────────────────────────────────────────────────

    @Override
    public boolean delete(int id, int userId) throws SQLException {
        try (Connection conn = DBConnection.getConnection()) {
            conn.setAutoCommit(false);
            try {
                boolean result = delete(conn, id, userId);
                if (result) {
                    conn.commit();
                } else {
                    conn.rollback();
                }
                return result;
            } catch (Exception e) {
                conn.rollback();
                throw e;
            } finally {
                conn.setAutoCommit(true);
            }
        }
    }

    @Override
    public boolean delete(Connection conn, int id, int userId) throws SQLException {
        // Read the amount before deleting so we can restore cash_in_hand
        CashEntry entry = findById(conn, id);
        if (entry == null || entry.getUserId() != userId) {
            return false; // not found or wrong user
        }

        String sql = "DELETE FROM cash_entries WHERE id = ? AND user_id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            ps.setInt(2, userId);
            int rows = ps.executeUpdate();
            if (rows > 0) {
                // Restore the deleted amount back to cash_in_hand
                adjustCashInHand(conn, userId, entry.getAmount());
                return true;
            }
            return false;
        }
    }

    // ── cash_in_hand helpers ──────────────────────────────────────────────

    @Override
    public boolean setCashInHand(int userId, BigDecimal amount) throws SQLException {
        String sql = "UPDATE users SET cash_in_hand = ? WHERE id = ?";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setBigDecimal(1, amount != null ? amount.setScale(2, RoundingMode.HALF_UP) : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
            ps.setInt(2, userId);
            return ps.executeUpdate() > 0;
        }
    }

    @Override
    public boolean deductCashInHand(Connection conn, int userId, BigDecimal amount) throws SQLException {
        String sql = "UPDATE users SET cash_in_hand = cash_in_hand - ? WHERE id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setBigDecimal(1, amount != null ? amount.setScale(2, RoundingMode.HALF_UP) : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
            ps.setInt(2, userId);
            return ps.executeUpdate() > 0;
        }
    }

    @Override
    public boolean adjustCashInHand(Connection conn, int userId, BigDecimal delta) throws SQLException {
        String sql = "UPDATE users SET cash_in_hand = cash_in_hand + ? WHERE id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setBigDecimal(1, delta != null ? delta.setScale(2, RoundingMode.HALF_UP) : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
            ps.setInt(2, userId);
            return ps.executeUpdate() > 0;
        }
    }

    @Override
    public BigDecimal getCashInHand(int userId) throws SQLException {
        try (Connection conn = DBConnection.getConnection()) {
            return getCashInHand(conn, userId);
        }
    }

    @Override
    public BigDecimal getCashInHand(Connection conn, int userId) throws SQLException {
        String sql = "SELECT cash_in_hand FROM users WHERE id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    BigDecimal val = rs.getBigDecimal("cash_in_hand");
                    return val != null ? val.setScale(2, RoundingMode.HALF_UP) : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
                }
            }
        }
        return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
    }

    @Override
    public BigDecimal getTotalSpentByMonth(int userId, int month, int year) throws SQLException {
        String sql = "SELECT COALESCE(SUM(amount), 0) FROM cash_entries "
                + "WHERE user_id = ? AND MONTH(entry_date) = ? AND YEAR(entry_date) = ?";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, userId);
            ps.setInt(2, month);
            ps.setInt(3, year);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    BigDecimal val = rs.getBigDecimal(1);
                    return val != null ? val.setScale(2, RoundingMode.HALF_UP) : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
                }
            }
        }
        return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
    }

    @Override
    public BigDecimal getTotalSpentAllTime(int userId) throws SQLException {
        String sql = "SELECT COALESCE(SUM(amount), 0) FROM cash_entries WHERE user_id = ?";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    BigDecimal val = rs.getBigDecimal(1);
                    return val != null ? val.setScale(2, RoundingMode.HALF_UP) : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
                }
            }
        }
        return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
    }

    // ── private helpers ───────────────────────────────────────────────────

    /** Deduct {@code amount} from cash_in_hand (called on save). */
    private void deductCashInHand(int userId, BigDecimal amount) throws SQLException {
        String sql = "UPDATE users SET cash_in_hand = cash_in_hand - ? WHERE id = ?";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setBigDecimal(1, amount != null ? amount.setScale(2, RoundingMode.HALF_UP) : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
            ps.setInt(2, userId);
            ps.executeUpdate();
        }
    }

    /** Add {@code delta} to cash_in_hand (positive = restore, negative = deduct). */
    private void adjustCashInHand(int userId, BigDecimal delta) throws SQLException {
        String sql = "UPDATE users SET cash_in_hand = cash_in_hand + ? WHERE id = ?";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setBigDecimal(1, delta != null ? delta.setScale(2, RoundingMode.HALF_UP) : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
            ps.setInt(2, userId);
            ps.executeUpdate();
        }
    }

    /** Map a ResultSet row → CashEntry. */
    private CashEntry mapRow(ResultSet rs) throws SQLException {
        int id = rs.getInt("id");
        int userId = rs.getInt("user_id");
        BigDecimal amount = rs.getBigDecimal("amount");
        String category = rs.getString("category");
        LocalDate entryDate = rs.getDate("entry_date").toLocalDate();
        String description = rs.getString("description");
        Timestamp ts = rs.getTimestamp("created_at");
        return new CashEntry(id, userId, amount != null ? amount.setScale(2, RoundingMode.HALF_UP) : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
                category, entryDate, description,
                ts != null ? ts.toLocalDateTime() : null);
    }
}
