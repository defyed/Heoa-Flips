# Heoa-Flips

**OSRS Grand Exchange market intelligence for RuneLite.**

Heoa-Flips is a local-first market research and flipping assistant. Its first goal is to help players make better-informed Grand Exchange decisions using timestamp-aware market observations, historical patterns, risk controls, and transparent calculations.

Heoa-Flips is an unofficial Old School RuneScape companion. It is not affiliated with or endorsed by Jagex or RuneLite.

## Current development status

**Milestone 1 — market-data foundation:**
- RuneLite sidebar shell.
- Public OSRS Wiki API v2 item mapping and latest-price retrieval.
- Separate timestamps for instant-buy and instant-sell observations.
- Independent freshness checks; missing, future, and older-than-three-minute observations are not marked fresh.
- Market data requests are opt-in and disabled by default.
- 60-second refresh cadence; no per-item request loops.
- Basic Grand Exchange tax-aware net-profit calculation with unit tests.

**Milestone 2 — local fill observation (in progress):**
- Read-only listener for RuneLite Grand Exchange offer-change events.
- Captures positive fill deltas for the user's own offers, including partial fills.
- Seeds existing offers at startup to avoid counting old filled quantities as new trades.
- Shows a bounded, session-only fill journal in the sidebar.
- Sidebar market scanner is now placed first, ranking items with two fresh price sides by indicative estimated net GP per item.
- Scanner rows show low/high reference prices, data age, estimated net per item, and the published four-hour buy limit when available.
- Buy/sell reference-price buttons copy a value to the clipboard for the player to paste manually; they do not interact with the game.
- Scanner search looks through the loaded item catalogue by name or exact item ID, including items that are not currently ranked as opportunities.
- Catalogue results show item ID, membership status, buy limit, and only price sides that pass the freshness check; a flip estimate appears only when both sides are fresh.
- Catalogue search shows up to 30 matching items at a time.
- Each catalogue result can request the OSRS Wiki v2 seven-day time series and display timestamped average high/low prices plus traded volumes. Historical points are fetched on demand, not polled every minute.
- No account identifier or offer history is uploaded; fill records are currently kept in memory and cleared when the plugin stops.

This is an early development build. It has not yet been tested inside the user's RuneLite/Jagex Launcher setup. Do not treat it as a finished or profitable trading system.

## Product principles

- Evidence over hype: show inputs, data age, assumptions, and confidence.
- No pretend order book: public price feeds are completed-trade observations, not every live GE offer.
- Risk before projected profit: account for tax, buy limits, liquidity, stale observations, concentration, and downside.
- Local-first: keep player settings and research history on the user's machine by default.
- Human-controlled trading: the player manually makes and manages every in-game offer. Scanner estimates are not guaranteed fills or profit.
- No paid dependency by default: add paid services only after tests show a measurable data-quality improvement.

## Planned capabilities

1. Historical item detail and price/volume charts.
2. Timestamp-aware price and volume ingestion with source health checks.
3. Local historical observation store and charts.
4. Net-margin calculations including GE tax and buy limits.
5. Dump and unusual-volume detection.
6. Recurring weekday/time-window analysis using local time.
7. Recovery confirmation and downside-risk scoring.
8. Flip ranking based on expected net return, liquidity, capital efficiency, and risk.
9. Bankroll tiers, custom bankroll, GE-slot planning, and concentration limits.
10. Paper trading and prediction scorecards.

## Market data

The initial primary source is the OSRS Wiki Real-time Prices API, using API v2 at:

https://prices.runescape.wiki/api/v2/osrs

Current endpoints used:
- /mapping — item metadata and buy limits.
- /latest — latest observed instant-buy and instant-sell prices with separate timestamps.

Planned ingestion:
- /5m and /1h — aggregate price and volume observations.
- /timeseries — historical item data for model research.

The GrandExchange.com API is useful for research and historical comparison, but its published price-source description says it reads the Wiki API. It must not be counted as an independent confirmation source without evidence of independent underlying data.

## RuneLite and game-integrity boundary

The RuneLite integration is a read-only research companion. It must not automate mouse or keyboard input, type prices into the game, submit or cancel offers, or otherwise perform in-game actions for the player. Clipboard copy is a convenience only; the player manually pastes and reviews each value. Third-party network access is opt-in and disabled by default. Network requests must be asynchronous and must not block the client thread.

## Development and verification

Build requirements follow the official RuneLite example-plugin structure and Java 11 compatibility. The CI runner uses Java 17 to run modern Gradle, while javac emits Java 11-compatible bytecode. Before public release, the implementation must be checked against current RuneLite Plugin Hub rules and Jagex third-party client guidelines.

No profit claims are made. Recommendations must be evaluated in paper-trading mode against actual outcomes before being treated as actionable.

## License

BSD 2-Clause. Third-party data and RuneLite remain subject to their own terms and policies.
