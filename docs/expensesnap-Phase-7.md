<!-- filename: expensesnap-Phase-7.md -->

# ExpenseSnap — Phase 7: Category Management

| Field | Value |
|---|---|
| **Phase** | 7 of 12 |
| **Scope** | Category CRUD screen with reassignment-on-delete logic |
| **Depends On** | Phase 6 |
| **PRD Sections** | 7, 8, 10 |
| **Requirements Covered** | FR-9, FR-10 |
| **Priority** | MVP |

---

## Pre-Flight Check

MASTER FILE PRE-FLIGHT
- expensesnap-MASTER.md is attached
- Previous phase status: Phase 6 = Complete
- All phases prior to Phase 6 also show Complete

If Phase 6 is not Complete, output:
"BLOCKED: Phase 6 is not marked Complete in the MASTER file. Complete Phase 6 before running this phase."
And stop generation.

---

## Objective

This phase gives users full control over expense categories, letting them tailor the default set to their own spending patterns before relying on the dashboard's category breakdown.

---

## Prerequisites

- Phase 2's CategoryDao and default categories exist

---

## What to Build

**Frontend components / screens**
- CategoryManagementScreen (Compose): list of existing categories with add/rename/delete actions
- AddEditCategoryDialog (Compose): text input for category name, used for both add and rename flows
- ReassignCategoryDialog (Compose): shown when deleting a category currently in use, letting the user pick a replacement category or leave expenses uncategorized

**Business logic / services**
- CategoryViewModel: add/rename/delete operations against CategoryDao; on delete, checks ExpenseDao for expenses referencing the category and triggers ReassignCategoryDialog if any exist

---

## Acceptance Criteria

- New categories can be added and immediately appear in the manual entry and review-screen dropdowns (FR-10)
- Renaming a category updates its name everywhere it's referenced
- Deleting a category with associated expenses prompts reassignment rather than silently orphaning records (FR-10)
- Default categories (Groceries, Travel, Office Supplies, etc.) are present on first launch (FR-9)

---

## Files Created or Modified

| File Path | Action | Description |
|---|---|---|
| app/src/main/java/com/expensesnap/app/ui/CategoryManagementScreen.kt | Create | Category list and CRUD UI |
| app/src/main/java/com/expensesnap/app/ui/AddEditCategoryDialog.kt | Create | Add/rename dialog |
| app/src/main/java/com/expensesnap/app/ui/ReassignCategoryDialog.kt | Create | Delete-reassignment dialog |
| app/src/main/java/com/expensesnap/app/viewmodel/CategoryViewModel.kt | Create | Category CRUD and reassignment logic |

---

## Phase Completion — Update MASTER File

Change:
| Phase 7 | Category Management | Not Started | — |

To:
| Phase 7 | Category Management | Complete | {today's date} |

If blocked:
| Phase 7 | Category Management | Blocked | {reason for blockage} |

Save the updated MASTER file before proceeding to Phase 8.

---

## Notes & Risks

Deleting the last remaining category should be disallowed or auto-create an "Uncategorized" fallback to avoid an unassignable state.
