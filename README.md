# Gully Cricket Pro

![Gully Cricket Pro logo](images/logo.png)

An offline-first Android cricket scorer built with Kotlin and Jetpack Compose.

## Requirements

- Android Studio (latest stable)
- Android SDK 35
- JDK 17 or newer (CI uses JDK 21)

## Run

Open the repository in Android Studio, allow Gradle sync to finish, and run the
`app` configuration on an emulator or device. From a terminal with Android SDK
35 installed, run:

```shell
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
```

## Current app functionality

- Create and resume offline matches with toss choices, overs, wicket limits,
  venue, ball type, and saved team/player selection.
- Score runs, wides, no-balls, byes, leg-byes, and dismissals ball by ball.
- Track batter/bowler figures, extras, run rate, free hits, maiden overs,
  strike changes, and over completion.
- Complete a first innings, set up the chase, and calculate the match result.
- Undo the latest delivery and follow-up selections.
- Create teams and player rosters, then group saved teams into tournaments.
- View tournament standings with points and net run rate, searchable match
  history with status/team/date filters, statistics, shareable summaries, and
  CSV/PDF scorecards.
- Optional Firebase email/password authentication and a Google sign-in flow;
  guest scoring remains available.
- Manually back up and restore match event logs in the signed-in user's
  Firestore space. Sync detects concurrent changes and reports conflicts
  instead of overwriting either copy.
- Use the navigation drawer to access match setup, team/tournament management,
  statistics, account settings, and the public scores browser.
- Matches and tournament tables are private by default. A signed-in owner can
  publish a match score or tournament table, update its public snapshot, or
  make it private again. Anyone can view published scores and standings; public
  snapshots change only when the owner republishes them.
- An owner can share a match score summary with individual Firebase users by
  their user ID and revoke access later. Public and shared snapshots contain
  score summaries rather than the private scoring event log.

Matches and scoring actions are stored in Room. The event log is the source of
truth: the displayed innings state is rebuilt by replaying the recorded actions.

## Architecture

The app is organized into domain, data, and presentation packages:

- `domain/scoring`: pure Kotlin rules and immutable innings state transitions.
- `domain/usecase` and `domain/repository`: app operations and repository
  contract.
- `data/local` and `data/repository`: Room schema and offline persistence.
- `ui`: Compose navigation, screens, and a StateFlow-backed ViewModel.
- `di`: Hilt database and repository bindings.

## Firebase setup

Create a Firebase project, register the Android app with package name
`com.fegc.gullycricket`, and download its `google-services.json`. For a local
build, place the file at `app/google-services.json`; it is git-ignored and must
not be committed. Enable Email/Password in Firebase Authentication. Google
sign-in additionally needs the Google provider, a web OAuth client, and the
signing certificate fingerprints registered in Firebase.

GitHub Actions builds include Firebase only when the repository has an Actions
secret named `FIREBASE_GOOGLE_SERVICES_JSON` containing the complete JSON file
contents. Add it under **Settings → Secrets and variables → Actions**, then
rerun the Android workflow. The workflow logs whether Firebase was included;
the artifact is named `gully-cricket-debug-apk-firebase` when configured or
`gully-cricket-debug-apk-offline` otherwise. Without the secret it still builds
an offline-only APK and displays a warning.
An installed APK that reports Firebase unavailable was built without that
configuration; download the `-firebase` artifact after adding the secret.

All users install the same app configuration and connect to the same Firebase
project; each person creates their own account, which gives them a separate user
ID. The Android JSON is client configuration, not a Firebase service-account
key. Never put a service-account key in the app or the Actions secret. For
Google sign-in, ensure the certificate used to sign the distributed APK is
registered; CI's debug signing key is not a suitable stable release key.

An Actions APK can be sideloaded for testing. For wider distribution, sign a
release build with a stable release keystore, register that certificate with
Firebase, and distribute through a trusted channel such as Google Play or a
managed internal track.

Create a Cloud Firestore database in Firebase Console, then publish the
account-scoped, public-content, and match-sharing rules in `firestore.rules`:

```shell
firebase deploy --only firestore:rules --project <your-firebase-project-id>
```

Private match backups are stored under `users/{uid}/matches/{matchId}`.
Published scores and tournament tables are stored under `publicMatches` and
`publicTournaments`; public reads are allowed, while only the publishing account
can update or remove its content. Shared match summaries are stored under
`sharedMatches/{recipientUid}/matches/{matchId}` and the owner-controlled access
list is under `matchShares/{matchId}`. The recipient's Firebase user ID is shown
on their Account screen. This first sync version transfers private match backups
only; teams, players, and tournament definitions remain local. Public
tournament tables are snapshots and must be republished to reflect later match
results. If both private local and cloud match versions change since a device's
last sync, the app reports a conflict without replacing either copy.

## Remaining work

The app is an evolving MVP, not yet a production release. Remaining scope
includes native Excel workbook export, expanded player awards and fielding
statistics, custom gully rules, abandoned/cancelled/super-over match flows,
team/player/tournament cloud sync, and broader UI/integration tests. Add
explicit Room migrations and schema snapshots before releasing database
upgrades.

Cloud sync should preserve the event log as the source of truth, identify
events with stable UUIDs plus match/device IDs, and resolve concurrent edits
at the event level rather than overwriting score totals.

## Premium Product Experience Prompt

### Advanced UI/UX Requirements

Design the application as a modern sports application with polished animations
and a premium user experience. Follow Material 3 Expressive Design, Dynamic
Colors, dark mode, AMOLED dark theme, tablet support, landscape support, and
foldable-device support.

#### Design Inspiration

Combine the best features from Cricbuzz, CricHeroes, Dream11, the IPL Official
App, ESPN Cricinfo, and Google Material Design. Do not create plain CRUD
screens. Every screen should feel like a modern sports app.

#### Home Dashboard

Create a visually rich dashboard with:

- **Ongoing match cards:** team logos, current score, overs, run rate, required
  run rate, and recent balls (for example: `● 1 4 W 2 6 1`).
- **Upcoming matches:** match time, venue, and teams.
- **Recent matches:** result, Player of the Match (MOM), and score summary.
- **Statistics snapshot:** most runs, most wickets, highest score, and best
  bowler.

#### Live Match Experience

Make live scoring comparable to professional scoring apps. The interactive
scoreboard should display the batting team, score, overs, CRR, target, and runs
needed from balls remaining; for example:

```text
Warriors
72/3
8.4 Overs

CRR 8.31
Target 96

Need 24 from 8 balls
```

Use animated score updates, smooth transitions, and score-flash effects.

##### Wagon Wheel

Generate batting-shot visualizations. Store ball coordinates and display runs
by region and boundary locations.

##### Pitch Map

Visualize yorkers, full-length, good-length, and short balls, and track bowler
accuracy.

##### Ball Timeline

Provide a scrollable timeline (for example: `1 4 W 6 WD 0 2`) with color coding:
4 = blue, 6 = green, wickets = red, and extras = orange.

##### Partnership Tracker

Display the current partnership's runs and balls, plus each batter's
contribution; for example, 45 runs from 22 balls, with Player A on 21 and Player
B on 24.

#### Advanced Match Analytics

- **Win probability engine:** estimate each team's win probability using
  wickets remaining, required run rate, and overs left.
- **Match momentum graph:** visualize run-rate progression, wickets, and
  turning points.
- **Worm graph:** compare over-wise scoring.
- **Manhattan chart:** display runs per over.
- **Predicted final score:** account for current run rate and recent momentum.

#### Advanced Player Insights

Give each player a profile dashboard with career runs, wickets, strike rate,
and economy. Generate performance trends for the last 5, 10, and 20 matches.
Add achievement badges for Power Hitter, Yorker King, Match Winner, Finisher,
Consistent Performer, and MVP.

#### AI-Powered Insights

Generate useful statistical observations, such as:

- Rahul performs better while chasing (average strike rate: 158).
- Arjun struggles against pace bowling.
- Team Warriors score fastest in the powerplay.

#### Tournament Enhancements

Create a tournament dashboard with a leaderboard, points table, Orange Cap,
Purple Cap, and MVP leaderboard. Support quarter-finals, semi-finals, and
finals. Generate fixtures automatically for league, round-robin, and knockout
formats.

#### Offline-First Architecture

Use Room, a background sync queue, and local event storage. Support match
recovery after a crash, offline score updates, and future cloud synchronization.

#### Real-Time Features (Future Ready)

Keep the architecture ready for Firebase, Supabase, or WebSocket integrations,
including live spectators, real-time score sharing, multi-device scoring, and
match invitations.

#### Media Features

Support match-photo capture and upload, highlight saving for wickets, sixes,
and match-winning moments, and player profile photos.

#### Sharing Features

Create visually appealing share cards:

- **Match victory card:** winner and result (for example, “Warriors Won by 5
  Wickets”), team logos, match summary, and MOM.
- **Player performance card:** player name, runs, balls, fours, and sixes (for
  example, Rahul, 67 (31), 5x4, 4x6), formatted for social sharing.

#### Push Notification System

Keep the design ready for toss reminders, match-start reminders, innings
breaks, match completion, and tournament updates.

#### Security Requirements

Implement input validation, SQL-injection protection, crash-reporting hooks,
secure local storage, robust error handling, and an appropriate logging
abstraction.

#### Advanced Engineering Requirements

Use MVVM, Clean Architecture, MVI for complex screens, the repository pattern,
use cases, Hilt dependency injection, Room, Coroutines, Flow, StateFlow,
Navigation Compose, WorkManager, and DataStore.

#### Developer Deliverables

Provide:

1. UML diagrams.
2. An entity-relationship diagram.
3. Database schema documentation.
4. An architecture diagram.
5. An API-ready repository layer.
6. A Firebase integration plan.
7. A feature modularization strategy.
8. CI/CD setup.
9. A Git branching strategy.
10. A testing strategy.
11. A performance optimization plan.
12. An app-store publishing checklist.
13. A scalability roadmap for 100K+ users.
14. Event-sourcing-based scoring.
15. A comprehensive cricket rules engine with edge-case handling.

#### Critical Scoring Requirements

The scoring engine must correctly handle every supported cricket scenario,
including:

- Free hits.
- Mankad and run-outs at the non-striker's end.
- Obstructing the field and hit-the-ball-twice dismissals.
- Timed out.
- Super overs.
- Penalty runs.
- Concussion substitutes.
- Future Impact Player rule support.
- DLS-ready architecture.
- Abandoned matches.
- Retired hurt and retired out.
- Last-man batting.
- Custom gully-cricket rules.
- Unlimited undo/redo.
- Match resume after app restart.

Build toward a production-grade, scalable, testable, modular, and maintainable
commercial cricket-scoring platform. Treat advanced and future-facing features
as roadmap requirements; do not imply they are implemented until delivered and
verified.
