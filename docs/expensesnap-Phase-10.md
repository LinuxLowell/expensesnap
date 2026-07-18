<!-- filename: expensesnap-Phase-10.md -->

# ExpenseSnap — Phase 10: Privacy, Offline & NFR Hardening

| Field | Value |
|---|---|
| **Phase** | 10 of 12 |
| **Scope** | Verify and harden all non-functional requirements: no network calls, offline-first, performance, empty states |
| **Depends On** | Phase 9 |
| **PRD Sections** | 9, 10, 14 |
| **Requirements Covered** | NFR-1, NFR-5, NFR-6, NFR-8 |
| **Priority** | MVP |

---

## Pre-Flight Check

MASTER FILE PRE-FLIGHT
- expensesnap-MASTER.md is attached
- Previous phase status: Phase 9 = Complete
- All phases prior to Phase 9 also show Complete

If Phase 9 is not Complete, output:
"BLOCKED: Phase 9 is not marked Complete in the MASTER file. Complete Phase 9 before running this phase."
And stop generation.

---

## Objective

This phase audits the entire codebase against the PRD's core privacy guardrail — zero network calls — and confirms the app functions fully offline under real device conditions before local deployment testing begins.

---

## Prerequisites

- All feature phases (1-9) complete and functioning

---

## What to Build

**Business logic / services**
- NetworkGuard: a debug-build utility using StrictMode.setThreadPolicy() with detectNetwork() enabled to fail loudly if any network call is attempted anywhere in the app
- Manual code audit checklist confirming no HTTP client, socket, or analytics SDK is present anywhere in dependencies

**Configuration changes**
- Confirm AndroidManifest.xml still has no INTERNET permission after all feature phases (re-verify, since dependencies added in Phases 3-9 could have introduced one transitively)
- Add ProGuard/R8 rules if release minification is enabled, ensuring Room, Tesseract4Android, and Compose classes are correctly kept

**Frontend components / screens**
- Verify EmptyStateView (Phase 8) renders correctly on true first-launch (no seeded test data)
- Add a lightweight in-app "About" screen disclosing the privacy model (no data leaves device) for user transparency

---

## Acceptance Criteria

- StrictMode network-detection audit reports zero network calls across all app flows (capture, extraction, share, save, dashboard) (NFR-1)
- App fully functions with the test device in airplane mode across every flow (NFR-6)
- App remains responsive (extraction and dashboard load) at a simulated 30-receipts-per-month data volume (NFR-5)
- AndroidManifest.xml confirmed free of INTERNET permission after full dependency tree review

---

## Files Created or Modified

| File Path | Action | Description |
|---|---|---|
| app/src/main/java/com/expensesnap/app/debug/NetworkGuard.kt | Create | StrictMode network-call detector |
| app/src/main/java/com/expensesnap/app/ui/AboutScreen.kt | Create | Privacy disclosure screen |
| app/proguard-rules.pro | Modify | Keep rules for Room/Tesseract/Compose |

---

## Phase Completion — Update MASTER File

Change:
| Phase 10 | Privacy, Offline & NFR Hardening | Not Started | — |

To:
| Phase 10 | Privacy, Offline & NFR Hardening | Complete | {today's date} |

If blocked:
| Phase 10 | Privacy, Offline & NFR Hardening | Blocked | {reason for blockage} |

Save the updated MASTER file before proceeding to Phase 11.

---

## Notes & Risks

Transitive dependencies (e.g., a charting library pulling in an analytics SDK) are the most common silent way apps accidentally violate the zero-network guarantee — audit the full dependency tree, not just direct dependencies.
