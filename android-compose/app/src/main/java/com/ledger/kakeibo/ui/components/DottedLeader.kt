package com.ledger.kakeibo.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ledger.kakeibo.model.AppState
import com.ledger.kakeibo.model.TxStatus
import com.ledger.kakeibo.model.TxType
import com.ledger.kakeibo.model.Transaction
import com.ledger.kakeibo.ui.theme.LocalLedgerPalette
import com.ledger.kakeibo.ui.theme.NumFamily

@Composable
fun DottedLeaderRow(
    leftText: String,
    rightText: String,
    dotColor: Color? = null,
    badge: String? = null,
    rightColor: Color? = null,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    val p = LocalLedgerPalette.current
    val baseMod = if (onClick != null) modifier.clickable { onClick() } else modifier

    Column(
        modifier = baseMod
            .fillMaxWidth()
            .padding(vertical = 10.dp, horizontal = 4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (dotColor != null) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(dotColor)
                )
                Spacer(Modifier.width(10.dp))
            }
            Text(
                text = leftText,
                color = p.ink,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            if (badge != null) {
                Spacer(Modifier.width(6.dp))
                Text(
                    text = badge,
                    color = if (badge == "pending") p.warning else p.muted,
                    fontSize = 11.sp
                )
            }
            Spacer(Modifier.width(8.dp))
            Canvas(
                modifier = Modifier
                    .weight(1f)
                    .height(1.dp)
                    .padding(top = 0.dp)
            ) {
                drawLine(
                    color = p.border,
                    start = Offset(0f, size.height / 2f),
                    end = Offset(size.width, size.height / 2f),
                    strokeWidth = 2.5f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(3f, 7f), 0f)
                )
            }
            Spacer(Modifier.width(8.dp))
            Text(
                text = rightText,
                color = rightColor ?: p.ink,
                fontFamily = NumFamily,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1
            )
        }
        if (!subtitle.isNullOrBlank()) {
            Text(
                text = subtitle,
                color = p.muted,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = if (dotColor != null) 17.dp else 0.dp, top = 2.dp)
            )
        }
    }
}

@Composable
fun TransactionLeaderRow(
    state: AppState,
    tx: Transaction,
    onClick: () -> Unit
) {
    val p = LocalLedgerPalette.current
    val cur = state.currencyOption
    val cat = state.categoryById(tx.categoryId)
    val pillar = state.pillarOf(tx)
    val badge = when {
        tx.status == TxStatus.PENDING -> "pending"
        tx.splits.isNotEmpty() -> "split"
        else -> null
    }
    val tagsStr = if (tx.tags.isNotEmpty()) " · ${tx.tags.joinToString(" ") { "#$it" }}" else ""
    val sub = "${tx.date.substring(5)} · ${cat.name} · ${tx.account}$tagsStr"
    val amtText = (if (tx.type == TxType.INCOME) "+" else "−") + cur.format(tx.amount)

    DottedLeaderRow(
        leftText = tx.title,
        rightText = amtText,
        dotColor = p.pillarColor(pillar),
        badge = badge,
        rightColor = if (tx.type == TxType.INCOME) p.success else p.ink,
        subtitle = sub,
        onClick = onClick
    )
}
