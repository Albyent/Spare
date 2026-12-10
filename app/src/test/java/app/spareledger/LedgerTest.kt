package app.spareledger

import app.spareledger.data.Account
import app.spareledger.data.AccountKind
import app.spareledger.data.Category
import app.spareledger.data.CategoryKind
import app.spareledger.data.DateSpan
import app.spareledger.data.EntryKind
import app.spareledger.data.Glyph
import app.spareledger.data.LedgerConfig
import app.spareledger.data.LedgerEntry
import app.spareledger.data.LedgerSnapshot
import app.spareledger.data.Loan
import app.spareledger.data.LoanDirection
import app.spareledger.data.LoanPayment
import app.spareledger.data.Money
import app.spareledger.data.MonthlyBudget
import app.spareledger.data.MonthlyLimit
import app.spareledger.data.balances
import app.spareledger.data.limitsFor
import app.spareledger.data.loanBalance
import app.spareledger.data.periodTotals
import app.spareledger.data.spending
import app.spareledger.data.spendingTrend
import app.spareledger.data.validateEntry
import app.spareledger.data.writeLedgerCsv
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.StringWriter
import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale

class LedgerTest {
    private val today = LocalDate.of(2026, 11, 25)
    private val month = YearMonth.from(today)
    private val bank = Account("Bank", AccountKind.BANK, 50_000, id = 1)
    private val card = Account("Card", AccountKind.CARD, 0, id = 2)
    private val groceries = Category("Groceries", CategoryKind.EXPENSE, Glyph.GROCERIES, id = 1)
    private val salary = Category("Salary", CategoryKind.INCOME, Glyph.INCOME, id = 2)
    private val purchase = LedgerEntry(
        EntryKind.EXPENSE, 12_500, today.minusDays(2).toEpochDay(), card.id, categoryId = groceries.id, id = 1,
    )
    private val payment = LedgerEntry(
        EntryKind.TRANSFER, 12_500, today.toEpochDay(), bank.id, destinationId = card.id, id = 2,
    )

    @Test
    fun cardPaymentUpdatesBothBalancesAndCountsPurchaseOnce() {
        val ledger = ledger(purchase, payment)
        assertEquals(12_500L, ledger.spending(month, today).spent)
        assertEquals(mapOf(bank.id to 37_500L, card.id to 0L), ledger.balances(today))
    }

    @Test
    fun editingAndRemovingATransferChangesBothSidesTogether() {
        val edited = ledger(purchase, payment.copy(minor = 7_500))
        assertEquals(mapOf(bank.id to 42_500L, card.id to -5_000L), edited.balances(today))
        assertEquals(12_500L, edited.spending(month, today).spent)
        assertEquals(mapOf(bank.id to 50_000L, card.id to -12_500L), ledger(purchase).balances(today))
    }

    @Test
    fun refundsReduceSpendingOnTheDateTheRefundWasReceived() {
        val refund = purchase.copy(kind = EntryKind.REFUND, minor = 2_000, day = today.toEpochDay(), id = 3)
        val oldPurchase = purchase.copy(day = month.minusMonths(1).atEndOfMonth().toEpochDay())
        val income = LedgerEntry(
            EntryKind.INCOME, 30_000, today.toEpochDay(), bank.id, categoryId = salary.id, id = 4,
        )
        val future = purchase.copy(id = 5, day = today.plusDays(1).toEpochDay())
        val data = ledger(oldPurchase, refund, income, future).copy(
            budgets = listOf(MonthlyBudget(month.toString(), 20_000)),
        )
        assertEquals(-2_000L, data.spending(month, today).spent)
        assertEquals(22_000L, data.spending(month, today).remaining)
        assertEquals(12_500L, data.spending(month.minusMonths(1), today).spent)
        assertEquals(mapOf(bank.id to 80_000L, card.id to -10_500L), data.balances(today))
    }

    @Test
    fun monthlyBudgetUsesSpendingOnlyAndBelongsToTheSelectedMonth() {
        val income = LedgerEntry(
            EntryKind.INCOME, 30_000, today.toEpochDay(), bank.id, categoryId = salary.id, id = 3,
        )
        val previous = month.minusMonths(1)
        val data = ledger(purchase, payment, income).copy(
            budgets = listOf(MonthlyBudget(month.toString(), 15_000), MonthlyBudget(previous.toString(), 7_000)),
        )
        assertEquals(15_000L, data.spending(month, today).budget)
        assertEquals(2_500L, data.spending(month, today).remaining)
        assertEquals(7_000L, data.spending(previous, today).remaining)
        assertNull(data.spending(previous.minusMonths(1), today).remaining)
    }

    @Test
    fun zeroBudgetRemainsDistinctFromAnUnsetBudget() {
        val data = ledger(purchase).copy(budgets = listOf(MonthlyBudget(month.toString(), 0)))
        assertEquals(0L, data.spending(month, today).budget)
        assertEquals(-12_500L, data.spending(month, today).displayedRemaining)
        assertNull(ledger(purchase).spending(month, today).displayedRemaining)
    }

    @Test
    fun currentMonthRemainingIsLimitedBySpendableAccountBalances() {
        val wallet = Account("E-wallet", AccountKind.WALLET, 60_000, id = 3)
        val cash = Account("Cash", AccountKind.CASH, 10_000, id = 4)
        val archived = Account("Old account", AccountKind.BANK, 80_000, archived = true, id = 5)
        val expense = purchase.copy(accountId = wallet.id, minor = 20_000)
        val data = ledger(expense).copy(
            accounts = listOf(bank, wallet, cash, card.copy(openingMinor = 90_000), archived),
            budgets = listOf(MonthlyBudget(month.toString(), 200_000)),
        )
        val initial = data.spending(month, today)
        assertEquals(180_000L, initial.remaining)
        assertEquals(100_000L, initial.displayedRemaining)
        assertTrue(initial.limitedByFunds)

        val income = LedgerEntry(
            EntryKind.INCOME, 100_000, today.toEpochDay(), bank.id, categoryId = salary.id, id = 2,
        )
        val funded = data.copy(entries = listOf(expense, income)).spending(month, today)
        assertEquals(180_000L, funded.displayedRemaining)
        assertFalse(funded.limitedByFunds)
    }

    @Test
    fun zeroFundsCapTheCurrentMonthWithoutChangingHistoricalBudgets() {
        val previous = month.minusMonths(1)
        val data = ledger().copy(
            accounts = listOf(bank.copy(openingMinor = -5_000)),
            budgets = listOf(MonthlyBudget(month.toString(), 30_000), MonthlyBudget(previous.toString(), 40_000)),
        )
        val current = data.spending(month, today)
        assertEquals(0L, current.displayedRemaining)
        assertTrue(current.limitedByFunds)

        val historical = data.spending(previous, today)
        assertEquals(40_000L, historical.displayedRemaining)
        assertFalse(historical.limitedByFunds)
    }

    @Test
    fun monthlyLimitChangesAndRemovalsPreserveHistory() {
        val original = month.minusMonths(1)
        val data = ledger().copy(
            limits = listOf(
                MonthlyLimit(groceries.id, original.toString(), 20_000),
                MonthlyLimit(groceries.id, month.plusMonths(1).toString(), 0),
            ),
        )
        assertEquals(20_000L, data.limitsFor(original)[groceries.id])
        assertEquals(20_000L, data.limitsFor(month)[groceries.id])
        assertNull(data.limitsFor(month.plusMonths(1))[groceries.id])
        assertNull(data.limitsFor(original.minusMonths(1))[groceries.id])
    }

    @Test
    fun borrowedAndLentPaymentsChangeBalancesAndKeepSpendingAccurate() {
        val day = today.toEpochDay()
        val borrowed = Loan("Lender", LoanDirection.BORROWED, 20_000, day, accountId = bank.id, id = 1)
        val lent = Loan("Borrower", LoanDirection.LENT, 10_000, day, accountId = bank.id, id = 2)
        val trackingOnly = Loan("Old loan", LoanDirection.LENT, 7_000, day, id = 3)
        val data = ledger(
            purchase.copy(accountId = bank.id, day = day),
            LedgerEntry(EntryKind.INCOME, 30_000, day, bank.id, categoryId = salary.id, id = 2),
        ).copy(
            loans = listOf(borrowed, lent, trackingOnly),
            loanPayments = listOf(
                LoanPayment(borrowed.id, 5_000, day, bank.id, id = 1),
                LoanPayment(lent.id, 2_000, day, bank.id, id = 2),
                LoanPayment(trackingOnly.id, 7_000, day, id = 3),
            ),
        )
        assertEquals(74_500L, data.balances(today).getValue(bank.id))
        assertEquals(15_000L, data.loanBalance(borrowed).outstanding)
        assertEquals(8_000L, data.loanBalance(lent).outstanding)
        assertEquals(0L, data.loanBalance(trackingOnly).outstanding)
        val totals = data.periodTotals(DateSpan(day, day))
        assertEquals(12_500L, totals.spent)
        assertEquals(30_000L, totals.income)
        assertEquals(mapOf(groceries.id to 12_500L), totals.categories)
        assertEquals(6, data.activity.size)
        val csv = StringWriter()
        writeLedgerCsv(data, csv)
        assertTrue(csv.toString().contains("Payment sent,-50.00,PHP"))
        assertTrue(csv.toString().contains("Payment received,20.00,PHP"))
        assertFalse(csv.toString().contains("Old loan"))
    }

    @Test
    fun statsRangeAndTrendUseTheSameNetSpendingTotals() {
        val end = today.toEpochDay()
        val span = DateSpan(end - 6, end)
        val data = ledger(
            purchase.copy(day = span.first),
            purchase.copy(id = 2, kind = EntryKind.REFUND, day = end, minor = 1_500),
            purchase.copy(id = 3, day = span.first - 1),
            purchase.copy(id = 4, day = end + 1),
        )
        val totals = data.periodTotals(span)
        val trend = data.spendingTrend(span)
        assertEquals(11_000L, totals.spent)
        assertEquals(11_000L, totals.categories[groceries.id])
        assertEquals(7, trend.size)
        assertEquals(12_500L, trend.first().minor)
        assertEquals(-1_500L, trend.last().minor)
        assertEquals(totals.spent, trend.sumOf { it.minor })
    }

    @Test
    fun amountsUseExactCurrencyUnitsAndLocalizedDecimals() {
        val us = Money("USD", Locale.US)
        val de = Money("EUR", Locale.GERMANY)
        assertEquals(10L, us.parse("0.10"))
        assertEquals(20L, us.parse("0.20"))
        assertEquals(30L, us.parse("0.30"))
        assertEquals(12_345L, de.parse("123,45"))
        assertEquals(12_345L, de.parse("123.45"))
        assertEquals("123,45", de.input(12_345))
        assertEquals(-123L, us.parse("−1.23"))
        assertEquals(123L, Money("JPY", Locale.JAPAN).parse("123"))
        assertNull(Money("JPY", Locale.JAPAN).parse("1.23"))
        assertNull(us.parse("1.001"))
        assertNull(us.parse("1e4"))
        assertNull(us.parse("10000000000.00"))
    }

    @Test
    fun entryValidationRejectsInvalidLinks() {
        val data = ledger()
        assertThrows(IllegalArgumentException::class.java) {
            validateEntry(payment.copy(destinationId = bank.id), data.accountsById, data.categoriesById)
        }
        assertThrows(IllegalArgumentException::class.java) {
            validateEntry(purchase.copy(categoryId = salary.id), data.accountsById, data.categoriesById)
        }
        assertThrows(IllegalArgumentException::class.java) {
            validateEntry(payment.copy(destinationId = 999), data.accountsById, data.categoriesById)
        }
    }

    @Test
    fun csvKeepsTransfersAndTextSafeForSpreadsheets() {
        val writer = StringWriter()
        writeLedgerCsv(ledger(purchase.copy(payee = "Store, \"City\"", note = "=10+5"), payment), writer)
        val csv = writer.toString()
        assertTrue(csv.contains("Expense,-125.00,PHP,\"Card\",\"\",\"Groceries\",\"Store, \"\"City\"\"\",\"'=10+5\"\r\n"))
        assertTrue(csv.contains("Transfer,-125.00,PHP,\"Bank\",\"Card\""))
        assertEquals(3, csv.trim().lines().size)
    }

    private fun ledger(vararg entries: LedgerEntry) =
        LedgerSnapshot(LedgerConfig("PHP"), listOf(bank, card), listOf(groceries, salary), entries.toList(), emptyList())
}
