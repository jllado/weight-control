# Real Health Data Beta Readiness TODO

**29 November 2026.** The approved engineering scope uses one production deployment with owner and tester roles. The deployed release covers account isolation, a bilingual tester experience, export and closure. External privacy sign-off, operational readiness items and the decision to invite real participants remain open.

The [readiness plan](plan.md) lists enabled features, API routes, live stores and operator instructions. Unchecked verification items require a recorded result.

For each completed task, record the responsible role, date, candidate/environment, sanitised evidence, and remaining findings in the readiness evidence register. Keep confidential evidence outside Git; do not paste credentials, health records, personal identifiers, or legal advice into this checklist.

## Production verification on 29 November 2026

Engineering verified release commit `94693e83` and source tree `c2df069cd8f057d3c7b3d197bea923673e86a124` on the existing production deployment at 20:40 UTC.

| Check | Evidence |
| --- | --- |
| Full release suite | 1,399 backend tests (686 s), 798 browser tests (751 s), two installed-app upgrade tests (29 s) and 58 release-script tests (24 s) passed. Both production artifacts were built from the verified tree. |
| Synthetic accounts | An isolated MariaDB instance and browser fixtures covered invitation, verified sign-in, account isolation, revocation, live export and transactional deletion. Tests included delayed session responses and sign-out during a pending owner save. |
| Production deployment | Deployment exited successfully in 111 s. The release verifier passed in 7 s. An independent run of `scripts/verify-deployment.py` confirmed the same tree in the frontend and backend and passed the readiness checks. |
| Live browser | A fresh browser session reached Google sign-in, switched from English to Español and showed “Idioma”. The signed-in owner opened **Account → Beta invitations** and the list contained zero invitations. |

Production checks used read-only access and a pre-login language selection. Tracking, closure and data-isolation tests used synthetic records. No participant was invited. Independent privacy review, backup/retention procedures and the real-participant release decision remain separate checklist items.

## 1. Inventory and cohort scope

Engineering can proceed with synthetic records. External onboarding also depends on the Go decision in the [recruitment TODO](../tester-recruitment/todo.md).

- [ ] Assign the project owner, privacy reviewer, technical implementer, verification reviewer, and incident primary/backup contacts.
- [x] Record the approved application scope and single-deployment account model in the readiness plan.
- [ ] Record the recruitment and real-participant decisions before issuing external invitations.
- [ ] Inventory data categories, purposes, endpoints, database tables, files, derived summaries, caches, browser storage, backups, logs, email, push, and support copies.
- [ ] Map providers, subprocessors, locations, transfers, credentials, operational access, and retention responsibilities.
- [x] Document the implemented identity, invitation, tester record, export and live-deletion paths.
- [ ] Reconcile these paths with the operational inventory and document remaining evidence gaps.
- [x] Document the tester API boundary and the separation between copying a journal prompt and the owner’s private Coach.
- [x] Record the test environment and synthetic fixtures. `BetaAccessIntegrationTest` and `BetaRecordsIntegrationTest` run against an isolated MariaDB database with synthetic owner and tester identities. The browser uses mocked Google sign-in, API records and delivery targets.

Definition of done: an owned inventory and endpoint/store coverage matrix exist, and the intended cohort boundaries and unresolved findings are explicit.

## 2. Focused privacy review

Dependencies: milestone 1 inventory and scope.

- [ ] Review the actual data flows with a Spanish privacy professional using the existing [legal review pack](../tester-recruitment/legal-review-pack.es.md).
- [ ] Confirm controller disclosures, monitored contact channel, processor agreements, subprocessors, and transfer safeguards.
- [ ] Record the Article 6 basis and applicable Article 9 condition for each purpose, including any future AI disclosure.
- [ ] Review consent evidence, withdrawal, beta terms, data minimisation, and the separation of recruitment from application processing.
- [ ] Document whether a DPIA and DPO are required, with reasons, and complete or assign any resulting obligations.
- [ ] Approve concrete retention triggers/deadlines for all stores and narrowly justified exceptions.
- [ ] Define access, export, rectification, deletion, and other applicable rights procedures, proportionate identity verification, and response deadlines.
- [ ] Record review findings with severity, owners, required fixes, and acceptance criteria; keep public wording as draft until it matches the implemented service.

Definition of done: reviewed requirements and a remediation register are available; completed review does not imply technical fixes have passed.

## 3. Authentication and isolation remediation

Use the approved application scope. Apply any additional remediation arising from professional review before accepting real participants.

- [x] Implement owner-managed invitation and revocation, verified Google subject binding and a server-enforced tester API boundary. The migration creates zero invitations.
- [ ] Verify Google token validation, session cookies, CSRF protection, and CORS/origin settings against the authentication design.
- [x] Implement the stored membership/version check before cookie renewal, all-device tester sign-out and revocation across reinstatement.
- [ ] Verify these paths, expiry and account removal on the release candidate.
- [ ] Audit and correct ownership enforcement for direct/nested identifiers, CRUD, lists, aggregates, summaries, exports, files, and scheduled work.
- [ ] Verify user scoping in the shared production architecture, restricted operator/backup access and owner-only email and push destinations, including shared-browser account switching.
- [ ] Verify named operational access, administrative account security, and credential rotation procedures.
- [ ] Remove unnecessary health payloads, credentials, and signed URLs from logs, alerts, and support evidence.
- [ ] Keep the private single-user Coach credential and Actions unavailable to testers.

Definition of done: scoped remediation is implemented and ready for verification; remaining findings are recorded, and no external tester has received access through this checklist.

## 4. Export, deletion, and retention implementation

Dependencies: milestones 2 and 3; reviewed retention and access requirements.

- [x] Implement authenticated tester JSON export and transactional live-account deletion.
- [ ] Check the full inventory against the export and deletion contract, including backups, support/recruitment copies and representations to participants.
- [ ] Define and implement the distinction between individual-record deletion, consent withdrawal, account closure, and scheduled expiry.
- [x] Verify live closure denies prior sessions and prevents automatic re-registration. The two integration suites independently check the other tester’s records and the owner’s protected routes.
- [ ] Apply deletion to database records, uploaded files, derived data, sessions, external grants, push subscriptions, and applicable provider/support copies.
- [ ] Exercise transaction rollback on failed live deletion and safe retry. Assign external-copy follow-up and document a recovery path for a lost response or a revoked tester.
- [ ] Document restricted legal retention, provider limitations, backup expiry, and handling of copies already shared with external AI services.
- [ ] Implement deletion reconciliation before restored data can become accessible.
- [ ] Assign the deletion schedule and evidence review to an operator; verify that public wording matches actual behaviour.

Definition of done: export, deletion, retention, and recovery procedures cover every inventoried store and are ready to demonstrate with synthetic accounts.

## 5. Incident preparation

Dependencies: milestone 1 ownership and inventory; milestone 2 legal requirements; implemented containment controls.

- [ ] Write the restricted incident runbook with contacts, escalation, awareness timestamps, evidence handling, and provider coordination.
- [ ] Document containment, credential/session revocation, restoration, and safe reopening procedures.
- [ ] Prepare a breach register and assessment of affected people, data, consequences, and risk.
- [ ] Document the authority-notification decision and applicable 72-hour requirement, including reasons for any delay.
- [ ] Document when affected people must be informed without undue delay and any applicable exceptions.
- [ ] Prepare communication templates and assign review responsibility without sending real notices during drills.
- [ ] Schedule a synthetic tabletop exercise and record corrective actions from it.

Definition of done: primary and backup contacts can execute the runbook, and notification decisions can be supported by recorded evidence.

## 6. Technical verification and operational exercises

Dependencies: milestones 3–5 implemented; synthetic fixtures and isolated environment ready.

- [x] Select focused checks. Run `scripts/check.sh backend test --tests '*Beta*'` for database and access coverage, `scripts/check.sh frontend test:api` for model and locale coverage, and `scripts/check.sh frontend playwright test --grep 'invite-only beta'` against the browser test build. Release validation also covers notifications, scheduled email, existing owner features and PWA upgrades.
- [ ] Verify valid invited access and rejection of uninvited, missing, invalid, expired, and revoked credentials.
- [ ] Exercise renewal, logout, copied-token replay, account removal, and the promised revocation boundaries.
- [ ] Use synthetic users A and B to test cross-user direct/nested IDs, CRUD, lists, aggregates, summaries, exports, and files; independently confirm no protected output or side effects.
- [ ] Verify restricted feature routes, owner/operator endpoints, signed file access where applicable, and background email/push recipients.
- [ ] Export and delete synthetic account A; check every applicable store, denied subsequent access, and preservation of B's data.
- [x] Exercise rollback and retry in the live database schema. `failedClosurePreservesMembershipAndEveryLiveRecordUntilRetrySucceeds` checks the membership, records, access cookie and subsequent successful closure.
- [ ] Obtain explicit authorisation before any backup/restore operation; verify deletion reconciliation using only synthetic data in an isolated restoration exercise.
- [ ] Complete the breach tabletop and demonstrate containment, risk assessment, notification decisions, evidence protection, and recovery.
- [ ] Check English and Spanish, first sign-in language, language persistence, mouse/keyboard/mobile wizard selection and skip, re-entry to settings and owner regression.
- [ ] Check daily and weekly routine completions, dated changes to selection and cadence, historical denominators, fully empty and sparse body measurements, the previous/first changes, the seven-calendar-day mean with its reading count, and date-scoped chart gaps.
- [ ] Exercise journal save, edit, delete and history. Check that preview and Copy stay on device, ordinary ChatGPT opens without data in the URL, and only deliberate paste/submit shares content.
- [ ] Check account export and closure, reviewed privacy disclosures and long labels on mobile and desktop.
- [ ] Record commands, exit codes, stage/cleanup timings, candidate identity, results, and reviewer disposition; rerun failing checks first after fixes.

Definition of done: the scope coverage matrix has reproducible passing evidence, and blocking findings have been resolved and verified.

## 7. Real-data beta release decision

Dependencies: recorded recruitment Go decision and milestones 1–6 complete.

- [ ] Reconcile final privacy information and beta terms with the implemented scope, providers, consent, retention, deletion, and incident procedures.
- [ ] Obtain privacy-review closure and technical acceptance; document any residual non-blocking risks and their owners.
- [ ] Confirm readiness evidence, rights-channel operation, administrative access, and incident contacts are current.
- [ ] Record a dated owner Go/No-go decision for accepting real participant health data; an incomplete blocking requirement means No-go.
- [x] Follow the [release skill](../../.agents/skills/release-plan/SKILL.md), including the complete artifact gate for authentication/authorisation or other qualifying changes.
- [x] Verify the actual shared deployment’s frontend/backend identities and readiness. Record synthetic A/B and owner evidence against the released candidate and the scope of any live smoke checks.
- [ ] Invite only the approved cohort after the gate passes and record ongoing retention and incident responsibilities.

Completion requires a verified shared deployment, professional review and an owner decision for the approved data and participants. Marketplace distribution has its own workstream.

## 8. Later: external Coach and marketplace readiness

Dependencies: separate approval of AI scope and delivery plan; applicable milestones above repeated for the expanded processing.

- [ ] Review [Coach domains, context, Actions and instructions](../coach/plan.md) and the [Coach TODO](../coach/todo.md); reconcile the future marketplace goal with the current private-only architecture.
- [ ] Confirm the supported public distribution route, eligibility, health-data restrictions, publisher information, and current authentication requirements.
- [ ] Design and implement individual authorisation, least privilege, revocation, and isolation for the integration; never share the owner's Action token.
- [ ] Review additional data flows, provider terms, consent/disclosures, and deletion limitations before real records reach AI services.
- [ ] Verify two-user read/write isolation, grant withdrawal, scoped context, signed-file access where applicable, and existing write-confirmation/reflection semantics.
- [ ] For existing GPT schema/instruction changes, run `scripts/check.sh frontend check:coach` and preserve its documented operation and text limits.
- [ ] Deploy supporting backend changes before separately publishing and checking the matching GPT/plugin configuration.
- [ ] Verify live synthetic conversations, confirmed writes, independent read-back, and persisted published configuration; repository checks alone do not establish live acceptance.
- [ ] Record a separate release decision and any required marketplace review outcome before announcing availability.

Definition of done: the authorised public integration has its own privacy and technical evidence, verified deployment/publication, and release decision.
