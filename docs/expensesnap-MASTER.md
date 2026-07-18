<!-- filename: expensesnap-MASTER.md -->

# ExpenseSnap — Master Build Plan

| Field | Value |
|---|---|
| **App Name** | ExpenseSnap |
| **Derived From** | expensesnap-PRD.md |
| **Total Phases** | 12 |
| **Date** | July 12, 2026 |

---

## Build Philosophy

ExpenseSnap is built MVP-first as a single-module, offline-first Android app with no backend, no auth, and no network dependencies at any point. Development proceeds bottom-up — project scaffolding, then the local data layer, then the capture -> extraction -> review pipeline (the riskiest part), then dashboard visibility, then hardening/testing/release — so every phase can be verified against the previous phase's working code before moving on.

---

## Tech Stack Summary

- Language: Kotlin
- UI: Jetpack Compose (Android native, no web components)
- Local persistence: Room (SQLite) with a WorkManager-driven 30-day auto-purge job
- Camera: CameraX for single-tap photo capture
- OCR/extraction: Tesseract4Android (bundled open-source, royalty-free, fully on-device OCR engine — no Google Vision/AWS Textract, no Play Services dependency)
- Share intake: Android Intent/ShareSheet target (ACTION_SEND) for email receipts, parsed on-device
- Charts: Vico or MPAndroidChart (open-source, no network calls) for the category pie chart
- Auth: None — single-user, no login
- Hosting: None — no backend, no server component
- Distribution: GitHub Releases + F-Droid metadata (no Google Play Store)

---

## Phase Status

| Phase | Title | Status | Completed |
|---|---|---|---|
| Phase 1 | Project Scaffolding & Environment Setup | ✅ Complete | 2026-07-12 |
| Phase 2 | Database Schema & Data Models | ✅ Complete | 2026-07-12 |
| Phase 3 | Camera Capture & Manual Entry | ✅ Complete | 2026-07-12 |
| Phase 4 | On-Device OCR Extraction Engine | ✅ Complete | 2026-07-12 |
| Phase 5 | Review/Confirm & Save Flow | ✅ Complete | 2026-07-12 |
| Phase 6 | Email Share Intake | ✅ Complete | 2026-07-12 |
| Phase 7 | Category Management | ✅ Complete | 2026-07-12 |
| Phase 8 | Dashboard & Reporting (MVP) | ✅ Complete | 2026-07-12 |
| Phase 9 | Extended Reporting (Vendor Breakdown, EXT) | ✅ Complete | 2026-07-15 |
| Phase 10 | Privacy, Offline & NFR Hardening | ✅ Complete | 2026-07-15 |
| Phase 11 | Local Deployment & Testing | ✅ Complete | 2026-07-15 |
| Phase 12 | Production Deployment | 🔶 In Progress — signed v1.0.0 built, tagged & smoke-tested locally; publish held by user (see docs/RELEASE.md) | — |

> This table is updated at the end of each phase. Do not edit manually.

---

## Phase Overview

| Phase | File | Scope Summary | PRD Sections Covered | Est. Complexity |
|---|---|---|---|---|
| Phase 1 | expensesnap-Phase-1.md | Kotlin/Compose Android project scaffold, Gradle config, F-Droid metadata skeleton | 11, 13 | Low |
| Phase 2 | expensesnap-Phase-2.md | Room entities/DAOs for Expense and Category, 30-day purge WorkManager job | 7, 8, 9 | Medium |
| Phase 3 | expensesnap-Phase-3.md | Single-tap CameraX capture, blur/quality validation, manual entry form | 8, 10 | Medium |
| Phase 4 | expensesnap-Phase-4.md | Tesseract4Android integration, field extraction logic (vendor/date/amount/category/payment) | 8, 11 | High |
| Phase 5 | expensesnap-Phase-5.md | Editable review/confirm screen, save-to-DB, image discard, error modals | 7, 8, 10 | Medium |
| Phase 6 | expensesnap-Phase-6.md | Android ShareSheet intent target, on-device email content parsing | 8, 10, 13 | Medium |
| Phase 7 | expensesnap-Phase-7.md | Default categories, category CRUD screen, reassignment-on-delete logic | 7, 8, 10 | Low |
| Phase 8 | expensesnap-Phase-8.md | Week/month/year dashboard, total spend, category pie chart | 8, 10 | Medium |
| Phase 9 | expensesnap-Phase-9.md | Monthly/annual reports by category and vendor | 8 | Low |
| Phase 10 | expensesnap-Phase-10.md | Network-call audit, offline verification, performance tuning, empty states | 9, 10, 14 | Medium |
| Phase 11 | expensesnap-Phase-11.md | Local Deployment & Testing | 9, 11, 14 | Medium |
| Phase 12 | expensesnap-Phase-12.md | Production Deployment | 11, 14 | Medium |

---

## Dependency Map

Phase 1 -> Phase 2 -> Phase 3 -> Phase 4 -> Phase 5 -> Phase 6 -> Phase 7 -> Phase 8 -> Phase 9 -> Phase 10 -> Phase 11 -> Phase 12

---

## PRD Requirements Traceability

| Requirement # | Requirement Summary | Priority | Phase |
|---|---|---|---|
| FR-1 | Single-tap camera launch | MVP | Phase 3 |
| FR-2 | Retake prompt on blurry/poorly-lit photo | MVP | Phase 3 |
| FR-3 | Share email receipt via Android share sheet | MVP | Phase 6 |
| FR-4 | Error state when no extractable data in shared email | MVP | Phase 6 |
| FR-5 | Manual expense entry (no receipt) | MVP | Phase 3 |
| FR-6 | On-device extraction of vendor/date/amount/category/payment | MVP | Phase 4 |
| FR-7 | Editable review screen before save | MVP | Phase 5 |
| FR-8 | Distinct success/error states during extraction | MVP | Phase 4 |
| FR-9 | Default category set | MVP | Phase 7 |
| FR-10 | Add/edit/remove categories | MVP | Phase 7 |
| FR-11 | 30-day auto-purge of expense data | MVP | Phase 2 |
| FR-12 | Receipt images discarded after extraction | MVP | Phase 5 |
| FR-13 | Weekly-default dashboard with total + pie chart | MVP | Phase 8 |
| FR-14 | Week/month/year dashboard toggle | MVP | Phase 8 |
| NFR-1 | No data ever leaves device | MVP | Phase 10 |
| NFR-2 | No login/auth required | MVP | Phase 1 |
| NFR-3 | 30-day local retention then purge | MVP | Phase 2 |
| NFR-4 | Near real-time extraction performance | MVP | Phase 4 |
| NFR-5 | On-device-bound scalability | MVP | Phase 10 |
| NFR-6 | Offline-first, works in airplane mode | MVP | Phase 10 |
| NFR-7 | Single-tenant/single-user by design | MVP | Phase 1 |
| NFR-8 | No compliance regime applies | MVP | Phase 10 |
| NFR-9 | Android-only platform constraint | MVP | Phase 1 |
| NFR-10 | GitHub/F-Droid distribution, no Play Services | MVP | Phase 1, Phase 12 |
| FR-15 | Per-transaction drill-down | EXT | Deferred |
| FR-16 | Monthly/annual reports by category and vendor | EXT | Phase 9 |
| FR-17 | Duplicate detection & spending alerts | GP | Deferred |
| FR-18 | Data export | EXT | Deferred |
| FR-19 | Multi-currency support | EXT | Deferred |
| FR-20 | Bulk historical import | EXT | Deferred |
| FR-21 | Accounting software integration | EXT | Deferred |
| NFR-11 | Accessibility (screen reader/high contrast) | EXT | Deferred |
| NFR-12 | Localization | EXT | Deferred |
| NFR-13 | Logging/observability | GP | Deferred |
| NFR-14 | Feature flags/rollout controls | GP | Deferred |
| NFR-15 | Auditability for accountants | EXT | Deferred |

---

## Out of Scope (v1)

- Receipt image storage after extraction
- Export functionality (CSV, PDF, accounting-software format)
- Multi-currency support (USD only in v1)
- Dashboard per-transaction drill-down detail
- Accounting software integration (QuickBooks, Xero, FreshBooks)
- Bank/card feed integration
- Bulk historical import at onboarding
- Multi-user/role support
- Duplicate-receipt detection and spending alerts
- iOS support

---

## File Index

| File | Description |
|---|---|
| `expensesnap-MASTER.md` | This file — master build plan, phase index, and progress tracker |
| `expensesnap-Phase-1.md` | Project scaffolding & environment setup |
| `expensesnap-Phase-2.md` | Database schema & data models |
| `expensesnap-Phase-3.md` | Camera capture & manual entry |
| `expensesnap-Phase-4.md` | On-device OCR extraction engine |
| `expensesnap-Phase-5.md` | Review/confirm & save flow |
| `expensesnap-Phase-6.md` | Email share intake |
| `expensesnap-Phase-7.md` | Category management |
| `expensesnap-Phase-8.md` | Dashboard & reporting (MVP) |
| `expensesnap-Phase-9.md` | Extended reporting (vendor breakdown, EXT) |
| `expensesnap-Phase-10.md` | Privacy, offline & NFR hardening |
| `expensesnap-Phase-11.md` | Local deployment & testing |
| `expensesnap-Phase-12.md` | Production deployment |
