# Actions and weekly recommendations

Plan → Actions provides Active, Suggestions and History. Home displays up to three selected-date attempts between Progress overview and Week Score without changing dashboard scores.

Every Europe/Madrid calendar day is eligible from the start date. An unchecked action keeps the streak earned through the preceding day while the selected date is still open and is either today or the owner's current dashboard date. Completing the day ends that grace period. Undoing day completion restores it on the open dashboard date. An earlier gap still breaks the streak. Progress rounds to the nearest whole percent and reaches 100% only when the streak meets the target. From the completion date onward, History shows the completed attempt and its check-in corrections. Earlier Active views retain the streak as of the selected date. Corrections recompute completion without deleting other checks. Stop preserves its original date and history. Goal and start date lock after the first check-in, even after undo. Starting again creates a separate attempt; there is no delete.

## Recommendations

Suggestions use the latest reflected week and current Coach plan; older reports retain their recommendations. One semantic mapper supplies app, HTML and plain text: next-week actions first, then domains in fixed order; trimmed case-insensitive exact duplicates retain first wording and every provenance label.

Source keys combine stable source identity with the SHA-256 digest of normalized original wording; URLs contain no recommendation text. Resolution requires the authenticated owner and matching current text. Reordering remains valid and replacement produces a stale-link message. Activation reuse intentionally matches normalized exact wording across owned sources; this equivalence differs from source-specific resolution. Display edits retain the original fingerprint. Explicit restart creates another attempt.

Email GET opens a draft. Scoped login return preserves its opaque source key; authenticated Save validates the source again and creates or returns the existing attempt. Actions do not mutate routines, achievements, notifications or ACTIVE_PLAN.

## HTTP and weekly evidence

Session-authenticated /api/actions supports selected-date Active/History reads, individual reads, Suggestions/source resolution, create/edit, stop/restart, and PUT/DELETE /{id}/checkins/{date}. Check-in writes return the updated attempt as of today and a `newlyCompleted` flag indicating whether that write completed it. The server owns status, streaks, capped progress and locks. Owner-row locking serializes mutations; database uniqueness enforces one check per attempt/date.

New schema-version-6 weekly summaries freeze current, previous-week and 52-week nutrition evidence: recorded/completed dates, nullable intake, independent coverage/estimates, current targets, and each date's effective calorie budget and exact macro allocation. Completed days with full applicable coverage determine each mean. Target means use the same eligible dates and round only their final result. Historical comparisons say current targets captured when saved. Existing snapshots remain unchanged.

The optional WEEKLY Coach snapshot extension adds no operation or write capability and preserves reflection and ACTIVE_PLAN contracts.

## Verification boundaries

Candidate database, HTTP and browser tests cover mutations and multipart email parity. Synthetic production attempts cannot be deleted, first checks leave permanent locks, and email delivery cannot be undone. Live acceptance stays read-only; actual user-intended attempt/check-in and email-send acceptance is recorded separately after release.
