# Gully Cricket Pro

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

Place the Firebase Android configuration at `app/google-services.json`; it is
git-ignored and must not be committed. Enable Email/Password in Firebase
Authentication. Google sign-in also requires enabling the Google provider,
registering the app's signing certificate fingerprints, and downloading a
configuration containing the web OAuth client ID.
In GitHub Actions, add the complete JSON file contents as the
`FIREBASE_GOOGLE_SERVICES_JSON` Actions secret if CI-built APKs should initialize
Firebase; without it, CI still builds the offline app but Firebase sign-in and
sync are unavailable in that APK.

Create a Cloud Firestore database in Firebase Console, then publish the
account-scoped rules in `firestore.rules`:

```shell
firebase deploy --only firestore:rules --project <your-firebase-project-id>
```

Match backups are stored under `users/{uid}/matches/{matchId}`. This first
sync version transfers match scoring data only; teams, players, and tournament
definitions remain local. If both the local and cloud versions change since a
device's last sync, the app reports a conflict without replacing either copy.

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
