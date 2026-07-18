<!-- filename: expensesnap-Phase-2.md -->

# ExpenseSnap — Phase 2: Database Schema & Data Models

| Field | Value |
|---|---|
| **Phase** | 2 of 12 |
| **Scope** | Build the Room database, entities, DAOs, and the 30-day auto-purge job |
| **Depends On** | Phase 1 |
| **PRD Sections** | 7, 8, 9 |
| **Requirements Covered** | FR-11, NFR-3 |
| **Priority** | MVP |

---

## Pre-Flight Check

MASTER FILE PRE-FLIGHT
- expensesnap-MASTER.md is attached
- Phase Status table located in MASTER file
- Previous phase status: Phase 1 = Complete
  (If status is Not Started or Blocked, STOP — do not proceed.)
- All phases prior to Phase 1 also show Complete

If Phase 1 is not Complete, output:
"BLOCKED: Phase 1 is not marked Complete in the MASTER file. Complete Phase 1 before running this phase."
And stop generation.

---

## Objective

This phase creates the persistent local data layer — Expense and Category entities plus a background purge job — that every capture, extraction, and dashboard feature will read from and write to.

---

## Prerequisites

- Phase 1 project scaffold exists and builds
- Room and WorkManager dependencies already declared in build.gradle.kts

---

## What to Build

**Data models / schema**
- ExpenseEntity: id (UUID), vendor (String), date (Long/epoch), amount (Double), categoryId (FK), paymentMethod (String, nullable), source (enum: PHOTO, EMAIL_SHARE, MANUAL), createdAt (Long)
- CategoryEntity: id (UUID), name (String), isDefault (Boolean)
- Pre-populate default categories on first launch: Groceries, Travel, Office Supplies, Dining, Utilities, Other

**Backend logic (on-device)**
- ExpenseDao: insert, update, delete, getById, getByDateRange, getAll
- CategoryDao: insert, update, delete, getAll; on category delete, expenses referencing it are reassigned to "Uncategorized" or prompt reassignment
- AppDatabase: Room database singleton wiring both DAOs
- PurgeWorker (WorkManager CoroutineWorker): runs daily, deletes ExpenseEntity rows where createdAt is older than 30 days
- DatabaseSeeder: runs once on first app launch to insert default categories

**Configuration changes**
- Register PurgeWorker as a periodic WorkManager request in Application.onCreate()

---

## Acceptance Criteria

- App launches with default categories pre-populated in the database
- Inserting a test ExpenseEntity and querying it back returns correct data
- PurgeWorker correctly deletes expenses with createdAt older than 30 days in a unit test using a fake clock
- No expense records persist beyond 30 days without explicit re-entry

---

## Files Created or Modified

| File Path | Action | Description |
|---|---|---|
| app/src/main/java/com/expensesnap/app/data/ExpenseEntity.kt | Create | Room entity for expenses |
| app/src/main/java/com/expensesnap/app/data/CategoryEntity.kt | Create | Room entity for categories |
| app/src/main/java/com/expensesnap/app/data/ExpenseDao.kt | Create | DAO for expense CRUD |
| app/src/main/java/com/expensesnap/app/data/CategoryDao.kt | Create | DAO for category CRUD |
| app/src/main/java/com/expensesnap/app/data/AppDatabase.kt | Create | Room database singleton |
| app/src/main/java/com/expensesnap/app/worker/PurgeWorker.kt | Create | 30-day auto-purge job |
| app/src/main/java/com/expensesnap/app/data/DatabaseSeeder.kt | Create | First-launch default category seeding |
| app/src/main/java/com/expensesnap/app/ExpenseSnapApplication.kt | Create | Application class registering the worker |

---

## Phase Completion — Update MASTER File

Change:
| Phase 2 | Database Schema & Data Models | Not Started | — |

To:
| Phase 2 | Database Schema & Data Models | Complete | {today's date} |

If blocked:
| Phase 2 | Database Schema & Data Models | Blocked | {reason for blockage} |

Save the updated MASTER file before proceeding to Phase 3.

---

## Notes & Risks

Receipt images are explicitly never persisted — only structured extracted fields are stored — so no image storage schema should be added here. WorkManager's periodic job granularity is ~15 minutes minimum; daily purge checks are more than sufficient for the 30-day retention requirement.
