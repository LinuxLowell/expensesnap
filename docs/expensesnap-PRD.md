<!-- filename: expensesnap-PRD.md -->

# ExpenseSnap — Product Requirements Document

| Field | Value |
|---|---|
| **App Name** | ExpenseSnap |
| **Document Status** | DRAFT |
| **Version** | 1.0 |
| **Date** | July 12, 2026 |
| **Derived From** | App Idea Brief + Discovery Deep-Dive CSV |

## 1. Product Summary

Tracking expenses today forces individuals and small business owners into manual spreadsheet entry, physical receipt piles, and scattered email searches — a slow, error-prone process where paper receipts get lost and email receipts fall through the cracks entirely. ExpenseSnap solves this by letting a user snap a photo of a receipt (or share an email receipt via the phone's native share sheet) and instantly extracting vendor, date, amount, category, and payment method with no manual entry required.

This matters to the user because it eliminates the single biggest source of friction in personal and small-business financial hygiene: the moment-of-purchase capture gap. It matters from a product standpoint because ExpenseSnap is being built and distributed as a free, open-source, privacy-first Android application (GitHub/F-Droid only, no Google Play, no backend, no hosted component), which differentiates it from subscription-based competitors like Expensify or Mint by keeping all data permanently on-device.

The value delivered is time saved plus a new level of spending visibility via a dashboard that shows weekly, monthly, and yearly spending broken down by category in a pie chart. The **Key Insight** underlying the product is that combining receipt-photo capture with on-device email-receipt sharing removes the two biggest failure points in expense tracking — lost paper and forgotten emails — making near-zero-effort expense tracking finally realistic.

Because the app has no backend, no accounts, and no monetization layer, v1 is scoped tightly around capture, extraction, and a lightweight local dashboard, with everything else (exports, integrations, multi-user support) explicitly deferred.

## 2. As-Is State

Today, individual consumers and small business owners reconstruct their spending by manually entering paper and email receipts into spreadsheets [file:2]. Pain points and inefficiencies for the primary user persona include:

- Paper receipts are physically lost before they are ever recorded [file:2]
- Email receipts are forgotten or buried in inboxes and never make it into a tracking system [file:2]
- Manual spreadsheet entry is slow, tedious, and error-prone, discouraging consistent use [file:2]
- There is no fast, low-effort way to capture spending data at the moment a purchase happens [file:2]

For the secondary buyer/audience persona (accountants and bookkeepers), the as-is state means working with incomplete or messy client records, since clients rarely maintain organized receipt data, requiring accountants to chase down missing documentation at tax time [file:2].

## 3. Desired State

After ExpenseSnap exists, a user opens the app, takes a single-tap photo of a receipt, briefly confirms or corrects the auto-extracted fields, and is done — with data retained entirely on the device [file:1]. Users can also share an email receipt directly to the app via the Android share sheet rather than forwarding it anywhere external, and manually log cash expenses that have no receipt at all [file:1].

The workflow changes end-to-end as follows: capture (photo or share) → automatic extraction of vendor, date, amount, category, and payment method → user confirmation/edit screen → save to on-device storage → visibility via a weekly-default dashboard showing total spend and a category breakdown pie chart [file:1]. This becomes faster (single-tap capture, no manual typing), safer (no data ever leaves the phone, nothing sent to a cloud or third party), and more valuable (instant category-level spending awareness that didn't exist before) [file:1][file:2].

The ideal end state for the primary user persona is near-zero-effort tracking with full local privacy; for the secondary accountant/bookkeeper audience, the ideal end state (post-v1) is receiving clean exported records rather than incomplete raw data, though this is explicitly deferred past v1 [file:1].

## 4. Measures of Success

Analytics & Reporting discovery answers indicate no operator-side metrics are needed since there is no backend or hosted component (answer: NA) [file:1]. Success is instead framed around on-device functional outcomes:

**Primary metrics**
- Receipt extraction success rate (photo yields usable vendor/date/amount/category data) — baseline unknown, target: high accuracy on clear photos, ongoing
- Time from app open to saved expense — baseline unknown, target: minimize (single-tap flow) [file:1]

**Secondary metrics**
- Frequency of manual corrections needed after extraction — baseline unknown, target: low, indicates extraction quality [file:1]
- Usage of manual cash-expense entry vs. photo capture — baseline unknown, informational only

**Guardrail metrics**
- No expense data ever transmitted off-device (privacy guardrail, must remain zero) [file:1]
- Data retention adherence: expense data purged from device after 30 days as specified [file:1]

## 5. Business Context

ExpenseSnap is not a revenue-generating product; the Monetization & Access Control answers confirm it will be distributed only as a free, open-source download on GitHub and/or F-Droid, explicitly excluding the Google Play Store [file:1]. There are no subscription tiers, no payment processing, and no access provisioning/revocation logic needed [file:1].

The strategic relevance lies in solving a widely-felt problem — the two biggest failure points in expense tracking (lost paper, forgotten emails) — with a privacy-first, zero-cost alternative to commercial tools like Expensify or Mint [file:2]. Because there is no backend, no compliance regime (SOC 2, GDPR, PCI DSS) applies, and no infrastructure costs are incurred, making "now" an appropriate time to build since the scope is self-contained and requires no ongoing operational budget or team, per the Launch & Maintenance answers (budget and team: none) [file:1].

## 6. Jobs To Be Done (JTBD) Stories

Single persona — no distinct buyer persona. Monetization answers confirm free open-source distribution with no purchasing decision-maker separate from the end user [file:1].

**User Persona JTBD**

- When I've just paid for something and have a paper receipt in hand, I want to snap a photo in one tap, so I can capture the expense before the receipt gets lost. Pain: receipts get lost before being recorded [file:2]. Need: instant, frictionless capture. Motivation: avoid data loss. Expected value: zero-effort record creation.
- When I receive an email receipt, I want to share it directly to the app instead of forwarding it somewhere external, so I can keep the purchase data without ever exposing it off my device. Pain: forwarded receipts fall through the cracks and require an external inbox. Need: on-device only workflow. Motivation: privacy and simplicity. Expected value: complete, private records [file:1].
- When I pay cash with no receipt, I want to manually add the expense, so I can keep my spending record complete. Pain: cash transactions are invisible to receipt-based systems. Need: manual entry fallback. Motivation: completeness. Expected value: accurate totals [file:1].
- When the extraction gets a field wrong, I want to edit it before saving, so I can trust my dashboard totals are accurate. Pain: OCR errors undermine trust. Need: an editable confirmation step. Motivation: correctness. Expected value: reliable data [file:1].
- When I want to understand my spending, I want to see a weekly default view with a category pie chart, so I can quickly gauge where my money is going without digging through records. Pain: no visibility into aggregate spending today. Need: at-a-glance dashboard. Motivation: financial awareness. Expected value: instant insight [file:1].

## 7. Core Concepts

**Primary entities/objects**
- Expense record: vendor, date, total amount, category, payment method (if available), source (photo/email-share/manual) [file:1]
- Category: default set of common categories, user-editable (add/remove/rename) [file:1]
- Receipt image: transient, used only for extraction; not stored in v1 (only extracted data persists) [file:1]

**Roles and permissions**: No distinct roles exist in v1 — the app is single-user, self-contained on-device, with no accounts, login, or invite mechanism [file:1].

**Key actions**: capture photo, share email receipt to app, manually add expense, review/edit extracted fields, save expense, view dashboard by week/month/year, edit/add/remove categories [file:1].

**Important states/transitions**: Capture → Extracting → Review/Confirm → Saved; error states include failed capture, failed scan, no data found, and image too blurry, each surfaced via error modals with a retake prompt [file:1].

**System behavior**: All processing (OCR/extraction) happens on-device; data auto-expires after 30 days; no network calls are made for core functionality [file:1].

## 8. Functional Requirements

**Priority Key**
MVP = Minimum Viable Product
EXT = Extensibility
GP = Gold Plating

### Core Workflow — Receipt Capture

| Requirement # | Detail and Acceptance Criteria | Priority |
|---|---|---|
| FR-1 | User can launch the camera with a single tap to capture a receipt photo. AC: Camera opens directly from the app's main screen with one tap; no intermediate menu required [file:1]. | MVP |
| FR-2 | System prompts a retake if the photo is blurry, poorly lit, or incorrectly cropped. AC: Image quality is validated post-capture; if it fails validation, an error modal appears prompting retake; user can retry or cancel [file:1]. | MVP |
| FR-3 | User can share an email receipt directly to the app via Android's native share sheet. AC: App appears as a share target for emails; shared content is parsed for extractable data entirely on-device; no data leaves the device at any point [file:1]. | MVP |
| FR-4 | If a shared email contains no extractable purchase data, the user is notified via an error state. AC: Error modal is shown indicating no data could be found; no partial/garbage record is saved [file:1]. | MVP |
| FR-5 | User can manually add an expense with no receipt (e.g., cash transaction). AC: Manual entry form supports vendor, date, amount, category, payment method fields; saved identically to captured expenses [file:1]. | MVP |

### Core Workflow — Extraction & Review

| Requirement # | Detail and Acceptance Criteria | Priority |
|---|---|---|
| FR-6 | System extracts vendor, date, total amount, category, and payment method (if available) from a captured or shared receipt. AC: Extraction runs fully on-device using an open-source, royalty-free, self-contained OCR engine; extracted fields populate a review screen [file:1]. | MVP |
| FR-7 | User can review and edit any auto-extracted field before saving. AC: Confirmation screen displays all extracted fields as editable inputs; user must confirm/save to persist the record; corrections overwrite extracted values [file:1]. | MVP |
| FR-8 | System distinguishes and communicates success vs. error states during extraction. AC: Success = receipt scanned and data read, confirmation screen shown; errors (can't take picture, can't scan picture, can't find data, image too blurry) are each communicated via a distinct error modal [file:1]. | MVP |

### Core Workflow — Categories & Data Management

| Requirement # | Detail and Acceptance Criteria | Priority |
|---|---|---|
| FR-9 | System provides a default set of common expense categories. AC: Categories such as groceries, travel, office supplies are pre-populated on first launch [file:1]. | MVP |
| FR-10 | User can add, edit, and remove categories. AC: Category management screen allows create/rename/delete; deleting a category in use prompts reassignment or leaves expense uncategorized [file:1]. | MVP |
| FR-11 | System stores expense data locally for 30 days, after which data is purged. AC: Expense records older than 30 days are automatically deleted from device storage; no user recovery mechanism exists beyond that window [file:1]. | MVP |
| FR-12 | Receipt images are not persisted after extraction. AC: Once data is extracted and saved, the underlying image is discarded; only structured data remains [file:1]. | MVP |

### Reporting & Analytics

| Requirement # | Detail and Acceptance Criteria | Priority |
|---|---|---|
| FR-13 | Dashboard defaults to a weekly view showing total spend and a category breakdown pie chart. AC: On dashboard open, week view loads by default with total dollar amount and pie chart segmented by category [file:1]. | MVP |
| FR-14 | User can switch dashboard view between week, month, and year. AC: Toggle or selector changes aggregation period and recalculates total/pie chart accordingly [file:1]. | MVP |
| FR-15 | Drill-down detail (per-transaction detail within a period) is deferred post-v1. AC: v1 dashboard shows aggregate totals and category breakdown only; no per-transaction drill-down UI [file:1]. | EXT |
| FR-16 | User can view monthly and annual reports broken down by category and by vendor. AC: Report screen aggregates historical data by category and separately by vendor, filterable by month or year [file:1]. | EXT |
| FR-17 | Automatic duplicate-receipt detection and spending alerts are nice-to-have, deferred features. AC: Not built in v1; flagged for future release [file:1]. | GP |

### Explicitly Out of Scope for v1 (per FR set)

| Requirement # | Detail and Acceptance Criteria | Priority |
|---|---|---|
| FR-18 | Export of expense data (CSV, PDF, accounting-software format) is not required in v1. AC: No export UI or file-generation logic present in v1 build [file:1]. | EXT |
| FR-19 | Multi-currency support is out of scope; v1 supports USD only. AC: All amount fields assume USD; no currency selector exists [file:1]. | EXT |
| FR-20 | Bulk import of historical receipts at onboarding is out of scope for v1. AC: Onboarding flow contains no import step [file:1]. | EXT |
| FR-21 | Accounting software integration (QuickBooks, Xero, FreshBooks) is deferred; if built later, it will be export-only. AC: No live integration in v1 [file:1]. | EXT |

## 9. Non-Functional Requirements

**Priority Key**
MVP = Minimum Viable Product
EXT = Extensibility
GP = Gold Plating

| Requirement # | Detail and Acceptance Criteria | Priority |
|---|---|---|
| NFR-1 | Security: No expense data, receipt images, or extracted fields ever leave the device. AC: No network calls are made for core capture/extraction/storage functionality; verified via network traffic audit [file:1]. | MVP |
| NFR-2 | Authentication/Authorization: No login is required; the app is single-user and self-contained. AC: No auth screens exist; app is fully usable immediately after install [file:1]. | MVP |
| NFR-3 | Privacy/Data handling: All data is retained locally for 30 days and then automatically deleted. AC: Automated purge job runs on-device; no data persists beyond 30 days without explicit user re-entry [file:1]. | MVP |
| NFR-4 | Performance: Extraction must occur in near real-time for a typical volume of ~30 receipts per device per month. AC: Extraction completes and returns a review screen within a few seconds of capture on typical Android hardware [file:1]. | MVP |
| NFR-5 | Scalability: No server-side scaling is required since there is no backend; scale is bound only by on-device processing. AC: App remains responsive processing up to expected monthly receipt volume per device [file:1]. | MVP |
| NFR-6 | Reliability/Availability: Offline-first — receipt capture must function fully without connectivity. AC: All core flows (capture, extraction, save, dashboard) work with the device in airplane mode [file:1]. | MVP |
| NFR-7 | Multi-tenancy: Not applicable — the app is single-tenant, single-device, single-user by design [file:1]. | MVP |
| NFR-8 | Compliance: No SOC 2, GDPR, or PCI DSS requirements apply since no payment data is stored and no data is transmitted or centrally retained [file:1]. | MVP |
| NFR-9 | Platform constraint: v1 targets Android only; no iOS support at launch [file:1]. | MVP |
| NFR-10 | Distribution constraint: App must be distributable via GitHub and/or F-Droid as open source; must not depend on Google Play services [file:1]. | MVP |
| NFR-11 | Accessibility: No screen-reader or high-contrast requirements are mandated for v1 [file:1]. | EXT |
| NFR-12 | Localization: Not addressed in discovery; single-currency (USD), presumed English-only for v1 [Assumed — not answered in discovery]. | EXT |
| NFR-13 | Logging/Observability: No operator-side analytics or monitoring is required since there is no backend or admin panel [file:1]. | GP |
| NFR-14 | Feature flags/rollout controls: Not applicable given the open-source, non-hosted distribution model with no remote configuration [file:1]. | GP |
| NFR-15 | Auditability: Not required; no accountant/bookkeeper access layer exists in v1 [file:1]. | EXT |

## 10. User Experience Design Notes

**Primary user flow (photo capture)**: Open app → single-tap camera launch → take photo → automatic extraction → review/confirm screen with editable fields → save → return to dashboard [file:1].

**Primary user flow (email share)**: In email app, use Android share sheet → select ExpenseSnap → on-device parsing attempts extraction → review/confirm screen (or error modal if no data found) → save [file:1].

**Primary user flow (manual entry)**: Open app → choose manual add → fill vendor/date/amount/category/payment method → save [file:1].

**Entry points**: Direct app launch (primary), Android share sheet from email client (secondary) [file:1].

**Key screens**: Camera capture screen, extraction review/confirmation screen, manual entry form, dashboard (week/month/year toggle with total + category pie chart), category management screen [file:1].

**Empty states**: Not explicitly specified; assumed dashboard should show a "no expenses yet" message with a prompt to capture the first receipt [Assumed — not answered in discovery].

**Error states**: Distinct error modals for failed photo capture, failed scan, no extractable data found, and blurry/uncropped image, each prompting a retake or manual entry fallback [file:1].

**Success states**: Confirmation screen shown when a receipt is successfully scanned and data is read, followed by an in-app notification confirming successful processing [file:1].

**Validation/inline guidance**: Editable review screen serves as the primary validation point, letting users correct any misread field before it's persisted [file:1].

**Accessibility considerations**: None mandated for v1; screen-reader and high-contrast support explicitly deferred [file:1].

**Responsive behavior**: Mobile-only (Android native app); no desktop or tablet-optimized layout considered for v1 [file:1].

**Brand tone/visual style**: Clean and minimal visual style; no specific reference apps to emulate or avoid [file:1].

**Cognitive load/trust**: Single-tap capture and an editable confirmation step reduce friction while building trust that extracted data is accurate before it's committed to the record.

## 11. Technical Architecture Notes

Framed as guidance for the engineering team, not a final architecture decision.

- **Tech stack**: No preferred languages, frameworks, or databases were specified; team is free to choose, subject to constraints below [file:1].
- **OCR/extraction engine**: Must be self-contained on-device, open source, and royalty-free (rules out cloud APIs like Google Vision or AWS Textract) [file:1].
- **Hosting/deployment**: Not applicable — there is no backend, server, or hosted component; the entire application runs locally on the Android device [file:1].
- **Platform**: Android only at launch; no iOS support planned for v1 [file:1].
- **Distribution**: Must be packaged for distribution via GitHub releases and/or F-Droid; must avoid dependencies that require Google Play Services or the Play Store [file:1].
- **Multi-tenancy/isolation**: Not applicable; single-user, single-device architecture with no shared data store [file:1].
- **Authentication**: None — no login methods, password reset, or MFA are implemented [file:1].
- **Third-party integrations**: None in v1 — no email infrastructure (e.g., SendGrid/Mailgun), no Plaid/bank feed, no payment processor, no accounting software integration [file:1].
- **Data storage/retention**: Local, on-device storage only; extracted expense data retained for 30 days then purged; receipt images not retained after extraction [file:1].
- **Hard constraints**: No network dependency for core functionality; no root access assumptions; must function fully offline [file:1].

## 12. Assumptions

**Product assumptions**
- Dashboard should show an empty state prompting first capture when no expenses exist yet [Assumed — not answered in discovery]

**User behavior assumptions**
- Users will primarily interact with the app in short, single-purpose sessions (capture-and-done) consistent with the single-tap flow requirement [file:1]

**Business assumptions**
- No revenue model exists or is planned; the project is maintained on a volunteer/open-source basis given budget and team size were both answered "None" [file:1]

**Technical assumptions**
- Team has full latitude to select tech stack since no preference was stated [file:1]
- App will target a reasonably current Android OS baseline; specific minimum SDK version not specified [Assumed — not answered in discovery]

**Data assumptions**
- English-only, USD-only locale for v1 given no localization requirement was raised [Assumed — not answered in discovery]

**Organizational assumptions**
- Ongoing maintenance will be informal/community-driven given "None" was the stated answer for post-launch maintenance expectations [file:1]

## 13. Dependencies

| Dependency | Owner / Team | Blocking? |
|---|---|---|
| Open-source, on-device, royalty-free OCR/receipt-extraction engine | Engineering | Yes |
| Android share-sheet integration for email receipt intake | Engineering | Yes |
| F-Droid and/or GitHub release packaging pipeline | Engineering/Release Mgmt | Yes |
| On-device local database/storage layer with 30-day auto-purge logic | Engineering | Yes |
| No email infrastructure required (explicitly not needed) | N/A | No [file:1] |
| No payment processor required (explicitly not needed) | N/A | No [file:1] |

## 14. Constraints

- **Timeline/milestone**: No target launch timeline was specified [file:1]
- **Budget/staffing**: No budget and no dedicated team is available for building or maintaining the app post-launch [file:1]
- **Technical**: Must run fully offline, on-device only, using open-source/royalty-free OCR; Android-only; no Google Play Store distribution [file:1]
- **Compliance**: None apply (no SOC 2, GDPR, PCI DSS) since no data is transmitted or centrally stored [file:1]
- **Explicit v1 scope exclusions**: Receipt image storage, export functionality, multi-currency support, dashboard drill-down detail, accounting software integration, bank/card feed integration, bulk historical import, multi-user/role support, notifications digest, admin panel, duplicate detection, and spending alerts are all out of scope for v1 [file:1]
- **Known tradeoffs**: Choosing to discard receipt images after extraction trades away an audit trail for simplicity and reduced storage/privacy risk [file:1]

## 15. Open Questions

| # | Question | Discovery Group | Impact if Unresolved |
|---|---|---|---|
| 1 | What happens exactly when a shared email isn't a receipt or contains no extractable data — is there any fallback beyond an error modal (e.g., save as unclassified)? | Workflows & User Journeys | Medium — affects error-handling completeness and user trust in the share flow [file:1] |
| 2 | What is the expected number of users at launch and anticipated year-one growth? | Performance & Scale | Low — since there is no backend, this mainly affects distribution/community-support planning rather than architecture [file:1] |
| 3 | What internal metrics, if any, should be tracked given there's no backend (e.g., anonymized local-only usage stats)? | Analytics & Reporting | Low — affects ability to measure product success but does not block launch [file:1] |
