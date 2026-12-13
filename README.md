# Heoa-Flips

**OSRS Grand Exchange market intelligence for RuneLite.**

Heoa-Flips is being built as a local-first market research and flipping assistant. Its first goal is to help one player make better-informed Grand Exchange decisions using timestamp-aware market observations, historical patterns, risk controls, and transparent calculations.

> Heoa-Flips is an unofficial Old School RuneScape companion. It is not affiliated with or endorsed by Jagex or RuneLite.

## Product principles

- **Evidence over hype:** every recommendation should show its inputs, data age, assumptions, and confidence.
- **No pretend order book:** public price feeds are observations of completed trades, not a view of every live GE offer.
- **Risk before projected profit:** account for GE tax, buy limits, liquidity, stale prices, concentration, and downside.
- **Local-first:** keep player settings, research history, and paper-trading records on the user's machine by default.
- **Human-controlled trading:** Heoa-Flips provides analysis and alerts; the player makes and manages every in-game offer.
- **No paid dependency by default:** begin with reliable public data. Add paid services only when testing demonstrates a measurable improvement.

## Planned capabilities

1. Full tradeable-item universe and searchable item profiles.
2. Timestamp-aware price and volume ingestion with source health checks.
3. Historical charts and local observation storage.
4. Net-margin calculations including Grand Exchange tax and buy limits.
5. Market-dump and unusual-volume detection.
6. Recurring weekday/time-window analysis, including local-time patterns.
7. Recovery confirmation and downside-risk scoring.
8. Flip ranking based on expected net return, liquidity, capital efficiency, and risk.
9. Bankroll tiers, custom bankroll, GE-slot planning, and concentration limits.
10. Paper trading and prediction scorecards to measure whether the system is actually useful.

## Market data

The initial research phase will evaluate public OSRS market feeds, including:

- [OSRS Wiki Real-time Prices](https://prices.runescape.wiki/)
- [GrandExchange.com public API](https://grandexchange.com/developers)

These sources provide useful trade observations and historical data, but they do not expose the complete live Grand Exchange order book. A provider that republishes the same underlying feed is not an independent confirmation source. Heoa-Flips must preserve timestamps for each price side and clearly flag stale observations.

## RuneLite and game-integrity boundary

The RuneLite integration is intended to be a read-only research companion. It must not automate mouse or keyboard input, type prices into the game, submit/cancel offers, or otherwise perform in-game actions for the player. Network requests must be asynchronous and opt-in where required by RuneLite policy. Before public release, the implementation must be checked against the current RuneLite Plugin Hub rules and Jagex third-party client rules.

## Development status

Early development. No profit claims are made. Recommendations will be tested in paper-trading mode before being treated as actionable.

## License

License to be selected before public distribution. Third-party data and RuneLite remain subject to their own terms and policies.
