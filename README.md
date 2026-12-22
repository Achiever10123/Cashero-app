# Cashero AI (Android)

Native Android rewrite of **Cashero AI** built with Kotlin, Jetpack Compose, Material Design 3, Room, and DataStore Preferences.

## Features Ported
- **Onboarding & Demo Sandbox**: Interactive profile setup (Personal or Freelancer mode, currency selection across 11 currencies) and an isolated demo mode with sample records.
- **Dashboard**: Balance/cashflow summary, budget progress, daily quote, monthly overview, and quick actions.
- **Quick Add & Smart NLP**: Natural-language expense/income entry, category learning from past descriptions, and duplicate detection.
- **History & Search**: Full expense/income ledger with month filters, category filters, sorting, editing, deletion, and natural-language search.
- **Insights & Analytics**: Spending charts, category breakdowns, trend views, anomaly alerts, and weekly check-ins.
- **Cashero Intelligence (On-Device)**: Deterministic Q&A, contextual spending recommendations, and parsed action proposals with approve/dismiss flows.
- **Goals, Recurring & Payouts**: Savings goals with progress tracking, recurring income/expense schedules, and payout tracking.
- **Freelancer Workspace**: Client management, invoice builder/status tracking, tax reserve estimates, and freelancer CSV exports.
- **Data Management**: Zero-permission document picker CSV import, JSON backup/restore, and FileProvider export sharing (CSV, freelancer reports, tax summaries, JSON).
- **Security & Accessibility**: 4-digit PIN lock with PBKDF2-SHA256 hashing, 12-word recovery phrase, session timeout, Light/Dark/High-Contrast themes, and adaptive edge-to-edge UI.

## Architecture
- **UI**: Jetpack Compose + Material 3 (`org.cashero.ai.ui.*`) with Inter & JetBrains Mono typography and custom adaptive launcher icon.
- **Domain**: Pure Kotlin calculation & intelligence engines (`org.cashero.ai.domain.*`).
- **Data**: Local-only persistence using Room (KSP) for transactions, goals, recurring items, payouts, clients, invoices, and learned categories; DataStore Preferences for settings, PIN hashes, and onboarding state.

## What Was Omitted / Local-Only Differences
- **Cloud Sync & Auth**: Original Supabase cloud backups, Google OAuth, and auth recovery flows are replaced with local Room storage and JSON/CSV export & restore.
- **Web Admin & Ads**: The web admin dashboard, push notification server, and sponsored ads pages are omitted (no ad SDKs included).
- **Remote AI / PDF Backend**: Server-side Gemini API calls and external PDF parsing (`pdfjs-dist`) are replaced with an offline deterministic on-device intelligence engine and CSV import.

## Build Requirements
- JDK 21
- Android SDK 36 (`compileSdk = 36`, `targetSdk = 36`, `minSdk = 24`)
- Gradle 9.3.1 (via `./gradlew assembleDebug`)
