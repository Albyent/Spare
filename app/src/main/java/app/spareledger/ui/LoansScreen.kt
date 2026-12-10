package app.spareledger.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.spareledger.data.LedgerSnapshot
import app.spareledger.data.Loan
import app.spareledger.data.LoanBalance
import app.spareledger.data.LoanDirection
import app.spareledger.data.LoanPayment
import app.spareledger.data.Money
import app.spareledger.data.loanBalance
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@Composable
internal fun LoansScreen(
    data: LedgerSnapshot,
    today: LocalDate,
    money: Money,
    onAdd: () -> Unit,
    onLoan: (Long) -> Unit,
) {
    val loans = remember(data) { data.loans.map(data::loanBalance) }
    val open = remember(loans) {
        loans.filter { it.outstanding > 0 }
            .sortedWith(compareBy<LoanBalance> { it.loan.dueDay ?: Long.MAX_VALUE }.thenByDescending { it.loan.day })
    }
    val settled = loans.filter { it.outstanding == 0L }
    val borrowed = open.filter { it.loan.direction == LoanDirection.BORROWED }
    val lent = open.filter { it.loan.direction == LoanDirection.LENT }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            Modifier.widthIn(max = screenWidth).fillMaxSize(),
            contentPadding = PaddingValues(start = screenGutter, end = screenGutter, top = 6.dp, bottom = bottomSpace),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (loans.isEmpty()) {
                item { EmptyPanel(Icons.Outlined.AccountBalance, "No loans yet", action = "New loan", onAction = onAdd) }
            } else {
                item {
                    val colors = MaterialTheme.colorScheme
                    Surface(color = colors.primaryContainer, shape = MaterialTheme.shapes.extraLarge) {
                        Row(
                            Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            LoanMetric("You owe", money.format(borrowed.sumOf(LoanBalance::outstanding)), Modifier.weight(1f), colors.onPrimaryContainer)
                            LoanMetric("Owed to you", money.format(lent.sumOf(LoanBalance::outstanding)), Modifier.weight(1f), colors.onPrimaryContainer)
                        }
                    }
                }
                item { SectionTitle("Open loans", "New loan", onAdd) }
                if (open.isEmpty()) {
                    item {
                        Text("All loans settled", Modifier.padding(start = 3.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                if (borrowed.isNotEmpty()) {
                    item { LoanGroup("Borrowed", borrowed, today, money, onLoan) }
                }
                if (lent.isNotEmpty()) {
                    item { LoanGroup("Lent", lent, today, money, onLoan) }
                }
                if (settled.isNotEmpty()) {
                    item { LoanGroup("Settled", settled, today, money, onLoan) }
                }
            }
        }
    }
}

@Composable
private fun LoanGroup(title: String, loans: List<LoanBalance>, today: LocalDate, money: Money, onLoan: (Long) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, Modifier.padding(start = 2.dp), style = MaterialTheme.typography.titleSmall)
        Panel {
            Column {
                loans.forEachIndexed { index, balance ->
                    if (index > 0) Rule()
                    val loan = balance.loan
                    val late = loanIsLate(balance, today)
                    val detail = when {
                        balance.outstanding == 0L -> loan.direction.label + " · Settled"
                        late -> "Overdue · " + loanDate(requireNotNull(loan.dueDay))
                        loan.dueDay != null -> "Due " + loanDate(loan.dueDay)
                        else -> loan.direction.label
                    }
                    Surface(
                        onClick = { onLoan(loan.id) }, modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp),
                        color = Color.Transparent,
                    ) {
                        Row(
                            Modifier.padding(horizontal = 13.dp, vertical = 9.dp),
                            horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.CenterVertically,
                        ) {
                            IconBadge(Icons.Outlined.AccountBalance)
                            Column(Modifier.weight(1.4f)) {
                                Text(loan.counterparty, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    detail, style = MaterialTheme.typography.bodySmall,
                                    color = if (late) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            AmountText(money.format(balance.outstanding), Modifier.weight(1f), alignment = TextAlign.End)
                            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null)
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun LoanDetails(
    data: LedgerSnapshot,
    loan: Loan,
    today: LocalDate,
    money: Money,
    onEdit: () -> Unit,
    onAddPayment: () -> Unit,
    onPayment: (LoanPayment) -> Unit,
) {
    val balance = data.loanBalance(loan)
    val payments = data.paymentsByLoan[loan.id].orEmpty()
    val colors = MaterialTheme.colorScheme
    SettingsColumn {
        Surface(shape = MaterialTheme.shapes.extraLarge, color = colors.primaryContainer) {
            Column(Modifier.fillMaxWidth().padding(17.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(loan.counterparty, style = MaterialTheme.typography.headlineMedium, color = colors.onPrimaryContainer)
                Text(
                    if (loan.direction == LoanDirection.BORROWED) "You owe" else "Owed to you",
                    style = MaterialTheme.typography.titleSmall, color = colors.onPrimaryContainer,
                )
                AmountText(
                    money.format(balance.outstanding), Modifier.fillMaxWidth(),
                    style = MaterialTheme.typography.displayLarge, color = colors.onPrimaryContainer,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    LoanMetric("Original amount", money.format(loan.principalMinor), Modifier.weight(1f), colors.onPrimaryContainer)
                    LoanMetric("Repaid", money.format(balance.paid), Modifier.weight(1f), colors.onPrimaryContainer)
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (balance.outstanding > 0) Button(onClick = onAddPayment, modifier = Modifier.weight(1f)) { Text("Record payment") }
            OutlinedButton(onClick = onEdit, modifier = Modifier.weight(1f)) { Text("Edit loan") }
        }
        if (loan.dueDay != null || loan.accountId != null || loan.note.isNotBlank()) {
            Panel {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    loan.dueDay?.let {
                        val late = loanIsLate(balance, today)
                        Text(
                            (if (late) "Overdue · " else "Due ") + loanDate(it),
                            color = if (late) colors.error else colors.onSurface, style = MaterialTheme.typography.titleSmall,
                        )
                    }
                    loan.accountId?.let {
                        val label = if (loan.direction == LoanDirection.BORROWED) "Received into " else "Lent from "
                        Text(label + data.accountsById.getValue(it).name, style = MaterialTheme.typography.bodyMedium)
                    }
                    if (loan.note.isNotBlank()) Text(loan.note, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        Column {
            SectionTitle("Payments")
            if (payments.isEmpty()) {
                EmptyPanel(Icons.Outlined.SwapHoriz, "No payments recorded")
            } else {
                Panel {
                    Column {
                        payments.forEachIndexed { index, payment ->
                            if (index > 0) Rule()
                            Surface(
                                onClick = { onPayment(payment) }, color = Color.Transparent,
                                modifier = Modifier.fillMaxWidth().heightIn(min = 60.dp),
                            ) {
                                Row(
                                    Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(Modifier.weight(1.4f)) {
                                        Text(loan.direction.paymentLabel, style = MaterialTheme.typography.titleSmall)
                                        val account = data.accountsById[payment.accountId]?.name
                                        val description = listOfNotNull(loanDate(payment.day), account, payment.note.takeIf(String::isNotBlank))
                                        Text(description.joinToString(" · "), color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                                    }
                                    val delta = loan.direction.paymentDelta(payment.minor)
                                    AmountText(money.format(delta, signed = true), Modifier.weight(1f), alignment = TextAlign.End)
                                    Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LoanMetric(label: String, value: String, modifier: Modifier, ink: Color) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(label, color = ink, style = MaterialTheme.typography.bodySmall)
        AmountText(value, Modifier.fillMaxWidth(), color = ink, style = MaterialTheme.typography.titleLarge)
    }
}

private fun loanIsLate(balance: LoanBalance, today: LocalDate): Boolean =
    balance.outstanding > 0 && balance.loan.dueDay?.let { it < today.toEpochDay() } == true

internal fun loanDate(day: Long): String =
    LocalDate.ofEpochDay(day).format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))
