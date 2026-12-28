package com.ledger.kakeibo.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ledger.kakeibo.model.*
import com.ledger.kakeibo.ui.theme.EditorialFamily
import com.ledger.kakeibo.ui.theme.LocalLedgerPalette
import com.ledger.kakeibo.ui.theme.NumFamily
import java.time.LocalDate

data class CmdAction(
    val title: String,
    val meta: String,
    val highlight: Boolean = false,
    val execute: () -> Unit
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CommandSheet(
    state: AppState,
    onDismiss: () -> Unit,
    onQuickLog: (Transaction) -> Unit,
    onSetMonthlyLimit: (Double) -> Unit,
    onSetCategoryBudget: (String, Double) -> Unit,
    onSetCurrency: (String) -> Unit,
    onFilterCashbook: (String, Pillar?) -> Unit,
    onNavigateTab: (Int) -> Unit,
    onOpenNewEntry: () -> Unit,
    onOpenTodayDrawer: () -> Unit
) {
    val p = LocalLedgerPalette.current
    val cur = state.currencyOption
    var query by remember { mutableStateOf("") }
    val focusRequester = remember { FocusRequester() }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }

    val actions = remember(query, state) {
        val q = query.trim()
        val list = mutableListOf<CmdAction>()

        if (q.startsWith(">")) {
            val body = q.drop(1).trim()
            Regex("""^limit\s+(\d+(?:\.\d+)?)$""", RegexOption.IGNORE_CASE).find(body)?.let { m ->
                val v = round2(m.groupValues[1].toDouble())
                list.add(CmdAction("Set monthly budget limit to ${cur.format(v)}", "limit", true) {
                    onSetMonthlyLimit(v)
                    onDismiss()
                })
            }
            Regex("""^budget\s+([a-zA-Z&\s]+?)\s+(\d+(?:\.\d+)?)$""", RegexOption.IGNORE_CASE).find(body)?.let { m ->
                val name = m.groupValues[1].trim().lowercase()
                val v = round2(m.groupValues[2].toDouble())
                val cat = state.categories.find { it.type == TxType.EXPENSE && (it.name.lowercase().contains(name) || it.id.lowercase().contains(name)) }
                if (cat != null) {
                    list.add(CmdAction("Set ${cat.name} cap to ${cur.format(v)}", "budget", true) {
                        onSetCategoryBudget(cat.id, v)
                        onDismiss()
                    })
                }
            }
            Regex("""^currency\s+(inr|usd|eur|gbp|jpy)$""", RegexOption.IGNORE_CASE).find(body)?.let { m ->
                val code = m.groupValues[1].uppercase()
                list.add(CmdAction("Switch currency to ${CurrencyOption.fromCode(code).label}", "pref", true) {
                    onSetCurrency(code)
                    onDismiss()
                })
            }
            list.add(CmdAction("Try: >limit 75000", "hint") { query = ">limit " })
            list.add(CmdAction("Try: >budget dining 9000", "hint") { query = ">budget dining " })
            list.add(CmdAction("Try: >currency usd", "hint") { query = ">currency " })
            return@remember list
        }

        if (q.startsWith("/")) {
            val term = q.drop(1).trim()
            list.add(CmdAction(if (term.isNotEmpty()) "Filter cashbook for “$term”" else "Clear cashbook filter", "filter", true) {
                onFilterCashbook(term, null)
                onDismiss()
            })
            Pillar.entries.forEach { pil ->
                list.add(CmdAction("Show only ${pil.label} (${pil.jp})", "pillar") {
                    onFilterCashbook("", pil)
                    onDismiss()
                })
            }
            return@remember list
        }

        if (q.isNotEmpty()) {
            SmartParser.parse(q, state.categories, LocalDate.now())?.let { parsed ->
                if (parsed.amount != null && parsed.title.isNotEmpty()) {
                    val pilLabel = parsed.pillar?.label?.let { " · $it" } ?: ""
                    list.add(
                        CmdAction(
                            title = "Log ${parsed.type.id}: ${parsed.title} · ${cur.format(parsed.amount)}",
                            meta = "${state.categoryById(parsed.categoryId).name}$pilLabel · ${parsed.account}",
                            highlight = true
                        ) {
                            onQuickLog(
                                Transaction(
                                    date = parsed.date.toString(),
                                    type = parsed.type,
                                    title = parsed.title,
                                    amount = parsed.amount,
                                    categoryId = parsed.categoryId,
                                    pillar = parsed.pillar,
                                    account = parsed.account,
                                    tags = parsed.tags
                                )
                            )
                            onDismiss()
                        }
                    )
                }
            }
            list.add(CmdAction("Filter cashbook for “$q”", "search") {
                onFilterCashbook(q, null)
                onDismiss()
            })
        }

        val navs = listOf(
            CmdAction("Cashbook", "Hero & Kakeibo ledger") { onNavigateTab(0); onDismiss() },
            CmdAction("Calendar", "Heat-map & streaks") { onNavigateTab(1); onDismiss() },
            CmdAction("Pillars & Budgets", "Needs · Wants · Culture · Unexpected") { onNavigateTab(2); onDismiss() },
            CmdAction("Recurring Bills", "${state.dueRecurringCount()} due now") { onNavigateTab(3); onDismiss() },
            CmdAction("Open full entry sheet", "Split, notes, tags") { onDismiss(); onOpenNewEntry() },
            CmdAction("Open Today’s Day Drawer", LocalDate.now().toString()) { onDismiss(); onOpenTodayDrawer() },
            CmdAction("Data & Preferences", "Currency, theme, export") { onNavigateTab(4); onDismiss() }
        )
        val low = q.lowercase()
        list.addAll(navs.filter { low.isEmpty() || it.title.lowercase().contains(low) || it.meta.lowercase().contains(low) })
        list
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
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
        ) {
            Text(
                text = "Command bar",
                fontFamily = EditorialFamily,
                fontSize = 18.sp,
                color = p.ink
            )
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                placeholder = { Text("coffee 280 #want · /dining · >limit 75000", fontSize = 13.sp, color = p.placeholder) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = p.muted) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Default.Close, contentDescription = "Clear", tint = p.muted)
                        }
                    }
                },
                shape = RoundedCornerShape(10.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = p.ink,
                    unfocusedBorderColor = p.border,
                    focusedTextColor = p.ink,
                    unfocusedTextColor = p.ink
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester)
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Shorthands: !need !want !culture !unexpected · +amount for income · cc/upi/cash",
                fontSize = 11.sp,
                color = p.muted
            )
            Spacer(Modifier.height(12.dp))
            HorizontalDivider(color = p.border)
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 320.dp)
            ) {
                items(actions) { action ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { action.execute() }
                            .padding(vertical = 12.dp, horizontal = 4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = action.title,
                                color = p.ink,
                                fontSize = 13.sp,
                                fontWeight = if (action.highlight) FontWeight.SemiBold else FontWeight.Normal,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = action.meta,
                                color = if (action.highlight) p.success else p.muted,
                                fontFamily = NumFamily,
                                fontSize = 11.sp,
                                maxLines = 1
                            )
                        }
                    }
                    HorizontalDivider(color = p.border.copy(alpha = 0.6f))
                }
            }
        }
    }
}
