# Cricket standards audit

Scope: two-innings limited-overs local cricket, six valid deliveries per over. MCC Laws (2026 edition effective 1 October 2026) and ICC limited-overs playing conditions are references, not a claim of certification. Local tournament variations remain possible.

References:
- https://lawsofcricket.lords.org/laws-of-cricket
- https://www.icc-cricket.com/about/cricket/rules-and-regulations/playing-conditions
- https://www.icc-cricket.com/news/mens-t20i-match-clause-21-no-ball
- https://www.icc-cricket.com/news/mens-odi-match-clause-16-the-result

## This batch
- Batting balls faced count no-balls but exclude wides; legal-ball counts and bowling economy are unchanged.
- A wicket on a wide or no-ball can be recorded in the same delivery. Supported wide dismissals include stumped and hit wicket; run out is supported on free hits and no-balls. Retain extras in delivery labels.
- Striker-only dismissal validation applies to new actions, not replay of older scorebooks. Existing historical scoring events are not deleted or rewritten.
- League wins and NRR use the recorded match's team IDs and historical names, rather than a potentially renamed team profile; duplicate match IDs do not inflate standings.
- All-out NRR already uses full allocated overs; successful chases use actual balls faced.

## Next work, in priority order
1. Persist playing XI and stable player IDs, batting order, fielders and wicketkeeper. Names alone cannot reliably identify players across teams.
2. Version scoring rules per match: standard T20/ODI and custom local rules; enforce bowler quotas, consecutive-over policy, optional free hit. Do not retroactively reject legacy action histories.
3. Model umpire-directed events separate from delivered balls: retirement, timed out, pre-delivery run out, dead ball, penalties. Record boundary vs completed runs and crossing/end for run outs, hit ball twice, obstructing field, no-ball plus bye/leg-bye. The current compound wicket UI supports zero completed runs only.
4. Explicit match status for abandoned/no result, walkover and conceded games, tie-break/super-over and revised target support. No-result points and tournament-specific ranking rules must be configured; do not present a homemade DLS formula as official.
5. Add fielder-assisted dismissal descriptions, extras reconciliation, fall of wickets and over-level scorebook checks; player career statistics with dismissal-based averages, milestones and per-format filters.
6. League fixture state from linked match, immutable finalized result with audited corrections, cross-device conflict recovery. Scorecard and report parity tests.

No new paid services or DB migration in this batch. Existing public projections refresh when republished. Full Android, multi-device and rule-emulator verification remain necessary.
