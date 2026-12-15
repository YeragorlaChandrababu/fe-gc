# Current Architecture Audit

Repository: YeragorlaChandrababu/fe-gc  
Audited ref: main  
Audited commit: a07358fe91e38dd6b9a11fda6a8a0f7646663d0d  
Scope: static repository inspection; no application code changed.

## Executive summary
The existing application is Kotlin-based and uses Jetpack Compose, Material 3, MVVM, Hilt, Coroutines/Flow, Room, Firebase Authentication and Cloud Firestore. This is a reasonable foundation. The priority is incremental strengthening, not a rewrite.

## Observed stack
| Concern | Implementation |
|---|---|
| Language | Kotlin |
| UI | Jetpack Compose, Material 3 |
| Presentation | ViewModels, StateFlow |
| Navigation | Navigation Compose |
| DI | Hilt |
| Async | Coroutines, Flow |
| Local persistence | Room |
| Identity | Firebase Authentication |
| Cloud data | Cloud Firestore |
| CI | GitHub Actions Android build/test |

## Current logical architecture
Compose UI -> ViewModels/StateFlow -> domain use cases and repository contracts -> repository implementations -> Room and Firebase.

The domain scoring implementation is separated from Compose UI. Preserve this boundary.

## Strengths
- Existing offline match workflow and Room persistence.
- Scoring logic separated from UI.
- Repository/use-case seams for tests.
- Hilt and Coroutines/Flow already present.
- Existing authentication and Firestore sharing workflows.
- CI build/test workflow exists.

## Gaps
- No documented authoritative owner for accepted match state.
- Scoring events, derived state and spectator snapshots need separation.
- Sync needs explicit pending/accepted/rejected/conflict states.
- Durable background synchronization is not established.
- Room schema evolution needs explicit migration discipline.
- Feature boundaries, typed errors and observability need strengthening.

## Recommended target package layout
Keep the current single Android module initially. Organize packages by feature and layer:

    com.fegc.gullycricket/
      core/ common, error, security, design
      data/ local, remote, repository, sync
      domain/ model, repository, usecase, scoring
      feature/ auth, dashboard, tournaments, teams, players,
               venues, matches, live_scoring, statistics, profile
      navigation/
      di/

Do not split Gradle modules until dependency direction, build time and ownership justify it. Domain code should not depend on Android or Firebase APIs.

## Data ownership
- Room: local/offline working state, pending commands and cached read models.
- Trusted backend: authorization-sensitive validation, authoritative cloud event acceptance and role administration.
- Firestore: cloud records and real-time read models where suitable.
- Firebase Storage: media binaries; Firestore stores metadata and object paths/URLs.

A spectator snapshot must never become the authoritative score record.

## Validation limits
This is a static source/configuration audit. The latest inspected GitHub Actions run (#15, commit a07358f) completed its Build and test job successfully, including debug APK artifact upload. This does not establish emulator behavior, Firebase production configuration, rules correctness or exhaustive cricket-rule correctness. No local emulator or live Firebase integration test was run.

## Safe sequence
1. Freeze baseline tests and representative Room backup/export.
2. Add documentation and architecture decisions.
3. Add missing scoring tests before behavior changes.
4. Introduce schema migrations and explicit sync state.
5. Introduce backend authorization and event validation.
6. Migrate features incrementally with compatibility adapters.
