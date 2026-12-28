package com.ledger.kakeibo.model

import java.time.LocalDate
import java.time.YearMonth

object SeedData {
    fun defaultCategories(): List<Category> = listOf(
        Category("housing", "Housing", TxType.EXPENSE, Pillar.NEED, 30000.0),
        Category("groceries", "Groceries", TxType.EXPENSE, Pillar.NEED, 12000.0),
        Category("utilities", "Utilities", TxType.EXPENSE, Pillar.NEED, 4500.0),
        Category("transport", "Transport", TxType.EXPENSE, Pillar.NEED, 5000.0),
        Category("health", "Health", TxType.EXPENSE, Pillar.NEED, 4000.0),
        Category("dining", "Dining & Coffee", TxType.EXPENSE, Pillar.WANT, 7500.0),
        Category("shopping", "Shopping", TxType.EXPENSE, Pillar.WANT, 7000.0),
        Category("subscriptions", "Subscriptions", TxType.EXPENSE, Pillar.WANT, 2500.0),
        Category("books", "Books & Learning", TxType.EXPENSE, Pillar.CULTURE, 2500.0),
        Category("travel", "Travel", TxType.EXPENSE, Pillar.CULTURE, 6000.0),
        Category("unexpected", "Repairs & Gifts", TxType.EXPENSE, Pillar.UNEXPECTED, 4000.0),
        Category("salary", "Salary", TxType.INCOME, null, 0.0),
        Category("freelance", "Freelance", TxType.INCOME, null, 0.0),
        Category("other_inc", "Other Income", TxType.INCOME, null, 0.0)
    )

    fun create(today: LocalDate = LocalDate.now()): AppState {
        val cats = defaultCategories()
        val m0 = YearMonth.from(today)
        val m1 = m0.minusMonths(1)
        val catPillar = cats.associate { it.id to it.pillar }

        fun clamp(ym: YearMonth, day: Int): String {
            val max = if (ym == m0) maxOf(1, today.dayOfMonth) else ym.lengthOfMonth()
            return ym.atDay(minOf(day, max)).toString()
        }

        fun tx(
            ym: YearMonth,
            d: Int,
            type: TxType,
            title: String,
            amt: Double,
            catId: String,
            acc: String,
            status: TxStatus = TxStatus.CLEARED,
            tags: List<String> = emptyList(),
            notes: String = "",
            splits: List<SplitLine> = emptyList()
        ) = Transaction(
            id = newId("tx"),
            date = clamp(ym, d),
            type = type,
            title = title,
            amount = round2(amt),
            categoryId = catId,
            pillar = if (type == TxType.INCOME) null else catPillar[catId] ?: Pillar.WANT,
            account = acc,
            status = status,
            tags = tags,
            notes = notes,
            splits = splits
        )

        val txs = listOf(
            // Previous month
            tx(m1, 1, TxType.INCOME, "Monthly Salary", 115000.0, "salary", "Bank"),
            tx(m1, 14, TxType.INCOME, "UI Audit Retainer", 16500.0, "freelance", "Bank", tags = listOf("client")),
            tx(m1, 2, TxType.EXPENSE, "Apartment Rent", 28000.0, "housing", "Bank", tags = listOf("fixed")),
            tx(m1, 4, TxType.EXPENSE, "Green Basket Groceries", 3420.0, "groceries", "UPI"),
            tx(m1, 6, TxType.EXPENSE, "Neighborhood Roasters", 460.0, "dining", "UPI"),
            tx(m1, 7, TxType.EXPENSE, "Apex Fiber Broadband", 999.0, "utilities", "UPI", tags = listOf("bills")),
            tx(m1, 8, TxType.EXPENSE, "Electricity Bill", 2140.0, "utilities", "UPI", tags = listOf("bills")),
            tx(m1, 11, TxType.EXPENSE, "Dinner at Spice Courtyard", 2380.0, "dining", "Credit Card"),
            tx(m1, 13, TxType.EXPENSE, "Metro Smart Card", 1200.0, "transport", "UPI"),
            tx(m1, 15, TxType.EXPENSE, "Cloud & Media Suite", 1699.0, "subscriptions", "Credit Card"),
            tx(m1, 17, TxType.EXPENSE, "Design Anthology Book", 1150.0, "books", "Debit Card"),
            tx(m1, 20, TxType.EXPENSE, "Weekly Produce Run", 2980.0, "groceries", "UPI"),
            tx(m1, 22, TxType.EXPENSE, "Running Shoes", 4890.0, "shopping", "Credit Card"),
            tx(m1, 24, TxType.EXPENSE, "Physio Checkup", 1800.0, "health", "Debit Card"),
            tx(m1, 27, TxType.EXPENSE, "Sister Birthday Gift", 2400.0, "unexpected", "Credit Card"),
            tx(m1, 28, TxType.EXPENSE, "Fuel Refill", 1950.0, "transport", "Credit Card"),

            // Current month
            tx(m0, 1, TxType.INCOME, "Monthly Salary", 115000.0, "salary", "Bank", notes = "December payroll"),
            tx(m0, 2, TxType.EXPENSE, "Apartment Rent", 28000.0, "housing", "Bank", tags = listOf("fixed"), notes = "Lease auto-debit"),
            tx(m0, 2, TxType.EXPENSE, "Morning Filter Coffee", 220.0, "dining", "UPI"),
            tx(m0, 4, TxType.EXPENSE, "Green Basket Groceries", 3180.0, "groceries", "UPI"),
            tx(m0, 6, TxType.EXPENSE, "Electricity Bill", 2280.0, "utilities", "UPI", tags = listOf("bills")),
            tx(m0, 7, TxType.EXPENSE, "Apex Fiber Broadband", 999.0, "utilities", "UPI", tags = listOf("bills")),
            tx(m0, 7, TxType.EXPENSE, "Metro Smart Card", 1000.0, "transport", "UPI"),
            tx(
                m0, 9, TxType.EXPENSE, "Warehouse Club Haul", 4450.0, "groceries", "Credit Card",
                notes = "Split groceries + home goods",
                splits = listOf(SplitLine("groceries", 2950.0), SplitLine("shopping", 1500.0))
            ),
            tx(m0, 10, TxType.INCOME, "Quarterly Interest", 1450.0, "other_inc", "Bank", tags = listOf("savings")),
            tx(m0, 11, TxType.EXPENSE, "Bistro Lunch with Team", 1640.0, "dining", "Credit Card", tags = listOf("work")),
            tx(m0, 12, TxType.INCOME, "Design Workshop Fee", 22000.0, "freelance", "Bank", tags = listOf("client")),
            tx(m0, 14, TxType.EXPENSE, "Artisan Bakery", 680.0, "dining", "UPI"),
            tx(m0, 15, TxType.EXPENSE, "Music & Cloud Storage", 899.0, "subscriptions", "Credit Card", tags = listOf("recurring")),
            tx(m0, 15, TxType.EXPENSE, "The Architecture of Money", 780.0, "books", "Debit Card", tags = listOf("reading")),
            tx(m0, 17, TxType.EXPENSE, "Fresh Produce & Dairy", 2460.0, "groceries", "UPI"),
            tx(m0, 18, TxType.EXPENSE, "Winter Jacket", 5200.0, "shopping", "Credit Card", tags = listOf("apparel")),
            tx(m0, 19, TxType.EXPENSE, "Intercity Train Tickets", 3640.0, "travel", "Credit Card", tags = listOf("holiday")),
            tx(m0, 21, TxType.EXPENSE, "Bike Tire Repair", 480.0, "unexpected", "Cash", tags = listOf("repair")),
            tx(m0, 21, TxType.EXPENSE, "Fuel Refill", 1900.0, "transport", "Credit Card"),
            tx(m0, 23, TxType.EXPENSE, "Family Dinner", 2890.0, "dining", "Credit Card", tags = listOf("social")),
            tx(m0, 24, TxType.EXPENSE, "Corner Grocer", 1320.0, "groceries", "Cash"),
            tx(m0, 26, TxType.EXPENSE, "Dental Cleaning", 1500.0, "health", "Debit Card"),
            tx(m0, 27, TxType.EXPENSE, "Notebook & Fountain Ink", 920.0, "books", "UPI", status = TxStatus.PENDING, tags = listOf("stationery")),
            tx(m0, 28, TxType.EXPENSE, "Neighborhood Roasters", 290.0, "dining", "UPI")
        )

        val recurring = listOf(
            RecurringRule(type = TxType.INCOME, title = "Monthly Salary", amount = 115000.0, categoryId = "salary", pillar = null, account = "Bank", cadence = Cadence.MONTHLY, nextDue = m0.plusMonths(1).atDay(1).toString()),
            RecurringRule(type = TxType.EXPENSE, title = "Apartment Rent", amount = 28000.0, categoryId = "housing", pillar = Pillar.NEED, account = "Bank", cadence = Cadence.MONTHLY, nextDue = m0.plusMonths(1).atDay(2).toString()),
            RecurringRule(type = TxType.EXPENSE, title = "Apex Fiber Broadband", amount = 999.0, categoryId = "utilities", pillar = Pillar.NEED, account = "UPI", cadence = Cadence.MONTHLY, nextDue = m0.plusMonths(1).atDay(7).toString()),
            RecurringRule(type = TxType.EXPENSE, title = "Gym Membership", amount = 1800.0, categoryId = "health", pillar = Pillar.NEED, account = "Credit Card", cadence = Cadence.MONTHLY, nextDue = today.toString()),
            RecurringRule(type = TxType.EXPENSE, title = "Design Tool Suite", amount = 799.0, categoryId = "subscriptions", pillar = Pillar.WANT, account = "Credit Card", cadence = Cadence.MONTHLY, nextDue = today.minusDays(2).toString()),
            RecurringRule(type = TxType.EXPENSE, title = "Domain Renewal", amount = 4200.0, categoryId = "subscriptions", pillar = Pillar.WANT, account = "Credit Card", cadence = Cadence.YEARLY, nextDue = m0.plusMonths(2).atDay(15).toString())
        )

        val reflections = mapOf(
            m0.toString() to "Rent and groceries stayed steady. Dining ticked up during holiday week — aim to brew morning coffee at home and keep the last few days quiet."
        )

        return AppState(
            settings = AppSettings(currency = "INR", monthlyBudget = 80000.0, rolloverEnabled = false, themeMode = ThemeMode.SYSTEM.id),
            categories = cats,
            transactions = txs,
            recurring = recurring,
            reflections = reflections
        )
    }
}
