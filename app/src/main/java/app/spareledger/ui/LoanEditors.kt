package app.spareledger.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import app.spareledger.data.LedgerSnapshot
import app.spareledger.data.Loan
import app.spareledger.data.LoanDirection
import app.spareledger.data.LoanPayment
import app.spareledger.data.MAX_NOTE_LENGTH
import app.spareledger.data.MAX_PAYEE_LENGTH
import app.spareledger.data.Money
import app.spareledger.data.supportedDays
import java.time.LocalDate

private enum class LoanPicker { ACCOUNT, DATE, DUE, DELETE }

@Composable
internal fun LoanEditor(
    data: LedgerSnapshot,
    loan: Loan?,
    money: Money,
    today: LocalDate,
    busy: Boolean,
    error: String?,
    onClose: () -> Unit,
    onSave: (Loan) -> Unit,
    onDelete: (Long) -> Unit,
) {
    val now = today.toEpochDay()
    var direction by rememberSaveable { mutableStateOf(loan?.direction ?: LoanDirection.BORROWED) }
    var counterparty by rememberSaveable { mutableStateOf(loan?.counterparty.orEmpty()) }
    var amount by rememberSaveable { mutableStateOf(loan?.let { money.input(it.principalMinor) }.orEmpty()) }
    var day by rememberSaveable { mutableStateOf(loan?.day ?: now) }
    var due by rememberSaveable { mutableStateOf(loan?.dueDay) }
    var accountId by rememberSaveable { mutableStateOf(loan?.accountId) }
    var note by rememberSaveable { mutableStateOf(loan?.note.orEmpty()) }
    var picker by rememberSaveable { mutableStateOf<LoanPicker?>(null) }
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val payments = loan?.let { data.paymentsByLoan[it.id] }.orEmpty()
    val paid = payments.sumOf(LoanPayment::minor)
    val last = minOf(now, payments.minOfOrNull(LoanPayment::day) ?: now)
    val minor = money.parse(amount)
    val validDue = due?.let { it >= day } ?: true
    val borrowed = direction == LoanDirection.BORROWED
    val accountLabel = if (borrowed) "Received into" else "Lent from"

    fun choose(next: LoanPicker) {
        focus.clearFocus()
        keyboard?.hide()
        picker = next
    }

    EditorFrame(
        title = if (loan == null) "New loan" else "Edit loan", busy = busy, error = error,
        action = "Save loan", canSave = counterparty.isNotBlank() && minor != null && minor > 0 &&
            minor >= paid && day <= last && validDue,
        onClose = onClose,
        onSave = {
            if (minor != null) {
                onSave(Loan(counterparty.trim(), direction, minor, day, due, accountId, note.trim(), loan?.id ?: 0))
            }
        },
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            LoanDirection.entries.forEach { option ->
                FilterChip(
                    selected = direction == option, onClick = { direction = option },
                    enabled = payments.isEmpty(), label = { Text(option.label) },
                )
            }
        }
        OutlinedTextField(
            counterparty, { if (it.length <= MAX_PAYEE_LENGTH) counterparty = it },
            Modifier.fillMaxWidth(), label = { Text(if (borrowed) "Lender" else "Borrower") },
            singleLine = true, shape = MaterialTheme.shapes.small,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next),
        )
        AmountField(
            "Loan amount", amount, money, { amount = it }, large = true,
            hint = if (paid > 0) "Already repaid " + money.format(paid) else null,
        )
        PickField(accountLabel, data.accountsById[accountId]?.name ?: "Tracking only", { choose(LoanPicker.ACCOUNT) })
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.weight(1f)) {
                PickField("Loan date", loanDate(day), { choose(LoanPicker.DATE) })
            }
            Box(Modifier.weight(1f)) {
                PickField("Due date", due?.let(::loanDate) ?: "Optional", { choose(LoanPicker.DUE) })
            }
        }
        if (!validDue) Text("Choose a due date on or after the loan date.", color = MaterialTheme.colorScheme.error)
        if (due != null) TextButton(onClick = { due = null }) { Text("Clear due date") }
        LoanNoteField(note) { note = it }
        if (loan != null) {
            EditorOption("Delete loan", Icons.Outlined.DeleteOutline, !busy) { choose(LoanPicker.DELETE) }
        }
    }

    when (picker) {
        LoanPicker.ACCOUNT -> LoanAccountDialog(data, accountLabel, accountId, loan?.accountId, { picker = null }) {
            accountId = it
            picker = null
        }
        LoanPicker.DATE -> EntryDateDialog(day, today, { picker = null }, { day = it; picker = null }, lastDay = last)
        LoanPicker.DUE -> EntryDateDialog(
            due ?: maxOf(now, day), today, { picker = null }, { due = it; picker = null },
            firstDay = day, lastDay = supportedDays.last,
        )
        LoanPicker.DELETE -> if (loan != null) {
            ConfirmLoanDelete(
                "Delete loan?",
                "This removes the loan and its payments and updates their linked account balances.",
                { picker = null },
                { picker = null; onDelete(loan.id) },
            )
        }
        null -> Unit
    }
}

@Composable
internal fun LoanPaymentEditor(
    data: LedgerSnapshot,
    loan: Loan,
    payment: LoanPayment?,
    money: Money,
    today: LocalDate,
    busy: Boolean,
    error: String?,
    onClose: () -> Unit,
    onSave: (LoanPayment) -> Unit,
    onDelete: (Long) -> Unit,
) {
    val now = today.toEpochDay()
    var amount by rememberSaveable { mutableStateOf(payment?.let { money.input(it.minor) }.orEmpty()) }
    var day by rememberSaveable { mutableStateOf(payment?.day ?: maxOf(now, loan.day)) }
    var accountId by rememberSaveable {
        mutableStateOf(
            if (payment != null) payment.accountId
            else loan.accountId?.takeIf { data.accountsById[it]?.archived == false },
        )
    }
    var note by rememberSaveable { mutableStateOf(payment?.note.orEmpty()) }
    var picker by rememberSaveable { mutableStateOf<LoanPicker?>(null) }
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val available = loan.principalMinor - data.paymentsByLoan[loan.id].orEmpty()
        .filter { it.id != payment?.id }.sumOf(LoanPayment::minor)
    val minor = money.parse(amount)
    val accountLabel = if (loan.direction == LoanDirection.BORROWED) "Paid from" else "Received into"

    fun choose(next: LoanPicker) {
        focus.clearFocus()
        keyboard?.hide()
        picker = next
    }

    EditorFrame(
        title = if (payment == null) "Record payment" else "Edit payment", busy = busy, error = error,
        action = "Save payment", canSave = minor != null && minor in 1..available && day in loan.day..now,
        onClose = onClose,
        onSave = {
            minor?.let { onSave(LoanPayment(loan.id, it, day, accountId, note.trim(), payment?.id ?: 0)) }
        },
    ) {
        Text(loan.direction.paymentLabel + " · " + loan.counterparty, style = MaterialTheme.typography.titleMedium)
        AmountField(
            "Payment amount", amount, money, { amount = it }, large = true,
            hint = "Up to " + money.format(available),
        )
        PickField(accountLabel, data.accountsById[accountId]?.name ?: "Tracking only", { choose(LoanPicker.ACCOUNT) })
        PickField("Payment date", loanDate(day), { choose(LoanPicker.DATE) })
        LoanNoteField(note) { note = it }
        if (payment != null) {
            EditorOption("Delete payment", Icons.Outlined.DeleteOutline, !busy) { choose(LoanPicker.DELETE) }
        }
    }

    when (picker) {
        LoanPicker.ACCOUNT -> LoanAccountDialog(data, accountLabel, accountId, payment?.accountId, { picker = null }) {
            accountId = it
            picker = null
        }
        LoanPicker.DATE -> EntryDateDialog(
            day, today, { picker = null }, { day = it; picker = null },
            firstDay = loan.day, lastDay = maxOf(loan.day, now),
        )
        LoanPicker.DELETE -> if (payment != null) {
            ConfirmLoanDelete(
                "Delete payment?", "This updates the loan and its linked account balance.",
                { picker = null }, { picker = null; onDelete(payment.id) },
            )
        }
        LoanPicker.DUE, null -> Unit
    }
}

@Composable
private fun LoanAccountDialog(
    data: LedgerSnapshot,
    title: String,
    selected: Long?,
    original: Long?,
    onClose: () -> Unit,
    onSelect: (Long?) -> Unit,
) {
    val options = listOf(null) + data.accounts.filter { !it.archived || it.id == original }.map { it.id }
    ChoiceDialog(
        title = title, options = options, label = { data.accountsById[it]?.name ?: "Tracking only" },
        selected = selected, onDismiss = onClose, onSelect = onSelect,
        badge = { id -> data.accountsById[id]?.let { IconBadge(it.kind.icon) } },
    )
}

@Composable
private fun LoanNoteField(note: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        note, { if (it.length <= MAX_NOTE_LENGTH) onChange(it) }, Modifier.fillMaxWidth(),
        label = { Text("Note (optional)") }, maxLines = 3, shape = MaterialTheme.shapes.small,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
    )
}

@Composable
private fun ConfirmLoanDelete(title: String, detail: String, onClose: () -> Unit, onDelete: () -> Unit) {
    AlertDialog(
        onDismissRequest = onClose, title = { Text(title) }, text = { Text(detail) },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancel") } },
        confirmButton = {
            TextButton(onClick = onDelete) { Text("Delete", color = MaterialTheme.colorScheme.error) }
        },
    )
}
