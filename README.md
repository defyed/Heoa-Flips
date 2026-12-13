# Steezy Flips

**OSRS Grand Exchange market intelligence for RuneLite.**

Steezy Flips is a local-first market research and flipping assistant. Its first goal is to help players make better-informed Grand Exchange decisions using timestamp-aware market observations, historical patterns, risk controls, and transparent calculations.

Steezy Flips is an unofficial Old School RuneScape companion. It is not affiliated with or endorsed by Jagex or RuneLite.

## Current development status

**Milestone 1 — market-data foundation:**
- RuneLite sidebar shell.
- Public OSRS Wiki API v2 item mapping and latest-price retrieval.
- Separate timestamps for instant-buy and instant-sell observations.
- Independent freshness checks; missing, future, and older-than-three-minute observations are not marked fresh.
- Market data requests are opt-in and disabled by default.
- 60-second refresh cadence; no per-item request loops.
- Basic Grand Exchange tax-aware net-profit calculation with unit tests.

**Milestone 2 — local market and offer intelligence (in progress):**
- Listener for RuneLite Grand Exchange offer-change events; offer-state monitoring remains read-only.
- Captures positive fill deltas for the user's own offers, including partial fills.
- Seeds existing offers at startup to avoid counting old filled quantities as new trades.
- Shows a bounded, session-only fill journal in the sidebar.
- Sidebar market scanner is now placed first, ranking items with two fresh price sides by indicative estimated net GP per item.
- Scanner rows show low/high reference prices, data age, estimated net per item, and the published four-hour buy limit when available.
- Buy/sell reference-price buttons copy a value to the clipboard for manual use.
- Optional GE quick-entry: after the player explicitly selects a fresh recommendation and opens the matching GE offer, the configured key fills the relevant quantity or price prompt. The player must review and confirm the offer; the plugin never clicks Buy/Sell, submits, cancels, or reprices an offer automatically.
- Experimental GE item-search shortcut: while a fresh recommendation is active, the plugin attempts to seed the GE search result list with that item ID. This UI behavior still requires in-game verification.
- Scanner search looks through the loaded item catalogue by name or exact item ID, including items that are not currently ranked as opportunities.
- Catalogue results show item ID, membership status, buy limit, and only price sides that pass the freshness check; a flip estimate appears only when both sides are fresh.
- Catalogue search shows up to 30 matching items at a time.
- Each catalogue result can request the OSRS Wiki v2 historical time series and display a local price-and-volume chart for the selected lookback. Historical points are fetched on demand, not polled every minute.
- The market client retrieves market-wide five-minute and hourly aggregate feeds in bulk; it does not loop through items with individual price requests. At startup, the plugin sequentially seeds up to 30 of the strongest current candidates from the item's 7-day and 24-hour time series, avoiding a burst of parallel item requests.
- Timeframe strategy uses separate rolling evidence windows: 5m compares consecutive five-minute buckets; 30m compares six-bucket windows; 2h, 8h, and 24h compare hourly windows. Long-horizon signals remain unavailable until enough distinct buckets have accumulated (up to 48 hourly buckets for a 24h comparison). Repeated observations of the same bucket are ignored.
- Horizon trend scoring combines completed-trade average prices and observed buy/sell volumes. Low, Medium, and High risk apply different filters to those selected-horizon signals. These are evidence-based heuristics, not a machine-learning predictor or guaranteed direction forecast.
- Active GE offers are reviewed from the RuneLite client on game ticks, with the display refreshed about once per second. Reviews compare the player's offer price with fresh completed-trade references and warn about stale data, unusually high/low prices, and sell pressure. They never change an offer.
- Recommendation cards size a suggested quantity from detected inventory coins, the most recently observed bank coins (when the bank has been opened), free GE slots, the selected risk setting, and the item's four-hour buy limit. They show total estimated profit and buy cost for that quantity. Buy-limit history is saved locally per character; observed completed purchases and remaining quantities on active buy offers reduce the current allowance. On first use, prior purchases are unknown, so the card labels its quantity cap provisional until a four-hour safety warmup completes.
- Inventory and equipped items are tracked locally; bank contents are added when RuneLite reports the bank container. The panel estimates potential liquidation value after GE tax only when the sell-side reference is fresh. A bank snapshot is labelled with its age.
- The realized/unrealized FIFO ledger and buy-limit history are stored locally per RuneLite character. The recent-fill journal and rolling market-trend cache are session-local; the strongest current candidates are re-seeded from public history after restart, while other items rebuild from live buckets. No account identifier or offer history is uploaded.

This is an early development build. The user has previously loaded earlier test bundles inside a RuneLite game session; this newer strategy build still requires in-game verification. The repository includes a local development launcher and Windows batch file; the test bundle launches the official RuneLite client separately with a dedicated `heoa-test` profile. It is not a Jagex Launcher or Plugin Hub installation. Do not treat it as a finished or profitable trading system.

## Product principles

- Evidence over hype: show inputs, data age, assumptions, and confidence.
- No pretend order book: public price feeds are completed-trade observations, not every live GE offer.
- Risk before projected profit: account for tax, buy limits, liquidity, stale observations, concentration, and downside.
- Local-first: keep player settings and research history on the user's machine by default.
- Human-controlled trading: the player manually makes and manages every in-game offer. Scanner estimates are not guaranteed fills or profit.
- No paid dependency by default: add paid services only after tests show a measurable data-quality improvement.

## Planned capabilities

1. Local persistence for rolling market history so timeframe signals survive restarts.
2. More complete position reconciliation across inventory, equipment, bank, and GE offers.
3. Liquidity-aware fill-time ranges, price slippage warnings, and cross-slot concentration controls.
4. Paper trading and prediction scorecards before treating strategy rankings as actionable.

## Market data

The initial primary source is the OSRS Wiki Real-time Prices API, using API v2 at:

https://prices.runescape.wiki/api/v2/osrs

Current endpoints used:
- /mapping — item metadata and buy limits.
- /latest — latest observed instant-buy and instant-sell prices with separate timestamps.
- /5m — market-wide five-minute average prices and observed buy/sell trade volumes.
- /timeseries — on-demand historical item data.

Current ingestion also uses:
- /1h — market-wide hourly average prices and observed trade volumes for longer-horizon trend analysis.

The GrandExchange.com API is useful for research and historical comparison, but its published price-source description says it reads the Wiki API. It must not be counted as an independent confirmation source without evidence of independent underlying data.

## RuneLite and game-integrity boundary

The RuneLite integration is a human-controlled research companion. Offer monitoring is read-only. An optional, explicitly user-triggered keybind can fill a numeric value into the currently open matching GE prompt after the player selects a recommendation; it does not click buttons, submit offers, cancel offers, or otherwise make trade decisions. The player reviews and confirms every offer. Clipboard copy remains available as a manual alternative. Third-party network access is opt-in and disabled by default. Network requests must be asynchronous and must not block the client thread.

## Development and verification

Build requirements follow the official RuneLite example-plugin structure and Java 11 compatibility. The CI runner uses Java 17 to run modern Gradle, while javac emits Java 11-compatible bytecode. Successful builds run the tests and package a local RuneLite development bundle as a downloadable GitHub Actions artifact. On Windows, extract the artifact and run `Run-Steezy-Flips-Test.bat`; a 64-bit Java JDK 11 or newer must be installed. This opens a separate official RuneLite development client and does not alter the Jagex Launcher installation. The first in-game session is still required to verify plugin loading, market requests, and UI behavior. Before public release, the implementation must be checked against current RuneLite Plugin Hub rules and Jagex third-party client guidelines.

No profit claims are made. Recommendations must be evaluated in paper-trading mode against actual outcomes before being treated as actionable.

## License

BSD 2-Clause. Third-party data and RuneLite remain subject to their own terms and policies.
