# Technical Debt Register

Repository: YeragorlaChandrababu/fe-gc  
Audited ref: main  
Audited commit: a07358fe91e38dd6b9a11fda6a8a0f7646663d0d

Severity: P0 blocks safe production use; P1 address before feature expansion; P2 important quality/scalability.

| ID | Severity | Finding / risk | Recommended action |
|---|---|---|---|
| SEC-01 | P0 | No complete eight-role authorization system | Define scoped roles; enforce backend and rules |
| SEC-02 | P0 | Client-writable backup/publication is not trusted scoring authority | Route authoritative mutations through backend |
| SEC-03 | P0 | Owner-oriented rules do not cover tournament/team scopes | Least-privilege rules and emulator tests |
| SCORE-01 | P0 | Dismissal/extras combinations not comprehensively validated | Formal delivery validator and rule test matrix |
| SCORE-02 | P1 | Undo is not immutable correction/audit workflow | Event sequence and compensating events |
| SYNC-01 | P1 | Manual/foreground sync insufficient for durable retry | Outbox and WorkManager |
| SYNC-02 | P1 | Duplicate and concurrent scoring need trusted checks | Idempotency and optimistic concurrency |
| DATA-01 | P1 | Room version 1 needs migration discipline | Export schema and migration tests |
| DATA-02 | P1 | Cloud model focuses on backups/summaries | Versioned canonical cloud model/read projections |
| DOMAIN-01 | P1 | Match lifecycle limited vs full tournament requirements | Explicit state machine with compatibility |
| FEATURE-01 | P1 | Team/player/tournament functionality basic/local | Cloud repositories and scoped permissions |
| FEATURE-02 | P2 | Venue, officials, registrations, awards/media incomplete | Add after domain/security foundations |
| TEST-01 | P1 | Test coverage concentrated in domain/model areas | Repository, migration, ViewModel, rules and UI tests |
| OBS-01 | P2 | Crash/error observability limited | Crashlytics and structured diagnostics |
| RELEASE-01 | P2 | Production release/signing pipeline not established | Secure CI signing and release checklist |
| SEARCH-01 | P2 | Global search/pagination not established | Indexed query endpoints and cursor pagination |
| UX-01 | P2 | Cross-screen state consistency needs review | Standard loading/empty/error/offline states |

## Risk controls
- Never deploy permissive Firestore rules as a workaround.
- Never ship service-account/Admin credentials in the APK.
- Never accept a client-computed total as proof of a valid delivery.
- Never change Room schemas without migration tests.
- Never remove legacy cloud fields until old clients/data are accounted for.
- Do not add Firebase products without a requirement and operational owner.

## Closure criteria
Debt is closed only when implementation, automated tests, relevant security review, documentation and CI evidence exist. A UI-only workaround does not close backend/security debt.
