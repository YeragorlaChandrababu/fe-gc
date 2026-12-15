# Existing Features Inventory

Repository: YeragorlaChandrababu/fe-gc  
Audited ref: main  
Audited commit: a07358fe91e38dd6b9a11fda6a8a0f7646663d0d

“Present” means an implementation exists; it does not mean production readiness or exhaustive correctness has been demonstrated.

## Existing capabilities

### Match creation and offline scoring
- Create and resume local cricket matches.
- Configure teams/players, toss, overs, wicket limits, venue and ball type.
- Record batting runs and common extras including wides, no-balls, byes and leg-byes.
- Record dismissals and track batting/bowling figures.
- Calculate innings totals, run rate and chase/result information.
- Complete an innings and start a chase.
- Undo the latest scoring action.
- Persist match data locally with Room.

### Teams, players and tournaments
- Create/manage local teams and player rosters.
- Group teams into tournaments.
- Calculate tournament standings and net run rate from available match information.
- Browse match history and statistics.

### Export and sharing
- Export scorecards to CSV and PDF.
- Firebase email/password and Google sign-in.
- Manually back up/synchronize match data with Firestore.
- Publish match summaries and tournament standings.
- Share match summaries with individual Firebase users.
- Listen for public/shared score updates using Firestore listeners.

## Maturity assessment
| Capability | Assessment |
|---|---|
| Offline match creation/scoring | Existing; broader rule verification needed |
| Room persistence | Existing; migration strategy needs strengthening |
| Undo | Latest-action undo exists; full correction/audit workflow incomplete |
| Team/player management | Basic/local; cloud lifecycle and permissions incomplete |
| Tournament standings | Basic functionality; full tournament lifecycle incomplete |
| Firebase authentication | Existing; profile lifecycle and authorization incomplete |
| Firestore sharing/public snapshots | Existing; not a trusted scoring backend |
| Real-time spectator updates | Listener-based sharing exists; concurrency/security need work |
| Media upload | Not established in inspected Firebase configuration |
| Eight-role authorization | Not implemented as requested |
| Format-aware fixture generation | Not established as complete |
| Push notifications | Not established |
| Complete venue management | Not established |
| Global search/pagination | Not established |
| Production monitoring/release | Incomplete in inspected configuration |

## Future capabilities not yet established
- Scoped roles for Super Admin, Organizer, Tournament Admin, Team Manager, Scorer, Umpire, Player and Spectator.
- Full profile editing, account status and secure deletion workflow.
- Registration approvals, group/knockout formats, byes and schedule generation.
- Cloud-backed teams, squad eligibility and memberships.
- Player career statistics, rankings and awards derived from verified matches.
- Match officials, playing XI, substitutes and full lifecycle.
- Complete delivery event ledger, corrections, audit and concurrent scorer control.
- Trusted backend scoring and public score projections.
- Venue catalogue, maps and media.
- Secure uploads, thumbnails and caching.
- Configurable points/tie-breakers and analytics.
- Subscription-based event notifications.
- Global search with filters and cursor pagination.
- Expanded automated tests, crash monitoring and release automation.

## Compatibility requirement
Do not remove or silently reinterpret existing local matches, team/player records, tournaments, exports or shared cloud documents. Schema changes require migration tests and compatibility plans.
