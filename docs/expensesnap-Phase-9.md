<!-- filename: expensesnap-Phase-9.md -->

# ExpenseSnap — Phase 9: Extended Reporting (Vendor Breakdown, EXT)

| Field | Value |
|---|---|
| **Phase** | 9 of 12 |
| **Scope** | Monthly/annual reports broken down by category and by vendor |
| **Depends On** | Phase 8 |
| **PRD Sections** | 8 |
| **Requirements Covered** | FR-16 |
| **Priority** | EXT |

---

## Pre-Flight Check

MASTER FILE PRE-FLIGHT
- expensesnap-MASTER.md is attached
- Previous phase status: Phase 8 = Complete
- All phases prior to Phase 8 also show Complete

If Phase 8 is not Complete, output:
"BLOCKED: Phase 8 is not marked Complete in the MASTER file. Complete Phase 8 before running this phase."
And stop generation.

---

## Objective

All MVP requirements are complete after Phase 8; this EXT phase adds vendor-level reporting on top of the existing category dashboard to give users a second lens on their spending.

---

## Prerequisites

- Phase 8's DashboardViewModel and date-range utilities exist

---

## What to Build

**Frontend components / screens**
- ReportsScreen (Compose): filterable by month or year, showing two aggregate breakdowns — by category and by vendor
- VendorBreakdownList (Compose): sorted list of vendors with total spend per vendor for the selected period

**Business logic / services**
- ReportsViewModel: extends the aggregation logic from DashboardViewModel to group by vendor field in addition to categoryId

---

## Acceptance Criteria

- Reports screen correctly aggregates and displays total spend by category and separately by vendor for a selected month
- Switching the filter to year recalculates both breakdowns correctly
- No regression to the Phase 8 dashboard's week/month/year toggle

---

## Files Created or Modified

| File Path | Action | Description |
|---|---|---|
| app/src/main/java/com/expensesnap/app/ui/ReportsScreen.kt | Create | Category/vendor report UI |
| app/src/main/java/com/expensesnap/app/ui/VendorBreakdownList.kt | Create | Vendor breakdown list component |
| app/src/main/java/com/expensesnap/app/viewmodel/ReportsViewModel.kt | Create | Vendor aggregation logic |

---

## Phase Completion — Update MASTER File

Change:
| Phase 9 | Extended Reporting (Vendor Breakdown, EXT) | Not Started | — |

To:
| Phase 9 | Extended Reporting (Vendor Breakdown, EXT) | Complete | {today's date} |

If blocked:
| Phase 9 | Extended Reporting (Vendor Breakdown, EXT) | Blocked | {reason for blockage} |

Save the updated MASTER file before proceeding to Phase 10.

---

## Notes & Risks

This phase is EXT priority — if timeline pressure arises, it can be skipped entirely without affecting MVP completeness, since all MVP functional requirements are already covered through Phase 8.
