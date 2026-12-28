# Architecture & Technical Notes

This document describes how `ledger · kakeibo` works across all three editions (`android-native/`, `android-compose/`, and `web/`).

---

## 1. Domain Model & Persistence Schema

Both Android editions persist atomically (`write *.tmp` → `rename`) to app-private `ledger_kakeibo_state.json`. The web edition persists the equivalent JSON structure in `localStorage` under `ledger_kakeibo_hybrid_v1`.

```json
{
  "version": 2,
  "currency": "INR",
  "monthlyBudget": 80000.0,
  "rolloverEnabled": false,
  "themeMode": "system",
  "categories": [
    { "id": "housing", "name": "Housing", "type": "expense", "pillar": "need", "budget": 30000.0 }
  ],
  "transactions": [
    {
      "id": "tx_a1b2c3d4",
      "date": "2026-12-09",
      "type": "expense",
      "title": "Warehouse Club Haul",
      "amount": 4450.0,
      "categoryId": "groceries",
      "pillar": "need",
      "account": "Credit Card",
      "status": "cleared",
      "tags": [],
      "notes": "Split groceries + home",
      "splits": [
        { "categoryId": "groceries", "amount": 2950.0 },
        { "categoryId": "shopping", "amount": 1500.0 }
      ],
      "recurringId": null
    }
  ],
  "recurring": [
    {
      "id": "rec_e5f6g7h8",
      "type": "expense",
      "title": "Gym Membership",
      "amount": 1800.0,
      "categoryId": "health",
      "pillar": "need",
      "account": "Credit Card",
      "cadence": "monthly",
      "nextDue": "2026-12-28",
      "paused": false
    }
  ],
  "reflections": {
    "2026-12": "Rent and groceries stayed steady..."
  }
}
```

### Kakeibo Pillars

| ID | Label | Kanji | Default Categories |
| --- | --- | --- | --- |
| `need` | Needs | 生存 | Housing, Groceries, Utilities, Transport, Health |
| `want` | Wants | 楽しみ | Dining & Coffee, Shopping, Subscriptions |
| `culture` | Culture | 教養 | Books & Learning, Travel |
| `unexpected` | Unexpected | 特別 | Repairs & Gifts |

Split transactions distribute amounts across each `splits[]` line's category and pillar when computing category and pillar totals.

---

## 2. Safe-to-Spend Calculation

For a selected month $M$ and today $T$:

- $\text{spent} = \sum \text{expense amounts in } M$
- $\text{upcoming} = \sum \text{unpaused expense recurring rules due on or before end of } M$ (for the active month, overdue and due-today rules are included so cash reserves aren't overstated)
- $\text{pool} = \text{monthlyBudget} - \text{spent} - \text{upcoming}$
- $\text{daysLeft} = \max(1,\; \text{lengthOf}(M) - \text{day}(T) + 1)$ (current month)
- $\text{perDay} = \text{pool} \div \text{daysLeft}$

### Category Budget Rollover

When `rolloverEnabled` is `true` and the previous month contains at least one transaction:

$$\text{effectiveCap}(c, M) = \text{baseBudget}(c) + \max\big(0,\; \text{baseBudget}(c) - \text{spent}(c, M - 1)\big)$$

Only positive unspent surplus carries forward (overspend does not shrink the next month's base cap).

---

## 3. Calendar Heat-Map Scaling

To avoid a single fixed rent debit washing out day-to-day coffee/grocery variance, the intensity scale clamps its reference maximum to roughly the **82nd percentile** of non-zero daily expense totals (floored at `1000`):

- `0%` → no fill (no-spend day)
- `< 35%` → `alpha = 0.07`
- `< 70%` → `alpha = 0.14`
- `< 110%` → `alpha = 0.22`
- `≥ 110%` → `alpha = 0.32`

---

## 4. Smart Parser Grammar

Implemented identically in `SmartParser.java` (`android-native`), `SmartParser.kt` (`android-compose`), and `parseSmartEntry()` (`web/index.html`):

1. **Pillar tags:** `!need`, `!needs`, `!want`, `!wants`, `!culture`, `!unexpected`
2. **Hashtags:** `#category` matches an existing category ID or stripped name; `#pillar` sets the Kakeibo pillar; anything else becomes a freeform tag.
3. **Relative dates:** `today`, `yesterday`
4. **Accounts:** `upi`, `cc`/`credit`, `dc`/`debit`, `cash`, `bank`
5. **Amount & type:** optional leading `+` marks `income`; optional currency symbol (`₹`, `$`, `€`, `£`, `¥`) and comma grouping supported.
6. **Keyword inference:** if no `#category` was given, merchant keywords map to the closest default category (e.g., `coffee`/`lunch` → `dining`, `metro`/`uber` → `transport`, `book`/`course` → `books`, `salary`/`freelance` → income).

---

## 5. Native APK Edition (`android-native/`)

Built with zero external libraries so it compiles in air-gapped / offline SDK environments:

- **`minSdk 26`** (Android 8.0) / **`targetSdk 34`** (Android 14) / **`compileSdk 35`** (Android 15)
- **Zero permissions:** No `INTERNET`, `READ_EXTERNAL_STORAGE`, or analytics permissions.
- **File sharing:** `LedgerExportProvider` is a minimal read-only `ContentProvider` serving cached CSV/JSON exports from `cacheDir/exports/` to the Android Sharesheet with `FLAG_GRANT_READ_URI_PERMISSION`.
- **Custom Canvas visuals (`LedgerViews.java`):** `DottedLineView`, `PaceBarView` (with today pace tick), `PillarRibbonView`, and DPI-independent geometric line icons.
- **Edge-to-edge & API 26 safety:**
  - `android:windowLightNavigationBar` lives in `res/values-v27/styles.xml` (not base `values/styles.xml`).
  - Raster PNG fallback icons exist for `mdpi`, `hdpi`, `xhdpi`, `xxhdpi`, and `xxxhdpi` alongside `mipmap-anydpi-v26` adaptive icons.
  - `applySystemBars()` runs after `setContentView(...)` and branches cleanly between `WindowInsetsController` (API 30+) and legacy flags (API 26–29).
  - `WindowInsets` padding keeps top bar, bottom nav, FAB, and undo snackbar clear of system bars and display cutouts.
  - Both `resources.arsc` and `classes.dex` are stored **uncompressed and 4-byte aligned** and signed with **V1 + V2 + V3** schemes.
  - `MainActivity.onCreate()` wraps initialization in a defensive `try/catch` displaying a selectable stack trace screen if an unexpected device-specific exception occurs at launch.

### Sideloading Troubleshooting

- **Upgrading from an older build:** Always uninstall a previous APK signed with a different keystore before installing a new build (`INSTALL_FAILED_UPDATE_INCOMPATIBLE`).
- **Installing from Google Drive:** Download the `.apk` to local device storage and open it via the **Files** app (allowing *Install unknown apps* if prompted).
- **Play Protect prompt:** Because `build.sh` self-signs with a local debug certificate, Google Play Protect may warn about an unrecognized developer — tap *More details → Install anyway* only for builds you compiled or trust.
- **Verifying a built APK locally:**
  ```bash
  "$ANDROID_HOME/build-tools/35.0.0/apksigner" verify --min-sdk-version 21 --verbose build/ledger-kakeibo-v1.0.1.apk
  "$ANDROID_HOME/build-tools/35.0.0/zipalign" -c -v 4 build/ledger-kakeibo-v1.0.1.apk
  ```
  If testing on a connected device via `adb`, install and watch launch logs with:
  ```bash
  adb install -r build/ledger-kakeibo-v1.0.1.apk
  adb logcat -s AndroidRuntime:E com.ledger.kakeibo:*
  ```

---

## 6. Edition Comparison

| Capability | `android-native` | `android-compose` | `web` |
| --- | :---: | :---: | :---: |
| Safe-to-Spend hero + pace tick | Yes | Yes | Yes |
| Command bar / natural quick-log | Yes | Yes | Yes (`⌘K` / `/`) |
| Keyboard nav (`j`/`k`/`e`/`c`/`d`) | — | — | Yes |
| Calendar heat-map + Day Drawer | Yes | Yes | Yes |
| Kakeibo dotted leader rows | Yes (Canvas) | Yes (Canvas) | Yes (CSS) |
| 4-pillar ribbon & budgets + rollover | Yes | Yes | Yes |
| Monthly reflection note (persisted) | Yes | Yes | Yes |
| Split transactions | Yes (model/display) | Yes (editor) | Yes (editor) |
| Bulk select actions | — | — | Yes |
| CSV / JSON export & Markdown summary | Yes (Sharesheet) | Yes (Sharesheet) | Yes (Download) |
| CSV import with preview | — | — | Yes |
| Offline-only zero-dep build | Yes (`build.sh`) | Requires Maven | Requires Tailwind CDN* |

*\*The web artifact loads Tailwind from `https://www.gstatic.com/antigravity/web/dev/tailwindcss.min.js`. To self-host offline, replace that `<script>` tag with a local Tailwind build.*
