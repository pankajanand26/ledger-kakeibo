package com.ledger.kakeibo.model

import java.text.NumberFormat
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID
import kotlin.math.abs
import kotlin.math.roundToLong

enum class Pillar(
    val id: String,
    val label: String,
    val jp: String,
    val desc: String
) {
    NEED("need", "Needs", "生存", "Housing, groceries, utilities, transit, health"),
    WANT("want", "Wants", "楽しみ", "Dining, coffee, apparel, streaming, leisure"),
    CULTURE("culture", "Culture", "教養", "Books, travel, courses, events, craft"),
    UNEXPECTED("unexpected", "Unexpected", "特別", "Repairs, gifts, medical surprises, one-offs");

    companion object {
        fun fromId(id: String?): Pillar? = entries.find { it.id.equals(id, ignoreCase = true) }
    }
}

enum class TxType(val id: String) {
    EXPENSE("expense"),
    INCOME("income");

    companion object {
        fun fromId(id: String?): TxType = if (id == "income") INCOME else EXPENSE
    }
}

enum class TxStatus(val id: String) {
    CLEARED("cleared"),
    PENDING("pending");

    companion object {
        fun fromId(id: String?): TxStatus = if (id == "pending") PENDING else CLEARED
    }
}

enum class Cadence(val id: String, val label: String, val monthlyMultiplier: Double) {
    WEEKLY("weekly", "Weekly", 52.0 / 12.0),
    BIWEEKLY("biweekly", "Biweekly", 26.0 / 12.0),
    MONTHLY("monthly", "Monthly", 1.0),
    YEARLY("yearly", "Yearly", 1.0 / 12.0);

    fun advance(date: LocalDate): LocalDate = when (this) {
        WEEKLY -> date.plusWeeks(1)
        BIWEEKLY -> date.plusWeeks(2)
        MONTHLY -> date.plusMonths(1)
        YEARLY -> date.plusYears(1)
    }

    companion object {
        fun fromId(id: String?): Cadence = entries.find { it.id.equals(id, ignoreCase = true) } ?: MONTHLY
    }
}

enum class ThemeMode(val id: String, val label: String) {
    SYSTEM("system", "System"),
    LIGHT("light", "Paper"),
    DARK("dark", "Ink");

    companion object {
        fun fromId(id: String?): ThemeMode = entries.find { it.id == id } ?: SYSTEM
    }
}

enum class CurrencyOption(
    val code: String,
    val symbol: String,
    val label: String,
    val locale: Locale,
    val defaultDecimals: Int
) {
    INR("INR", "₹", "INR (₹)", Locale("en", "IN"), 0),
    USD("USD", "$", "USD ($)", Locale.US, 2),
    EUR("EUR", "€", "EUR (€)", Locale.GERMANY, 2),
    GBP("GBP", "£", "GBP (£)", Locale.UK, 2),
    JPY("JPY", "¥", "JPY (¥)", Locale.JAPAN, 0);

    fun format(amount: Double, compact: Boolean = false, signed: Boolean = false, trimZero: Boolean = false): String {
        val v = abs(amount)
        val numStr = if (compact && v >= 1000.0) {
            when {
                this == INR && v >= 100_000.0 -> {
                    val lk = v / 100_000.0
                    val s = if (lk >= 10.0) String.format(Locale.US, "%.0f", lk) else String.format(Locale.US, "%.1f", lk)
                    s.removeSuffix(".0") + "L"
                }
                v >= 1_000_000.0 -> {
                    String.format(Locale.US, "%.1f", v / 1_000_000.0).removeSuffix(".0") + "M"
                }
                else -> {
                    val k = v / 1000.0
                    val s = if (k >= 10.0) String.format(Locale.US, "%.0f", k) else String.format(Locale.US, "%.1f", k)
                    s.removeSuffix(".0") + "k"
                }
            }
        } else {
            val nf = NumberFormat.getNumberInstance(locale)
            val hasFrac = abs(v % 1.0) > 0.001
            val dec = if (hasFrac) 2 else if (trimZero) 0 else defaultDecimals
            nf.minimumFractionDigits = dec
            nf.maximumFractionDigits = if (hasFrac) 2 else defaultDecimals
            nf.format(v)
        }
        val sign = when {
            signed && amount > 0.0 -> "+"
            amount < 0.0 -> "−"
            else -> ""
        }
        return "$sign$symbol$numStr"
    }

    companion object {
        fun fromCode(code: String?): CurrencyOption = entries.find { it.code.equals(code, ignoreCase = true) } ?: INR
    }
}

val DEFAULT_ACCOUNTS = listOf("UPI", "Bank", "Credit Card", "Debit Card", "Cash")

data class Category(
    val id: String,
    val name: String,
    val type: TxType,
    val pillar: Pillar?,
    val budget: Double = 0.0
)

data class SplitLine(
    val categoryId: String,
    val amount: Double
)

data class Transaction(
    val id: String = newId("tx"),
    val date: String, // YYYY-MM-DD
    val type: TxType,
    val title: String,
    val amount: Double,
    val categoryId: String,
    val pillar: Pillar?,
    val account: String,
    val status: TxStatus = TxStatus.CLEARED,
    val tags: List<String> = emptyList(),
    val notes: String = "",
    val splits: List<SplitLine> = emptyList(),
    val recurringId: String? = null
) {
    fun localDate(): LocalDate = LocalDate.parse(date)
    fun yearMonth(): YearMonth = YearMonth.from(localDate())
}

data class RecurringRule(
    val id: String = newId("rec"),
    val type: TxType,
    val title: String,
    val amount: Double,
    val categoryId: String,
    val pillar: Pillar?,
    val account: String,
    val cadence: Cadence,
    val nextDue: String, // YYYY-MM-DD
    val paused: Boolean = false
)

data class AppSettings(
    val currency: String = "INR",
    val monthlyBudget: Double = 80000.0,
    val rolloverEnabled: Boolean = false,
    val themeMode: String = ThemeMode.SYSTEM.id
)

data class AppState(
    val settings: AppSettings = AppSettings(),
    val categories: List<Category> = emptyList(),
    val transactions: List<Transaction> = emptyList(),
    val recurring: List<RecurringRule> = emptyList(),
    val reflections: Map<String, String> = emptyMap()
) {
    val currencyOption: CurrencyOption get() = CurrencyOption.fromCode(settings.currency)
    val themeOption: ThemeMode get() = ThemeMode.fromId(settings.themeMode)

    fun categoryById(id: String): Category =
        categories.find { it.id == id } ?: Category(id, "General", TxType.EXPENSE, Pillar.WANT, 0.0)

    fun pillarOf(tx: Transaction): Pillar? =
        if (tx.type == TxType.INCOME) null else tx.pillar ?: categoryById(tx.categoryId).pillar ?: Pillar.WANT

    fun monthTransactions(ym: YearMonth): List<Transaction> =
        transactions.filter { it.yearMonth() == ym }

    fun dueRecurringCount(today: LocalDate = LocalDate.now()): Int =
        recurring.count { !it.paused && !LocalDate.parse(it.nextDue).isAfter(today) }

    fun categoryExpenseTotals(ym: YearMonth): Map<String, Double> {
        val map = mutableMapOf<String, Double>()
        for (tx in monthTransactions(ym)) {
            if (tx.type != TxType.EXPENSE) continue
            if (tx.splits.isNotEmpty()) {
                for (s in tx.splits) map[s.categoryId] = round2((map[s.categoryId] ?: 0.0) + s.amount)
            } else {
                map[tx.categoryId] = round2((map[tx.categoryId] ?: 0.0) + tx.amount)
            }
        }
        return map
    }

    fun pillarTotals(ym: YearMonth): Map<Pillar, Double> {
        val map = Pillar.entries.associateWith { 0.0 }.toMutableMap()
        for (tx in monthTransactions(ym)) {
            if (tx.type != TxType.EXPENSE) continue
            if (tx.splits.isNotEmpty()) {
                for (s in tx.splits) {
                    val p = categoryById(s.categoryId).pillar ?: Pillar.WANT
                    map[p] = round2((map[p] ?: 0.0) + s.amount)
                }
            } else {
                val p = pillarOf(tx) ?: Pillar.WANT
                map[p] = round2((map[p] ?: 0.0) + tx.amount)
            }
        }
        return map
    }

    fun effectiveCategoryBudget(cat: Category, ym: YearMonth): Double {
        if (!settings.rolloverEnabled || cat.budget <= 0.0) return cat.budget
        val prevYm = ym.minusMonths(1)
        val prevList = monthTransactions(prevYm)
        if (prevList.isEmpty()) return cat.budget
        val prevSpent = categoryExpenseTotals(prevYm)[cat.id] ?: 0.0
        return round2(cat.budget + maxOf(0.0, round2(cat.budget - prevSpent)))
    }

    fun safeToSpend(ym: YearMonth, today: LocalDate = LocalDate.now()): SafeToSpendStats {
        val txs = monthTransactions(ym)
        val income = round2(txs.filter { it.type == TxType.INCOME }.sumOf { it.amount })
        val spent = round2(txs.filter { it.type == TxType.EXPENSE }.sumOf { it.amount })
        val net = round2(income - spent)
        val budget = settings.monthlyBudget
        val curYm = YearMonth.from(today)
        val isCur = ym == curYm
        val isPast = ym.isBefore(curYm)
        val daysTotal = ym.lengthOfMonth()
        val daysElapsed = if (isCur) today.dayOfMonth else daysTotal
        val daysLeft = when {
            isCur -> maxOf(1, daysTotal - today.dayOfMonth + 1)
            isPast -> 0
            else -> daysTotal
        }
        val monthEnd = ym.atEndOfMonth()
        val monthStart = ym.atDay(1)
        val upcoming = if (isPast) emptyList() else recurring.filter { r ->
            if (r.paused || r.type != TxType.EXPENSE) return@filter false
            val d = LocalDate.parse(r.nextDue)
            if (isCur) !d.isAfter(monthEnd) else !d.isBefore(monthStart) && !d.isAfter(monthEnd)
        }
        val upcomingSum = round2(upcoming.sumOf { it.amount })
        val pool = round2(budget - spent - upcomingSum)
        val perDay = if (daysLeft > 0) round2(pool / daysLeft) else pool
        val idealPct = if (isCur) ((daysElapsed.toDouble() / daysTotal) * 100.0).roundToLong().toInt() else 100
        val actualPct = if (budget > 0) ((spent / budget) * 100.0).roundToLong().toInt() else 0

        val spendDays = txs.filter { it.type == TxType.EXPENSE }.map { it.date }.toSet()
        var noSpend = 0
        var run = 0
        var best = 0
        for (d in 1..daysElapsed) {
            val ymd = ym.atDay(d).toString()
            if (ymd !in spendDays) {
                noSpend++
                run++
                if (run > best) best = run
            } else {
                run = 0
            }
        }
        return SafeToSpendStats(
            budget = budget,
            spent = spent,
            income = income,
            net = net,
            upcomingBillsSum = upcomingSum,
            upcomingBillsCount = upcoming.size,
            pool = pool,
            perDay = perDay,
            daysLeft = daysLeft,
            daysElapsed = daysElapsed,
            daysTotal = daysTotal,
            idealPct = idealPct,
            actualPct = actualPct,
            noSpendDays = noSpend,
            currentStreak = run,
            bestStreak = best,
            isCurrentMonth = isCur,
            isPastMonth = isPast
        )
    }
}

data class SafeToSpendStats(
    val budget: Double,
    val spent: Double,
    val income: Double,
    val net: Double,
    val upcomingBillsSum: Double,
    val upcomingBillsCount: Int,
    val pool: Double,
    val perDay: Double,
    val daysLeft: Int,
    val daysElapsed: Int,
    val daysTotal: Int,
    val idealPct: Int,
    val actualPct: Int,
    val noSpendDays: Int,
    val currentStreak: Int,
    val bestStreak: Int,
    val isCurrentMonth: Boolean,
    val isPastMonth: Boolean
)

fun round2(value: Double): Double = (value * 100.0).roundToLong() / 100.0

fun newId(prefix: String): String = "${prefix}_${UUID.randomUUID().toString().take(8)}"

fun YearMonth.labelLong(): String = format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.US))
fun YearMonth.labelShort(): String = format(DateTimeFormatter.ofPattern("MMM yyyy", Locale.US))
fun LocalDate.editorialLabel(): String = format(DateTimeFormatter.ofPattern("EEEE, MMMM d", Locale.US))
fun LocalDate.shortLabel(today: LocalDate = LocalDate.now()): String = when (this) {
    today -> "Today"
    today.minusDays(1) -> "Yesterday"
    else -> format(DateTimeFormatter.ofPattern("EEE, MMM d", Locale.US))
}

fun weekOfMonth(date: LocalDate): Int = minOf(5, (date.dayOfMonth - 1) / 7 + 1)

fun weekRangeLabel(ym: YearMonth, week: Int): String {
    val start = (week - 1) * 7 + 1
    val end = if (week == 5) ym.lengthOfMonth() else minOf(ym.lengthOfMonth(), week * 7)
    val mon = ym.format(DateTimeFormatter.ofPattern("MMM", Locale.US))
    return "$mon $start–$end"
}
