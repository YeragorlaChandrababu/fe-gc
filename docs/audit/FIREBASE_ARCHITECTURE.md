# Firebase Architecture Proposal

Status: proposal. This document does not claim that every Firebase product is configured.

## Current observed usage
- Firebase Authentication: email/password and Google sign-in.
- Cloud Firestore: match backup/sync, public match summaries, tournament standings snapshots, shared match summaries and listeners.
- Storage, Cloud Functions, Cloud Messaging, App Check and Crashlytics were not established as configured in inspected project files.

Retain the existing Firebase project/configuration. Do not duplicate Firebase initialization or replace working authentication without a migration plan.

## Product responsibility
| Product | Proposed use | Timing |
|---|---|---|
| Firebase Authentication | Identity/session | Existing |
| Cloud Firestore | Profiles, memberships, tournaments, teams, players, venues, matches and read models | Incremental |
| Cloud Functions 2nd gen | Privileged commands, role changes, scoring validation, projections and notification dispatch | Needed for trusted cloud scoring |
| Firebase Storage | Team/player/tournament/venue media | Media phase |
| Firebase Cloud Messaging | Match/tournament notifications | After subscriptions |
| Firebase App Check | Attest supported app instances and reduce abuse | Before public production |
| Crashlytics | Crash diagnostics | Before broad release |
| Analytics | Product usage after privacy review | Optional |
| Realtime Database | Not recommended initially; evaluate only if measured Firestore latency/cost requires it | Not now |

## Authentication/profile flow
1. Android authenticates with Firebase Auth.
2. Backend verifies ID token.
3. Profile is created/updated using allowlisted fields.
4. Role grants are made only by trusted administrative operations.
5. Client reads only profile/membership data required by its screens.

## Scoring flow
1. Scorer records delivery locally with unique idempotency key.
2. Room transaction stores pending event and provisional state.
3. Sync worker submits match ID, event, idempotency key and expected match version.
4. Backend validates identity, scoped scorer membership, match/innings state, cricket rules and version.
5. Backend atomically appends event and advances authoritative snapshot/version.
6. Spectators subscribe to compact public score projection.
7. Client reconciles pending event with server acknowledgement/rejection.

Backend must not trust client-supplied aggregate score, role, scorer UID or timestamp.

## Cost and reliability controls
- Spectators read compact snapshots, not full event history on every update.
- Paginate historical events/commentary.
- Avoid one push notification per ball to all spectators.
- Monitor reads/writes, function invocations, storage egress and FCM delivery.
- Load-test popular matches and estimate per-match cost.
- Use idempotency, monotonic match version, transactional acceptance, retry-safe workers and projection rebuild.
- Keep structured logs without unnecessary PII.

## Environments and secrets
Use separate development, staging and production Firebase projects where feasible. Android Firebase config contains project identifiers and is not an Admin credential, but should still be managed appropriately. Never embed service-account JSON, Admin SDK private keys or privileged API secrets in the APK. Store backend secrets in managed secret storage and restrict CI access.

## Rollout
1. Inspect live Firebase products, rules, indexes and usage.
2. Build Emulator Suite tests for current rules.
3. Implement backend in test mode with synthetic matches.
4. Migrate one test tournament.
5. Validate event replay and snapshot reconciliation.
6. Roll out by tournament cohort/feature flag.
7. Retain compatibility reads until old clients/data are migrated.
