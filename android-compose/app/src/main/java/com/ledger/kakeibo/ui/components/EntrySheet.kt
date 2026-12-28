package com.ledger.kakeibo.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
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
import com.ledger.kakeibo.ui.theme.NumFamily
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EntrySheet(
    state: AppState,
    existing: Transaction?,
    defaultDate: LocalDate,
    onDismiss: () -> Unit,
    onSave: (Transaction) -> Unit,
    onDelete: ((Transaction) -> Unit)? = null,
    onDuplicate: ((Transaction) -> Unit)? = null
) {
    val p = LocalLedgerPalette.current
    val cur = state.currencyOption
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var smartText by remember { mutableStateOf("") }
    var txType by remember { mutableStateOf(existing?.type ?: TxType.EXPENSE) }
    var amountText by remember { mutableStateOf(existing?.amount?.let { if (it % 1.0 == 0.0) it.toLong().toString() else it.toString() } ?: "") }
    var date by remember { mutableStateOf(existing?.localDate() ?: defaultDate) }
    var title by remember { mutableStateOf(existing?.title ?: "") }
    var pillar by remember { mutableStateOf(existing?.let { state.pillarOf(it) } ?: Pillar.WANT) }
    var categoryId by remember {
        mutableStateOf(
            existing?.categoryId
                ?: state.categories.firstOrNull { it.type == TxType.EXPENSE }?.id
                ?: "dining"
        )
    }
    var account by remember { mutableStateOf(existing?.account ?: "UPI") }
    var status by remember { mutableStateOf(existing?.status ?: TxStatus.CLEARED) }
    var tagsText by remember { mutableStateOf(existing?.tags?.joinToString(", ") ?: "") }
    var notes by remember { mutableStateOf(existing?.notes ?: "") }
    var splitEnabled by remember { mutableStateOf(existing?.splits?.isNotEmpty() == true) }
    var splits by remember { mutableStateOf(existing?.splits ?: emptyList()) }
    var showDatePicker by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val availableCats = state.categories.filter { it.type == txType }
    LaunchedEffect(txType) {
        if (availableCats.none { it.id == categoryId }) {
            categoryId = availableCats.firstOrNull()?.id ?: categoryId
        }
    }

    if (showDatePicker) {
        val initMillis = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val dpState = rememberDatePickerState(initialSelectedDateMillis = initMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    dpState.selectedDateMillis?.let { ms ->
                        date = Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate()
                    }
                    showDatePicker = false
                }) { Text("Select") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Cancel") }
            }
        ) { DatePicker(state = dpState) }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = p.surface,
        dragHandle = { BottomSheetDefaults.DragHandle(color = p.border) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (existing == null) "New entry" else "Inspect entry",
                    fontFamily = EditorialFamily,
                    fontSize = 20.sp,
                    color = p.ink
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Close", tint = p.muted)
                }
            }

            if (existing == null) {
                OutlinedTextField(
                    value = smartText,
                    onValueChange = { raw ->
                        smartText = raw
                        SmartParser.parse(raw, state.categories, defaultDate)?.let { parsed ->
                            txType = parsed.type
                            if (parsed.amount != null) {
                                amountText = if (parsed.amount % 1.0 == 0.0) parsed.amount.toLong().toString() else parsed.amount.toString()
                            }
                            if (parsed.title.isNotEmpty()) title = parsed.title
                            date = parsed.date
                            categoryId = parsed.categoryId
                            if (parsed.pillar != null) pillar = parsed.pillar
                            account = parsed.account
                            if (parsed.tags.isNotEmpty()) tagsText = parsed.tags.joinToString(", ")
                        }
                    },
                    singleLine = true,
                    label = { Text("Quick parse (optional)", fontSize = 12.sp) },
                    placeholder = { Text("Coffee 280 #want yesterday", fontSize = 12.sp, color = p.placeholder) },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // Segmented Expense / Income Toggle
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(p.surfaceSubtle)
                    .padding(3.dp)
            ) {
                listOf(TxType.EXPENSE to "Expense", TxType.INCOME to "Income").forEach { (type, lbl) ->
                    val selected = txType == type
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (selected) p.surface else p.surfaceSubtle)
                            .clickable { txType = type }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(lbl, fontSize = 13.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal, color = if (selected) p.ink else p.muted)
                    }
                }
            }

            // Amount + Date Row
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    singleLine = true,
                    label = { Text("Amount (${cur.symbol})", fontSize = 12.sp) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f)
                )
                OutlinedButton(
                    onClick = { showDatePicker = true },
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, p.border),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 16.dp),
                    modifier = Modifier.padding(top = 8.dp)
                ) {
                    Icon(Icons.Default.DateRange, contentDescription = null, modifier = Modifier.size(16.dp), tint = p.muted)
                    Spacer(Modifier.width(6.dp))
                    Text(date.toString().substring(5), fontFamily = NumFamily, fontSize = 12.sp, color = p.ink)
                }
            }

            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                singleLine = true,
                label = { Text("Merchant / description", fontSize = 12.sp) },
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            )

            // Kakeibo Pillar Selector
            if (txType == TxType.EXPENSE) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Kakeibo pillar", fontSize = 12.sp, color = p.muted)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        Pillar.entries.forEach { pil ->
                            val sel = pillar == pil
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (sel) p.surfaceSubtle else p.surface)
                                    .border(1.dp, if (sel) p.ink else p.border, RoundedCornerShape(8.dp))
                                    .clickable { pillar = pil }
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(pil.label, fontSize = 11.sp, fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal, color = if (sel) p.ink else p.muted, maxLines = 1)
                            }
                        }
                    }
                }
            }

            // Category horizontal chips + Split toggle
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Category", fontSize = 12.sp, color = p.muted)
                    if (txType == TxType.EXPENSE) {
                        Text(
                            text = if (splitEnabled) "Hide split" else "Split receipt",
                            fontSize = 12.sp,
                            color = p.ink,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.clickable {
                                splitEnabled = !splitEnabled
                                if (splitEnabled && splits.isEmpty()) {
                                    val tot = amountText.toDoubleOrNull() ?: 0.0
                                    val h = round2(tot / 2.0)
                                    val alt = availableCats.firstOrNull { it.id != categoryId }?.id ?: categoryId
                                    splits = listOf(SplitLine(categoryId, h), SplitLine(alt, round2(tot - h)))
                                }
                            }
                        )
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    availableCats.forEach { cat ->
                        val sel = categoryId == cat.id
                        FilterChip(
                            selected = sel,
                            onClick = {
                                categoryId = cat.id
                                if (cat.pillar != null) pillar = cat.pillar
                            },
                            label = { Text(cat.name, fontSize = 12.sp) }
                        )
                    }
                }
            }

            // Optional Split Editor
            if (splitEnabled && txType == TxType.EXPENSE) {
                val tot = amountText.toDoubleOrNull() ?: 0.0
                val sum = round2(splits.sumOf { it.amount })
                val rem = round2(tot - sum)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(p.surfaceSubtle)
                        .border(1.dp, p.border, RoundedCornerShape(10.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Split lines", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = p.ink)
                        Text(
                            text = if (abs(rem) < 0.01 && tot > 0) "balanced" else "${cur.format(abs(rem))} ${if (rem > 0) "left" else "over"}",
                            fontFamily = NumFamily,
                            fontSize = 11.sp,
                            color = if (abs(rem) < 0.01 && tot > 0) p.success else p.warning
                        )
                    }
                    splits.forEachIndexed { idx, line ->
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = state.categoryById(line.categoryId).name,
                                fontSize = 12.sp,
                                color = p.ink,
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable {
                                        val nextIdx = (availableCats.indexOfFirst { it.id == line.categoryId } + 1) % availableCats.size
                                        splits = splits.toMutableList().also { it[idx] = line.copy(categoryId = availableCats[nextIdx].id) }
                                    }
                            )
                            OutlinedTextField(
                                value = if (line.amount == 0.0) "" else line.amount.toString().removeSuffix(".0"),
                                onValueChange = { txt ->
                                    splits = splits.toMutableList().also { it[idx] = line.copy(amount = txt.toDoubleOrNull() ?: 0.0) }
                                },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier.width(96.dp)
                            )
                        }
                    }
                }
            }

            // Account chips
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Account", fontSize = 12.sp, color = p.muted)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    DEFAULT_ACCOUNTS.forEach { acc ->
                        FilterChip(
                            selected = account == acc,
                            onClick = { account = acc },
                            label = { Text(acc, fontSize = 12.sp) }
                        )
                    }
                }
            }

            // Status toggle + Tags
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = tagsText,
                    onValueChange = { tagsText = it },
                    singleLine = true,
                    label = { Text("Tags", fontSize = 12.sp) },
                    placeholder = { Text("work, gift", fontSize = 12.sp, color = p.placeholder) },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f)
                )
                FilterChip(
                    selected = status == TxStatus.PENDING,
                    onClick = { status = if (status == TxStatus.PENDING) TxStatus.CLEARED else TxStatus.PENDING },
                    label = { Text(if (status == TxStatus.PENDING) "Pending" else "Cleared", fontSize = 12.sp) },
                    modifier = Modifier.padding(top = 12.dp)
                )
            }

            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                maxLines = 3,
                label = { Text("Notes", fontSize = 12.sp) },
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            )

            errorMsg?.let { Text(it, color = p.error, fontSize = 12.sp) }

            HorizontalDivider(color = p.border)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (existing != null && onDelete != null) {
                        TextButton(onClick = { onDelete(existing); onDismiss() }) {
                            Text("Delete", color = p.error, fontSize = 13.sp)
                        }
                    }
                    if (existing != null && onDuplicate != null) {
                        TextButton(onClick = { onDuplicate(existing); onDismiss() }) {
                            Text("Copy", color = p.muted, fontSize = 13.sp)
                        }
                    }
                }
                Button(
                    onClick = {
                        val amt = round2(amountText.toDoubleOrNull() ?: 0.0)
                        if (title.isBlank() || amt <= 0.0) {
                            errorMsg = "Enter a valid merchant and amount."
                            return@Button
                        }
                        val cleanSplits = if (splitEnabled && txType == TxType.EXPENSE) {
                            val active = splits.filter { it.amount > 0.0 }
                            if (active.size < 2 || abs(active.sumOf { it.amount } - amt) > 0.01) {
                                errorMsg = "Splits must have 2+ lines matching the total."
                                return@Button
                            }
                            active
                        } else emptyList()
                        val tags = tagsText.split(",").map { it.trim().lowercase().removePrefix("#") }.filter { it.isNotEmpty() }
                        val saved = Transaction(
                            id = existing?.id ?: newId("tx"),
                            date = date.toString(),
                            type = txType,
                            title = title.trim(),
                            amount = amt,
                            categoryId = if (cleanSplits.isNotEmpty()) cleanSplits.first().categoryId else categoryId,
                            pillar = if (txType == TxType.INCOME) null else pillar,
                            account = account,
                            status = status,
                            tags = tags,
                            notes = notes.trim(),
                            splits = cleanSplits,
                            recurringId = existing?.recurringId
                        )
                        onSave(saved)
                        onDismiss()
                    },
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = p.ink, contentColor = p.surface)
                ) {
                    Text(if (existing == null) "Log entry" else "Save", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
    }
}
