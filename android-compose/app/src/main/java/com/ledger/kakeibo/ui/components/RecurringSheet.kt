package com.ledger.kakeibo.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ledger.kakeibo.model.*
import com.ledger.kakeibo.ui.theme.EditorialFamily
import com.ledger.kakeibo.ui.theme.LocalLedgerPalette
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecurringSheet(
    state: AppState,
    existing: RecurringRule?,
    onDismiss: () -> Unit,
    onSave: (RecurringRule) -> Unit
) {
    val p = LocalLedgerPalette.current
    var type by remember { mutableStateOf(existing?.type ?: TxType.EXPENSE) }
    var title by remember { mutableStateOf(existing?.title ?: "") }
    var amountText by remember { mutableStateOf(existing?.amount?.toString()?.removeSuffix(".0") ?: "") }
    var cadence by remember { mutableStateOf(existing?.cadence ?: Cadence.MONTHLY) }
    var categoryId by remember { mutableStateOf(existing?.categoryId ?: state.categories.firstOrNull { it.type == TxType.EXPENSE }?.id ?: "housing") }
    var account by remember { mutableStateOf(existing?.account ?: "Bank") }
    var nextDueText by remember { mutableStateOf(existing?.nextDue ?: LocalDate.now().toString()) }
    var error by remember { mutableStateOf<String?>(null) }

    val cats = state.categories.filter { it.type == type }
    LaunchedEffect(type) {
        if (cats.none { it.id == categoryId }) categoryId = cats.firstOrNull()?.id ?: categoryId
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = p.surface,
        dragHandle = { BottomSheetDefaults.DragHandle(color = p.border) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(if (existing == null) "New recurring rule" else "Edit rule", fontFamily = EditorialFamily, fontSize = 20.sp, color = p.ink)
                IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, contentDescription = "Close", tint = p.muted) }
            }

            Row(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(p.surfaceSubtle).padding(3.dp)) {
                listOf(TxType.EXPENSE to "Expense", TxType.INCOME to "Income").forEach { (t, lbl) ->
                    val sel = type == t
                    Box(
                        modifier = Modifier.weight(1f).clip(RoundedCornerShape(6.dp)).background(if (sel) p.surface else p.surfaceSubtle).clickable { type = t }.padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) { Text(lbl, fontSize = 13.sp, fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal, color = if (sel) p.ink else p.muted) }
                }
            }

            OutlinedTextField(value = title, onValueChange = { title = it }, singleLine = true, label = { Text("Name") }, modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    singleLine = true,
                    label = { Text("Amount") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = nextDueText,
                    onValueChange = { nextDueText = it },
                    singleLine = true,
                    label = { Text("Next due (YYYY-MM-DD)") },
                    modifier = Modifier.weight(1f)
                )
            }

            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Cadence.entries.forEach { c -> FilterChip(selected = cadence == c, onClick = { cadence = c }, label = { Text(c.label, fontSize = 12.sp) }) }
            }
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                cats.forEach { c -> FilterChip(selected = categoryId == c.id, onClick = { categoryId = c.id }, label = { Text(c.name, fontSize = 12.sp) }) }
            }
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                DEFAULT_ACCOUNTS.forEach { a -> FilterChip(selected = account == a, onClick = { account = a }, label = { Text(a, fontSize = 12.sp) }) }
            }

            error?.let { Text(it, color = p.error, fontSize = 12.sp) }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                Button(
                    onClick = {
                        val amt = round2(amountText.toDoubleOrNull() ?: 0.0)
                        val parsedDate = runCatching { LocalDate.parse(nextDueText.trim()) }.getOrNull()
                        if (title.isBlank() || amt <= 0.0 || parsedDate == null) {
                            error = "Check name, amount, and YYYY-MM-DD date."
                            return@Button
                        }
                        val pillar = if (type == TxType.INCOME) null else state.categoryById(categoryId).pillar
                        onSave(
                            RecurringRule(
                                id = existing?.id ?: newId("rec"),
                                type = type,
                                title = title.trim(),
                                amount = amt,
                                categoryId = categoryId,
                                pillar = pillar,
                                account = account,
                                cadence = cadence,
                                nextDue = parsedDate.toString(),
                                paused = existing?.paused ?: false
                            )
                        )
                        onDismiss()
                    },
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = p.ink, contentColor = p.surface)
                ) { Text("Save rule") }
            }
        }
    }
}
