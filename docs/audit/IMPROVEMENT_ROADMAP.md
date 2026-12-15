# Improvement Roadmap

Repository: YeragorlaChandrababu/fe-gc  
Strategy: incremental modernization while preserving offline workflows.

## Principles
1. Inspect and establish a reproducible baseline.
2. Preserve Room data, exports, authentication and cloud sharing.
3. Keep business rules in pure/testable domain code.
4. Treat server as authority for privileged operations and public match state.
5. Introduce services only when required.
6. Ship small PRs with migration notes and CI evidence.

## Phase 1 — Audit and baseline
- Commit audit documentation.
- Inventory all Room entities/DAOs and export schema.
- Inventory deployed Firestore paths and rules.
- Capture baseline tests/build and representative backup fixtures.
- Record unresolved assumptions.
Exit: documentation committed; runtime unchanged; inventory complete.

## Phase 2 — Architecture and persistence
- Define feature boundaries and dependency direction.
- Add typed errors and consistent ViewModel state.
- Add Room schema export and explicit migrations.
- Introduce sync-state contracts and durable local outbox.
- Add WorkManager for durable retryable work.
Exit: migration tests pass; existing workflows/exports remain compatible.

## Phase 3 — Identity and authorization
- Extend profile records with allowlisted fields.
- Define global, tournament, team and match role scopes.
- Prevent self-assigned roles.
- Add trusted operations for membership/role changes.
- Enforce least-privilege rules; add Emulator Suite tests.
- Add profile, logout and deletion flows with reauthentication/retention policy.
Exit: authorization matrix passes allowed and denied cases.

## Phase 4 — Core management
- Cloud-backed tournament, team, player and venue repositories.
- Registration and approval.
- Team membership and squad eligibility.
- Player profile/media metadata.
- Officials, playing XI and substitutes.
- Cursor-paginated lists and robust UI states.
Exit: authorized CRUD and offline conflict behavior tested.

## Phase 5 — Fixture and tournament engine
- Explicit formats and configurable rules.
- Round robin, groups, odd-team byes and knockout progression.
- Deterministic fixture generation.
- Points policy, NRR exclusions, abandoned/tied match handling and tie-breakers.
- Validate duplicate pairings, missing teams and bracket consistency.
Exit: property/unit tests cover odd/even counts and formats.

## Phase 6 — Scoring engine
- Specify delivery semantics as pure domain rules.
- Validate extras, legal balls, dismissals, strike changes and over completion.
- Model innings, target, chase, tie, super over and match transitions.
- Replace destructive undo with auditable correction/reversal events.
Exit: deterministic replay and cricket-rule matrix pass.

## Phase 7 — Trusted real-time scoring
- Backend command with role checks, idempotency and expected-version check.
- Atomically append event and update version/snapshot.
- Publish compact spectator projections.
- Reconnect/resume and local pending-event reconciliation.
- Protect concurrent scorers.
- Add throttled event notifications.
Exit: emulator/integration tests reject unauthorized, duplicate and stale writes.

## Phase 8 — Statistics
- Derive stats from accepted completed match events.
- Define abandoned, forfeited, super-over and correction behavior.
- Rebuild projections from canonical event history.
Exit: independent fixtures match published statistics.

## Phase 9 — UI/UX and discovery
- Design system, typography, spacing, themes.
- Dashboard, discovery, details, scorer UI and live match center.
- Image placeholders, caching and upload progress.
- Search filters, sorting and cursor pagination.
- Accessibility and offline state review.
Exit: Compose tests and device review pass.

## Phase 10 — Quality and production
- Unit, repository, ViewModel, migration, rules, emulator and UI tests.
- Crash monitoring and privacy-reviewed analytics.
- App Check, release signing, rollback plan.
- Security review, load/cost tests, backup/restore drill and runbook.
Exit: release checklist signed off; no unresolved P0 debt.

## Delivery slices
A: docs/schema inventory; B: scoring tests; C: migrations/outbox; D: role backend/rules; E: cloud management; F: trusted live scoring; G: UX/media/notifications/release. Each slice should be a separate reviewable PR.
