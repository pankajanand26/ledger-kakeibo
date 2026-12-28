# ledger · kakeibo

A minimalist, offline-first personal expense tracker blending four complementary UI/UX paradigms:

1. **Safe-to-Spend Hero** — one calm headline figure (`budget − spent − upcoming bills ÷ days left`) paired with a thin linear pace bar and a today tick mark.
2. **Command-First Bar** — quick natural-language entry (`coffee 280 #want yesterday`, `+22000 freelance bank`), instant filtering (`/dining`), and live budget/currency commands (`>limit 75000`, `>budget dining 9000`, `>currency usd`).
3. **Calendar Heat-Map & Day Drawer** — a `Mon–Sun` monthly spending intensity grid with weekly totals, no-spend streak stats, income/bill-due dots, and a slide-up Day Drawer with inline quick-logging.
4. **Kakeibo Paper Cashbook** — warm Paper & Charcoal Ink themes, editorial serif headings paired with tabular monospace numerals, **dotted leader lines**, four Kakeibo pillars (**Needs / Wants / Culture / Unexpected**), and an autosaved monthly reflection note.

---

## Repository Structure

```text
ledger-kakeibo/
├── android-native/     # Pure Android SDK (Java) app — zero external dependencies, builds APK offline
│   ├── AndroidManifest.xml
│   ├── build.sh        # CLI build pipeline (aapt2 → javac → d8 → zipalign → apksigner)
│   ├── res/            # Adaptive + raster PNG launcher icons (mdpi–xxxhdpi), API-safe styles
│   └── src/com/ledger/kakeibo/
│       ├── MainActivity.java
│       ├── Models.java
│       ├── SmartParser.java
│       ├── LedgerStore.java
│       ├── LedgerViews.java
│       ├── LedgerExportProvider.java
│       └── Theme.java
├── android-compose/    # Kotlin + Jetpack Compose + Material 3 Gradle project (for Android Studio)
│   ├── build.gradle.kts
│   ├── settings.gradle.kts
│   ├── gradle.properties
│   └── app/
├── web/
│   └── index.html      # Self-contained HTML/JS hybrid web app (localStorage-backed)
├── .github/workflows/
│   └── android-release.yml # Builds APK & publishes GitHub Release on push/merge to master
└── docs/
    └── ARCHITECTURE.md # Data schema, Safe-to-Spend math, parser grammar, build & troubleshooting
```

---

## Core Features

- **Cashbook & Safe-to-Spend** — live daily allowance accounting for upcoming recurring bills, 4-pillar stacked ribbon filter, `Week` / `Date` / `Pillar` grouping, dotted-leader rows, split transactions, pending/cleared status, tags, notes, and undo snackbar.
- **Smart Entry Parser** — supports amounts with currency prefixes (`₹`, `$`, `€`, `£`, `¥`), income (`+45000 freelance`), relative dates (`today`, `yesterday`), accounts (`upi`, `cc`/`credit`, `dc`/`debit`, `cash`, `bank`), category/tag hashtags (`#dining`, `#work`), and pillar shorthands (`!need`, `!want`, `!culture`, `!unexpected`).
- **Calendar Heat-Map** — dynamic percentile-based intensity scale (prevents fixed rent from washing out daily patterns), weekly spend totals, best no-spend streak, and one-tap bill posting from the Day Drawer.
- **Pillars & Budgets** — 2×2 Kakeibo pillar breakdown, tap-to-edit overall and category caps, optional previous-month unspent cap **rollover**, and custom category creation.
- **Recurring Rules** — `weekly` / `biweekly` / `monthly` / `yearly` rules with `Post all due`, `Post`, `Skip`, `Pause`, `Edit`, and `Delete`.
- **Offline Data & Export** — atomic app-private JSON storage (`ledger_kakeibo_state.json`), multi-currency formatting (`INR`, `USD`, `EUR`, `GBP`, `JPY`), **System / Paper / Ink** appearance modes, and native export via CSV, JSON backup, and Markdown Kakeibo summary.
- **Keyboard Workflow (Web edition)** — `⌘K`/`Ctrl+K` or `/` command bar, `j`/`k` row cursor, `e`/`Enter` inspect, `c` toggle cleared/pending, `d` delete with undo, `n` new entry, and `1–5` to switch views.

---

## Quick Start

### 1. Native Android APK (Zero External Dependencies)

Works completely offline using only a JDK and the Android SDK (`build-tools` + `platforms`):

```bash
cd android-native
chmod +x build.sh
./build.sh 1.0.1
```

Outputs a V1 + V2 + V3 signed APK at `android-native/build/ledger-kakeibo-v1.0.1.apk` (`minSdk 26`, `targetSdk 34`, `compileSdk 35`).

Override defaults via environment variables if your SDK lives elsewhere:

```bash
ANDROID_HOME=/path/to/Android/Sdk \
KEYSTORE_PATH=/path/to/release.jks \
KEYSTORE_PASS=... \
KEY_PASS=... \
KEY_ALIAS=... \
VERSION_CODE=2 \
./build.sh 1.0.2
```

> **Note:** `build.sh` generates a local debug keystore inside `build/` (ignored by Git) if `KEYSTORE_PATH` does not exist. Never commit `.jks` or `.keystore` files.

### 2. Automated CI/CD Releases (GitHub Actions)

Every push or merge to `master` (or a manual `workflow_dispatch` run) triggers [`.github/workflows/android-release.yml`](.github/workflows/android-release.yml), which:

1. Compiles and signs `android-native` into `ledger-kakeibo-v<version>.apk` with `versionCode = github.run_number`.
2. Uploads the APK as a workflow artifact (`retention-days: 90`).
3. Publishes a GitHub Release tagged `v<version>-b<run_number>` with the APK attached and its SHA-256 checksum in the release notes.

**Optional persistent signing secrets** *(Settings → Secrets and variables → Actions)* — configure these so future releases upgrade seamlessly in place on your phone:

| Secret | Purpose |
| --- | --- |
| `ANDROID_KEYSTORE_BASE64` | Base64-encoded `.jks` keystore (`base64 -w0 release.jks`) |
| `ANDROID_KEYSTORE_PASSWORD` | Keystore password |
| `ANDROID_KEY_ALIAS` | Key alias inside the keystore |
| `ANDROID_KEY_PASSWORD` | Key password (defaults to `ANDROID_KEYSTORE_PASSWORD`) |

If unset, CI falls back to an ephemeral debug keystore so builds still succeed out of the box.

### 3. Jetpack Compose Project (Android Studio)

Open `android-compose/` directly in Android Studio (requires internet access to resolve Gradle, Android Gradle Plugin `8.5.2`, Kotlin `1.9.24`, and Compose BOM `2024.06.00` from Google Maven / Maven Central).

### 4. Web Hybrid Edition

Open `web/index.html` in any modern browser. (Note: the standalone HTML edition uses Tailwind CSS from `gstatic.com` when rendered inside the Antigravity artifact frame; see `docs/ARCHITECTURE.md` if self-hosting offline.)

---

## Smart Parser Examples

| Input | Result |
| --- | --- |
| `coffee 280 #want yesterday` | Expense · `Coffee` · `₹280` · Dining · Wants · Yesterday |
| `+22000 freelance bank` | Income · `freelance` · `₹22,000` · Freelance · Bank |
| `metro card 1000 upi !need` | Expense · `metro card` · `₹1,000` · Transport · Needs · UPI |
| `dinner 1850 cc #social` | Expense · `dinner` · `₹1,850` · Dining · Wants · Credit Card · `#social` |
| `/dining` *(command bar)* | Filter cashbook to dining |
| `>limit 75000` *(command bar)* | Set monthly budget limit to `75,000` |
| `>budget dining 9000` *(command bar)* | Set Dining cap to `9,000` |
| `>currency usd` *(command bar)* | Switch display currency to USD |

---

## Architecture & Troubleshooting

See [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md) for the JSON state schema, Safe-to-Spend math, edge-to-edge/compatibility notes, and troubleshooting tips for sideloaded APKs.

## Privacy

All editions are **100% local and offline-first**. No analytics, no ads, no accounts, and no network permissions are requested in the Android manifests.
