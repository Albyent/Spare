package app.spareledger.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

enum class LoanDirection(val label: String, val fundingLabel: String, val paymentLabel: String) {
    BORROWED("I borrowed", "Loan received", "Payment sent"),
    LENT("I lent", "Loan lent", "Payment received");

    internal fun fundingDelta(minor: Long) = if (this == BORROWED) minor else -minor
    internal fun paymentDelta(minor: Long) = -fundingDelta(minor)
}

@Entity(
    tableName = "loans",
    foreignKeys = [ForeignKey(entity = Account::class, parentColumns = ["id"], childColumns = ["accountId"])],
    indices = [Index("accountId")],
)
data class Loan(
    val counterparty: String,
    val direction: LoanDirection,
    val principalMinor: Long,
    val day: Long,
    val dueDay: Long? = null,
    val accountId: Long? = null,
    val note: String = "",
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
)

@Entity(
    tableName = "loan_payments",
    foreignKeys = [
        ForeignKey(entity = Loan::class, parentColumns = ["id"], childColumns = ["loanId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = Account::class, parentColumns = ["id"], childColumns = ["accountId"]),
    ],
    indices = [Index("loanId"), Index("accountId")],
)
data class LoanPayment(
    val loanId: Long,
    val minor: Long,
    val day: Long,
    val accountId: Long? = null,
    val note: String = "",
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
)

internal data class LoanBalance(val loan: Loan, val paid: Long) {
    val outstanding = loan.principalMinor - paid
}

internal sealed interface ActivityItem {
    val day: Long
    val id: Long

    data class Transaction(val entry: LedgerEntry) : ActivityItem {
        override val day get() = entry.day
        override val id get() = entry.id
    }

    data class LoanMovement(val loan: Loan, val payment: LoanPayment?, val accountId: Long) : ActivityItem {
        override val day get() = payment?.day ?: loan.day
        override val id get() = payment?.id ?: loan.id
        val label get() = if (payment == null) loan.direction.fundingLabel else loan.direction.paymentLabel
        val delta get() = payment?.let { loan.direction.paymentDelta(it.minor) } ?: loan.direction.fundingDelta(loan.principalMinor)
        val note get() = payment?.note ?: loan.note
    }
}

internal fun LedgerSnapshot.loanBalance(loan: Loan): LoanBalance =
    LoanBalance(loan, paymentsByLoan[loan.id].orEmpty().sumOf(LoanPayment::minor))

internal fun validateLoan(loan: Loan, accounts: Map<Long, Account>) {
    require(loan.counterparty.isNotBlank() && loan.counterparty.length <= MAX_PAYEE_LENGTH)
    require(loan.principalMinor in 1..MAX_MINOR && loan.day in supportedDays)
    require(loan.dueDay == null || loan.dueDay in loan.day..supportedDays.last)
    require(loan.accountId == null || loan.accountId in accounts)
    require(loan.note.length <= MAX_NOTE_LENGTH)
}

internal fun validateLoanPayment(payment: LoanPayment, loan: Loan, accounts: Map<Long, Account>) {
    require(payment.loanId == loan.id)
    require(payment.minor in 1..MAX_MINOR && payment.day in loan.day..supportedDays.last)
    require(payment.accountId == null || payment.accountId in accounts)
    require(payment.note.length <= MAX_NOTE_LENGTH)
}
