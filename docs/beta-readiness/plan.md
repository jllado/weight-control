# Real Health Data Beta Readiness Plan

**29 November 2026.** The invite-only application is deployed on the existing production site. The owner’s invitation list was empty at verification. The [release evidence](todo.md#production-verification-on-29-november-2026) covers synthetic accounts, deployment and a live browser check. External privacy review and a decision on real participants remain pending.

## Scope

One production deployment serves the owner and invited testers. The owner keeps the existing identity, records, full application and private Coach. A new tester starts with an empty personal account. Use two synthetic testers and a synthetic owner for technical acceptance in an isolated test database. Never seed testers from production health records.

The current tester scope supersedes the broader feature list in the recruitment draft. The recruitment decision and permission to collect real health data have separate evidence. Track both in the [readiness TODO](todo.md) and [recruitment plan](../tester-recruitment/plan.md).

| Tester feature | Data and behaviour |
| --- | --- |
| English and Spanish | The first sign-in accepts the selected display language. Account settings persist later changes. User-entered routine names and journal entries retain their original language. |
| Routine setup | A skippable two-step wizard offers examples and custom routines, then daily or weekly frequency. Testers can revisit their choices. Selection and cadence changes apply from their effective date, preserving earlier check-ins and their historical denominators. |
| Dashboard and charts | Week Score and the Status, Routines and Body tabs use the tester’s dated records. The Body tab shows the latest weight, changes since the previous and first readings, and the seven-calendar-day average and reading count. The average needs two recorded days. Missing readings stay gaps. Body fat (%) and muscle mass (kg) are optional measured fields. |
| Reflection journal | One editable text entry per day. The tester can preview a prompt with that day’s routine check-ins, measured weight and journal draft, copy it locally, then open ordinary ChatGPT in a separate tab. The tester chooses whether to paste and submit the preview there. |
| My data | The tester can download a JSON export or confirm account closure. Details and limits appear below. |

Owner meals, workouts, sleep, medication, blood pressure, progress photos, administrative operations, private GPT/Coach Actions and automated Coach access stay outside tester scope. The application server enforces this boundary for direct requests.

## Invitation operations

The migration grants the existing owner role and creates zero tester invitations. The owner can open **Account → Beta invitations**, enter a Google account email and choose **Invite**. This registers access in the application. Communication with the participant is a separate action. The list shows **Invited**, **Active** or **Revoked** and provides a confirmation step for **Revoke access**.

| Owner operation | API | Effect |
| --- | --- | --- |
| List | `GET /api/admin/beta/invitations` | Shows tester membership IDs, email addresses and status. |
| Invite or reinstate | `POST /api/admin/beta/invitations` with `{"email":"tester@example.invalid"}` | Grants access to that verified Google email. The first login binds its Google subject. Reinstatement retains the existing subject and records. |
| Revoke | `DELETE /api/admin/beta/invitations/{id}` | Keeps the records, prevents login and invalidates existing cookies. A later invitation requires fresh authentication. |

Every protected browser request checks the stored membership and session version before renewal. Google sign-in selects a fresh browser login and renewal updates only that login’s cookie. A late response for an earlier login cannot switch the active account. Existing owner cookies remain usable until the next explicit transition. Tester sign-out invalidates current sessions on all devices. Closing the tester account removes the membership. Google sign-in alone then cannot recreate it. For external participants, wait for privacy sign-off, technical acceptance and the owner’s dated Go decision before using **Invite**.

## Live records and access paths

| Store or access path | Contents and handling |
| --- | --- |
| `users` | The membership row holds identity, access status, session version, language and onboarding state. An owner session manages invitations. Active testers use `/api/auth/me`, `PATCH /api/account/preferences` and their `/api/beta/` routes. |
| `beta_routines`, `beta_routine_changes`, `beta_check_ins` | Routine choices, dated selection and cadence changes, and dated completions. Choices and first-visit completion save together. Deselection preserves dated history. |
| `beta_weights`, `beta_reflections` | One measurement and one journal entry per account per date. The dashboard derives trends from the tester’s records through the selected date. |
| Export and closure | `GET /api/beta/export` returns the tester’s identity/profile, timestamps, routine choices and their dated changes, check-ins, weights and journal entries. `DELETE /api/beta/account` deletes the user and cascades to the five tracking tables in one database transaction. A failure rolls back that transaction. |
| Account boundaries | Tester record operations derive the account ID from the session. Owner jobs, inboxes, push subscriptions, reports and private Coach access use owner-scoped paths. Coach signed photo URLs remain time-limited credentials for owner photos. |
| Browser and external copies | An exported file, clipboard text, or material a tester submits to an external chat can outlive the live account. The browser PWA caches application assets. Review logs, backups, recruitment/support copies, external chat and provider retention separately. |

The implementation places no tester health information on the ChatGPT URL. Opening the site still makes a normal browser request to that provider. The private Coach connection uses its separate owner credential. The consent and privacy review should describe these two flows accurately. See the [privacy review pack](../tester-recruitment/legal-review-pack.es.md) and [current draft disclosures](../tester-recruitment/legal.es.md).

## 1. Inventory and focused privacy review

The project owner coordinates a Spanish privacy professional and the technical implementer; record named owners privately before review starts.

- Map collection, use, disclosure, storage, export, and deletion for each enabled data category, including identifiers, measurements, photos where applicable, derived summaries, and consent evidence.
- Include database tables, file storage, logs, caches, browser storage, backups, email, push subscriptions, monitoring, support exports, and external providers.
- Record each purpose, Article 6 basis, applicable Article 9 condition, retention trigger and deadline, recipient, processing location, and international-transfer safeguard.
- Review controller identity/contact details, processor agreements and subprocessors, beta terms, consent language, withdrawal, access/export/deletion requests, and how users receive privacy information.
- Determine whether a DPIA or DPO is required; retain the reasoning and complete any required assessment before the affected processing begins.
- Confirm the minimum enabled feature set, invitation criteria, cohort size, and whether any processing must be excluded pending remediation.
- Assign a monitored rights channel and a procedure for proportionate identity verification, the normal one-month response deadline, and lawful extensions or exceptions.

Deliver a findings register with severity, owner, remediation, acceptance evidence, and reviewer disposition. Keep contracts, legal advice, credentials, personal identifiers, and participant records in restricted storage outside Git. Repository status notes may record dates, roles, and sanitised results.

## 2. Authentication and user isolation

- Inventory every public, session-authenticated, administrator, scheduled-job, signed-file, and Coach route; explicitly identify the routes available to participants.
- Verify Google token signature, issuer, audience and expiry checks, invitation enforcement, secure session-cookie settings, CSRF protection, and CORS/origin policy for the actual authentication design.
- Define and verify session expiry, renewal, logout, revocation, account removal, and compromised-credential handling; do not assume deleting a browser cookie invalidates a copied token.
- Derive the acting user from trusted authentication and enforce ownership in every relevant query and mutation, including nested identifiers, lists, aggregates, exports, and file downloads.
- Verify account scoping within the shared production database, restrict operator and backup access, and exercise email/push isolation using synthetic destinations. Test switching from owner to tester on one browser profile.
- Restrict operational access to named authorised people, verify administrative account security, and prevent tokens or health payloads from appearing in logs and alerts.

Use at least two synthetic participant accounts plus an owner/operator account. Verify positive access as well as rejection; rejected requests must not reveal protected content or cause writes, notifications, or other side effects.

## 3. Export, deletion, and retention

Use the implemented live-account lifecycle above when reconciling each inventoried store with the proposed retention schedule.

- Provide an authenticated, usable export of the participant's applicable records and files, with no other person's data.
- Define record deletion, account closure, consent withdrawal, and retention expiry separately; identify any narrowly justified legal retention and restrict its use.
- On account closure, block further access and scheduled processing, revoke applicable sessions and external grants, and remove live records, files, derived data, and notification subscriptions according to the reviewed schedule.
- Include recruitment copies, support exports, email and provider-held copies where applicable; record provider responsibilities and deletion limitations.
- Document retry and recovery for real partial failures across database, file, and external operations; completion evidence must identify anything still pending.
- Set backup retention and access restrictions, and a deletion-reconciliation procedure that runs before restored data becomes available again.
- Explain that deleting Harmonovo records does not automatically delete copies already shared with ChatGPT or independently retained by a user; review provider-specific rights and retention separately.

The privacy professional reviews the schedule. The operator must document how a revoked tester, or someone unable to sign in, can exercise rights through a monitored channel. Assign ownership for outstanding copies, backup expiry and deletion reconciliation after a restoration. Review the draft terms against these limits before inviting anyone.

## 4. Incident handling

Maintain a restricted operational runbook with a primary owner, backup contact, provider contacts, and access to the tools required for containment.

1. Detect and record the incident, including the time of awareness and affected systems.
2. Contain access, revoke compromised credentials, and preserve relevant evidence without copying unnecessary health data into tickets or chat.
3. Assess affected people, data categories, confidentiality, integrity, availability, likely consequences, and remaining exposure.
4. Document every personal-data breach and the notification decision; notify the competent authority without undue delay and, where feasible, within 72 hours of awareness unless risk to people's rights and freedoms is unlikely.
5. Notify affected people without undue delay when high risk requires it, subject to applicable exceptions; record reasons and advice supporting the decision.
6. Recover safely, verify isolation and deletion reconciliation, communicate appropriately, and assign preventive follow-up work.

Run a tabletop exercise using a simulated credential leak and cross-user disclosure. Do not send real regulatory notifications, contact participants, disable production credentials, or restore production data as part of a drill. Provisioning, backup, restore, and destructive production operations require separate explicit authorisation.

## 5. Private Coach and future marketplace release

Review the [Coach architecture](../coach/plan.md), [Coach TODO](../coach/todo.md), and [publication guidance](../coach/coach-gpt.md). The existing private integration serves the owner. Any marketplace distribution requires a separate decision and acceptance workstream.

- Review Coach domains, scoped context, read/write Actions, GPT instructions, progress-photo access, consent, and transfers before permitting participant data to reach AI services.
- Require individual authorisation, least-privilege access, revocation, and cross-user acceptance for any external integration; never distribute the owner's bearer credential.
- Review current marketplace eligibility, health-data restrictions, publisher disclosures, and supported authentication when that work starts.
- Preserve existing reflection semantics and write-confirmation rules; assess any proposed changes explicitly rather than assuming migration preserves them.
- Deploy supporting application changes before publishing matching GPT/plugin configuration; verify the published configuration and live synthetic read/write/read-back journeys separately from repository checks.
- For changes to the existing GPT, retain 30 Actions, descriptions of at most 300 characters, and instructions of at most 8,000 characters; reassess limits separately for a new platform contract.

## Acceptance and release gate

| Scenario | Required result |
| --- | --- |
| Missing, invalid, expired, or revoked credentials; uninvited account | Protected operations fail without protected data or mutation; valid invited access still works. |
| Session renewal, logout, copied token, account removal | Behaviour matches the documented expiry/revocation design; access cannot outlive the promised boundary. |
| User A supplies user B's direct or nested identifiers | Reads, edits, deletes, exports, files, lists, and aggregates remain scoped; B's data and side effects remain unchanged. |
| Disabled beta features and operator endpoints | Direct requests and background paths enforce the restriction independently of the UI. |
| Export and complete deletion of synthetic user A | Export contains only A; access is revoked and applicable live data disappears while B remains intact. |
| Interrupted deletion and isolated backup restoration | Pending work is recoverable; deleted data cannot reappear in a reopened environment. |
| Simulated breach | Owners can contain, assess, document, make notification decisions, and recover within the required process. |
| Future AI access | Individual grants, withdrawal, data minimisation, write confirmation, and cross-user isolation work in the published integration. |

Maintain a coverage matrix connecting each enabled endpoint/store to a check and evidence. Record candidate commit, environment, synthetic fixtures, exact commands, exit codes, stage timings including cleanup, reviewer, findings, and disposition; mark exclusions explicitly.

Implementation validation must use the locked commands in the project guide and run sequentially. Authentication/authorisation, shared contracts, infrastructure or deployment changes require the complete release-artifact gate under the [release skill](../../.agents/skills/release-plan/SKILL.md). Mobile/desktop and keyboard checks apply to affected UI; Coach configuration changes also require `scripts/check.sh frontend check:coach` before publication.

Accept real participant health records only after the recruitment Go decision, approved scope and privacy review, implemented operational procedures, passed technical evidence, resolved blocking findings, and a dated owner release decision. Verify the source identity and readiness of the shared production deployment before onboarding. Use synthetic accounts for acceptance and keep the invitation list free of real participants until the owner records Go. A passed build, published policy, rented address, or completed documentation task alone is not evidence that this gate has passed.

## References

- [GDPR: Articles 5, 6, 9, 12–22, 25, 28, 32–35 and 37](https://eur-lex.europa.eu/legal-content/EN/TXT/?uri=CELEX%3A32016R0679)
- [AEPD: information duties](https://www.aepd.es/derechos-y-deberes/conoce-tus-derechos/derecho-de-informacion)
- [AEPD: personal-data breach notification](https://www.aepd.es/derechos-y-deberes/cumple-tus-deberes/medidas-de-cumplimiento/brechas-de-datos-personales-notificacion)
- [EDPB: practical guidance for small businesses](https://www.edpb.europa.eu/sme_en)
- [OpenAI: GPT migration](https://learn.chatgpt.com/docs/migrate-custom-gpts) and [plugin guidelines](https://developers.openai.com/plugins/plugin-guidelines)

Recheck external requirements during professional review and before public AI distribution; these references do not certify compliance.
