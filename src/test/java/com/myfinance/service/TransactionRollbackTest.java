package com.myfinance.service;

import com.myfinance.dao.impl.BudgetDAOImpl;
import com.myfinance.dao.impl.CashDAOImpl;
import com.myfinance.dao.impl.ExpenseDAOImpl;
import com.myfinance.dao.impl.SmsDAOImpl;
import com.myfinance.dao.impl.UserDAOImpl;
import com.myfinance.dao.interfaces.BudgetDAO;
import com.myfinance.dao.interfaces.CashDAO;
import com.myfinance.dao.interfaces.ExpenseDAO;
import com.myfinance.dao.interfaces.SmsDAO;
import com.myfinance.dao.interfaces.UserDAO;
import com.myfinance.exception.DatabaseException;
import com.myfinance.model.CashEntry;
import com.myfinance.model.Expense;
import com.myfinance.model.SmsQueueItem;
import com.myfinance.model.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("Transaction Rollback Tests (H2 Database)")
class TransactionRollbackTest {

    private UserDAO userDAO;
    private ExpenseDAO expenseDAO;
    private CashDAO cashDAO;
    private SmsDAO smsDAO;
    private User testUser;

    @BeforeEach
    void setUp() throws SQLException {
        userDAO = new UserDAOImpl();
        expenseDAO = new ExpenseDAOImpl();
        cashDAO = new CashDAOImpl();
        smsDAO = new SmsDAOImpl();

        // Create a distinct user for the test
        String email = "tx_user_" + UUID.randomUUID().toString().substring(0, 8) + "@example.com";
        testUser = new User("Tx User", email, "secret123", User.Role.USER, User.Status.ACTIVE);
        testUser.setCashInHand(5000.0);
        userDAO.save(testUser);
    }

    @Test
    @DisplayName("Expense insertion rolls back when budget synchronization fails")
    void testExpenseRollbackWhenBudgetSyncFails() {
        // BudgetDAO subclass that throws an exception during recalculateSpentAmountForMonth
        BudgetDAO failingBudgetDAO = new BudgetDAOImpl() {
            @Override
            public boolean recalculateSpentAmountForMonth(Connection conn, int userId, String category, int month, int year) throws SQLException {
                throw new SQLException("Simulated budget sync failure for transaction rollback test");
            }
        };

        ExpenseService service = new ExpenseService(expenseDAO, failingBudgetDAO);
        Expense expense = new Expense(testUser.getId(), "Tx Test Dinner", 350.0, "Food & Dining", LocalDate.now(), "MANUAL", null, "Testing rollback");

        // The addExpense operation must throw DatabaseException due to budget failure
        assertThrows(DatabaseException.class, () -> service.addExpense(expense));

        // Verify that the expense was rolled back and NOT saved in the database
        try {
            List<Expense> expenses = expenseDAO.findByUserId(testUser.getId());
            assertTrue(expenses.isEmpty(), "Expense record must NOT be persisted when budget sync fails");
        } catch (SQLException e) {
            fail("Querying expenses failed: " + e.getMessage());
        }
    }

    @Test
    @DisplayName("Cash expense rolls back when cash_in_hand deduction fails")
    void testCashExpenseRollbackWhenDeductionFails() {
        // CashDAO subclass that throws an exception during deductCashInHand
        CashDAO failingCashDAO = new CashDAOImpl() {
            @Override
            public boolean deductCashInHand(Connection conn, int userId, double amount) throws SQLException {
                throw new SQLException("Simulated cash_in_hand deduction failure");
            }
        };

        CashService service = new CashService(failingCashDAO);
        CashEntry entry = new CashEntry(testUser.getId(), 200.0, "Food & Dining", LocalDate.now(), "Coffee with cash");

        assertThrows(DatabaseException.class, () -> service.addCashExpense(entry));

        // Verify that the cash entry was NOT saved and cash in hand remains unchanged
        try {
            List<CashEntry> entries = cashDAO.findByUserId(testUser.getId());
            assertTrue(entries.isEmpty(), "Cash entry must NOT be saved when balance deduction fails");

            double currentCash = cashDAO.getCashInHand(testUser.getId());
            assertEquals(5000.0, currentCash, 0.001, "Cash in hand must remain at initial amount after rollback");
        } catch (SQLException e) {
            fail("Querying cash entries failed: " + e.getMessage());
        }
    }

    @Test
    @DisplayName("SMS confirmation rolls back expense when SMS status update fails")
    void testSmsConfirmationRollbackWhenStatusUpdateFails() throws SQLException {
        // Enqueue an SMS item
        SmsQueueItem item = new SmsQueueItem(testUser.getId(), "Debited INR 500 at Store", 500.0, "Store", "UPI123456");
        item.setStatus(SmsQueueItem.Status.PENDING);
        boolean enqueued = smsDAO.insert(item);
        assertTrue(enqueued);
        assertTrue(item.getId() > 0);

        // Failing SmsDAO where updateStatus throws SQLException
        SmsDAO failingSmsDAO = new SmsDAOImpl() {
            @Override
            public boolean updateStatus(Connection conn, int id, SmsQueueItem.Status status) throws SQLException {
                throw new SQLException("Simulated SMS status update failure");
            }
        };

        ExpenseService expenseService = new ExpenseService(expenseDAO, new BudgetDAOImpl());
        Expense expense = new Expense(testUser.getId(), "Store", 500.0, "Shopping", LocalDate.now(), "SMS_SYNC", "UPI123456", "Auto SMS");

        assertThrows(DatabaseException.class, () ->
                expenseService.confirmSmsAndCreateExpense(item.getId(), expense, failingSmsDAO)
        );

        // Verify that the expense was rolled back
        List<Expense> expenses = expenseDAO.findByUserId(testUser.getId());
        assertTrue(expenses.isEmpty(), "Expense must NOT be saved when SMS confirmation update fails");

        // Verify SMS queue item status remains PENDING
        SmsQueueItem retrieved = smsDAO.findById(item.getId());
        assertNotNull(retrieved);
        assertEquals(SmsQueueItem.Status.PENDING, retrieved.getStatus(), "SMS status must remain PENDING after rollback");
    }
}
