<!-- filename: expensesnap-Phase-8.md -->

# ExpenseSnap — Phase 8: Dashboard & Reporting (MVP)

| Field | Value |
|---|---|
| **Phase** | 8 of 12 |
| **Scope** | Weekly-default dashboard with total spend and category pie chart, plus month/year toggle |
| **Depends On** | Phase 7 |
| **PRD Sections** | 8, 10 |
| **Requirements Covered** | FR-13, FR-14 |
| **Priority** | MVP |

---

## Pre-Flight Check

MASTER FILE PRE-FLIGHT
- expensesnap-MASTER.md is attached
- Previous phase status: Phase 7 = Complete
- All phases prior to Phase 7 also show Complete

If Phase 7 is not Complete, output:
"BLOCKED: Phase 7 is not marked Complete in the MASTER file. Complete Phase 7 before running this phase."
And stop generation.

---

## Objective

This phase delivers the core value proposition beyond capture: instant visibility into spending via a default weekly dashboard with a category pie chart and the ability to switch time periods.

---

## Prerequisites

- Phase 2's ExpenseDao.getByDateRange() exists
- Phase 7's category list exists for chart labeling

---

## What to Build

**Frontend components / screens**
- DashboardScreen (Compose): defaults to current-week view on open, displaying total dollar amount and a pie chart segmented by category
- PeriodSelector (Compose): toggle/segmented control for Week / Month / Year
- CategoryPieChart (Compose wrapper around Vico or MPAndroidChart): renders category-segmented spending for the selected period
- EmptyStateView (Compose): "No expenses yet — capture your first receipt" message with a CTA button when no data exists for the period

**Business logic / services**
- DashboardViewModel: queries ExpenseDao.getByDateRange() for the selected period (week/month/year), aggregates total and per-category sums, exposes as UI state
- Date-range calculation utility: current week (Mon-Sun), current month, current calendar year

---

## Acceptance Criteria

- Opening the dashboard defaults to the current week's total and pie chart (FR-13)
- Switching to Month or Year recalculates and re-renders the total and pie chart correctly (FR-14)
- A period with zero expenses shows the empty state instead of a blank/broken chart
- Pie chart segments visually match the category totals returned by the ViewModel

---

## Files Created or Modified

| File Path | Action | Description |
|---|---|---|
| app/src/main/java/com/expensesnap/app/ui/DashboardScreen.kt | Create | Dashboard UI with period selector |
| app/src/main/java/com/expensesnap/app/ui/CategoryPieChart.kt | Create | Pie chart component |
| app/src/main/java/com/expensesnap/app/ui/EmptyStateView.kt | Create | Empty-state composable |
| app/src/main/java/com/expensesnap/app/viewmodel/DashboardViewModel.kt | Create | Period aggregation logic |
| app/build.gradle.kts | Modify | Add charting library dependency |

---

## Phase Completion — Update MASTER File

Change:
| Phase 8 | Dashboard & Reporting (MVP) | Not Started | — |

To:
| Phase 8 | Dashboard & Reporting (MVP) | Complete | {today's date} |

If blocked:
| Phase 8 | Dashboard & Reporting (MVP) | Blocked | {reason for blockage} |

Save the updated MASTER file before proceeding to Phase 9.

---

## Notes & Risks

Per-transaction drill-down (FR-15) is explicitly deferred past v1 — do not add tap-to-detail interactions on pie chart segments in this phase.
