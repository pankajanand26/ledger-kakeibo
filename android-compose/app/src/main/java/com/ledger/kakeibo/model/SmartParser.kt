package com.ledger.kakeibo.model

import java.time.LocalDate

data class ParsedEntry(
    val title: String,
    val amount: Double?,
    val type: TxType,
    val date: LocalDate,
    val categoryId: String,
    val pillar: Pillar?,
    val account: String,
    val tags: List<String>
)

object SmartParser {
    private val pillarRegex = Regex("""!(need|needs|want|wants|culture|unexpected)""", RegexOption.IGNORE_CASE)
    private val tagRegex = Regex("""#([a-zA-Z0-9_-]+)""")
    private val amountRegex = Regex("""([+-]?)(?:[₹$€£¥]\s*)?(\d+(?:,\d{2,3})*(?:\.\d{1,2})?)""")

    private val keywordCategories = listOf(
        Triple("dining", TxType.EXPENSE, listOf("coffee", "espresso", "cafe", "tea", "chai", "lunch", "dinner", "brunch", "bakery", "pizza", "bistro", "restaurant", "swiggy", "zomato")),
        Triple("groceries", TxType.EXPENSE, listOf("grocer", "market", "produce", "milk", "veggies", "basket", "blinkit", "zepto")),
        Triple("transport", TxType.EXPENSE, listOf("uber", "ola", "cab", "metro", "fuel", "petrol", "gas", "ride", "auto", "bus", "parking")),
        Triple("utilities", TxType.EXPENSE, listOf("electric", "fiber", "broadband", "wifi", "water", "power", "phone", "bill")),
        Triple("housing", TxType.EXPENSE, listOf("rent", "lease", "mortgage", "maintenance")),
        Triple("health", TxType.EXPENSE, listOf("pharmacy", "doctor", "dental", "clinic", "gym", "medicine", "health")),
        Triple("subscriptions", TxType.EXPENSE, listOf("netflix", "spotify", "icloud", "cloud", "subscription", "prime")),
        Triple("books", TxType.EXPENSE, listOf("book", "course", "notebook", "ink", "class", "museum", "concert")),
        Triple("travel", TxType.EXPENSE, listOf("flight", "train", "rail", "hotel", "trip", "airport")),
        Triple("unexpected", TxType.EXPENSE, listOf("repair", "puncture", "gift", "fine", "emergency")),
        Triple("shopping", TxType.EXPENSE, listOf("shoes", "jacket", "shirt", "clothes", "amazon", "lamp")),
        Triple("salary", TxType.INCOME, listOf("salary", "payroll", "paycheck")),
        Triple("freelance", TxType.INCOME, listOf("freelance", "client", "invoice", "workshop", "retainer"))
    )

    private val accountRules = listOf(
        "UPI" to Regex("""\bupi\b""", RegexOption.IGNORE_CASE),
        "Credit Card" to Regex("""\b(?:cc|credit)\b""", RegexOption.IGNORE_CASE),
        "Debit Card" to Regex("""\b(?:dc|debit)\b""", RegexOption.IGNORE_CASE),
        "Cash" to Regex("""\bcash\b""", RegexOption.IGNORE_CASE),
        "Bank" to Regex("""\bbank\b""", RegexOption.IGNORE_CASE)
    )

    fun parse(raw: String, categories: List<Category>, fallbackDate: LocalDate = LocalDate.now()): ParsedEntry? {
        var working = raw.trim()
        if (working.isEmpty()) return null

        var type = TxType.EXPENSE
        var amount: Double? = null
        var date = fallbackDate
        var categoryId: String? = null
        var pillar: Pillar? = null
        var account = "UPI"
        val tags = mutableListOf<String>()

        working = pillarRegex.replace(working) { match ->
            val k = match.groupValues[1].lowercase()
            pillar = when {
                k.startsWith("need") -> Pillar.NEED
                k.startsWith("want") -> Pillar.WANT
                else -> Pillar.fromId(k)
            }
            " "
        }

        working = tagRegex.replace(working) { match ->
            val low = match.groupValues[1].lowercase()
            val catMatch = categories.find {
                it.id.equals(low, true) || it.name.replace(" ", "").equals(low, true)
            }
            val pMatch = Pillar.fromId(low)
            when {
                catMatch != null && categoryId == null -> {
                    categoryId = catMatch.id
                    type = catMatch.type
                }
                pMatch != null -> pillar = pMatch
                else -> tags.add(low)
            }
            " "
        }

        val yest = Regex("""\byesterday\b""", RegexOption.IGNORE_CASE)
        val tod = Regex("""\btoday\b""", RegexOption.IGNORE_CASE)
        when {
            yest.containsMatchIn(working) -> {
                date = LocalDate.now().minusDays(1)
                working = yest.replace(working, " ")
            }
            tod.containsMatchIn(working) -> {
                date = LocalDate.now()
                working = tod.replace(working, " ")
            }
        }

        for ((accName, regex) in accountRules) {
            if (regex.containsMatchIn(working)) {
                account = accName
                working = regex.replace(working, " ")
                break
            }
        }

        val amtMatch = amountRegex.find(working)
        if (amtMatch != null) {
            if (amtMatch.groupValues[1] == "+") type = TxType.INCOME
            amount = amtMatch.groupValues[2].replace(",", "").toDoubleOrNull()
            working = working.removeRange(amtMatch.range).trim()
        }

        val title = working.replace(Regex("""\s+"""), " ").trim()
        if (categoryId == null && title.isNotEmpty()) {
            val low = title.lowercase()
            for ((catId, kwType, kws) in keywordCategories) {
                if (kws.any { low.contains(it) } && categories.any { it.id == catId }) {
                    categoryId = catId
                    if (kwType == TxType.INCOME) type = TxType.INCOME
                    break
                }
            }
        }

        val finalCat = categoryId ?: if (type == TxType.INCOME) {
            categories.firstOrNull { it.type == TxType.INCOME }?.id ?: "freelance"
        } else {
            categories.firstOrNull { it.id == "dining" }?.id ?: categories.firstOrNull { it.type == TxType.EXPENSE }?.id ?: "general"
        }
        val finalPillar = if (type == TxType.INCOME) null else {
            pillar ?: categories.find { it.id == finalCat }?.pillar ?: Pillar.WANT
        }
        return ParsedEntry(
            title = title,
            amount = amount?.let(::round2),
            type = type,
            date = date,
            categoryId = finalCat,
            pillar = finalPillar,
            account = account,
            tags = tags
        )
    }
}
