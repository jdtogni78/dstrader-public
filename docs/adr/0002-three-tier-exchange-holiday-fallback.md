# 0002 — Three-tier exchange-holiday fallback (API → file → generated NYSE)

- **Status:** Accepted
- **Date:** 2026-05-29 (back-filled — code in force since the holiday-sync
  initiative, see `HolidayManager` git history)
- **Deciders:** repo owner (`jdtogni78`)
- **Tags:** holidays, integrations, availability

## Context

`TradingHours.validateTradingHours` blocks orders outside NYSE trading hours,
on weekends, and on US market holidays. The holiday table is the
load-bearing input — if it's wrong or missing on a given run, either
(a) the bot trades on a half-day or closed day or (b) the bot refuses to
trade on a perfectly good day, both of which are silent-correctness bugs.

The holiday data exists at three different points of reliability:

1. **Authoritative remote** — the self-hosted Apptastic Trading Calendar
   service (`http://trading-calendar:8080`) fronted by the FamilyFund API
   at `GET /api/exchange_holidays/{exchange}/{year}` — covers any exchange,
   updates when the upstream maintainer updates Apptastic. See
   [`docs/EXCHANGE_HOLIDAY_DATA_SOURCES.md`](../EXCHANGE_HOLIDAY_DATA_SOURCES.md)
   for the source survey.
2. **Local cache** — `./exchange_holidays.json` in the JVM's working
   directory. Refreshed on every successful API call and by the
   `RefreshHolidays` CLI; bundled at build time as a classpath fallback
   for "first run after install" before any refresh has happened.
3. **Code-resident generator** — `HolidayDataGenerator.generateNYSEHolidays`
   synthesizes the canonical NYSE schedule from rules (New Year's, MLK,
   Presidents', Good Friday, Memorial, Juneteenth, July 4, Labor,
   Thanksgiving, Christmas with weekend-adjustment rules).

Any single source can be temporarily wrong: the upstream API can be down or
not yet have next year's table; the cached file can be stale or absent on
a freshly built container; the generator only knows NYSE. A run on a
trading day must not abort because *one* source is missing.

## Decision

Walk the three sources **in order** and use the first one that returns a
plausible result. Specifically, in `HolidayManager.loadHolidays(exchange, year)`
([`src/main/java/com/dotstar/dstrader/portfolio/utils/HolidayManager.java:55-110`](../../src/main/java/com/dotstar/dstrader/portfolio/utils/HolidayManager.java)):

1. **API** — `HolidayAPIClient.fetchHolidays(exchange, year)`. If NYSE
   returns **< 9** entries, treat as incomplete and fall through (heuristic:
   NYSE schedule is 9–11 days/year).
2. **Local file** — read `./exchange_holidays.json`; if absent, fall back to
   the classpath resource. Same `< 9` NYSE plausibility check.
3. **Generated NYSE** — synthesize NYSE-only via
   `HolidayDataGenerator.generateNYSEHolidays(year)`. Any other exchange
   reaching this tier throws `RuntimeException` — there is no rule-based
   generator for non-NYSE markets and silently allowing a default would be
   strictly worse than failing loud.

Which tier hit is logged: `Loaded holidays from API` /
`Loaded holidays from local file` / `Generated holidays for: <ex> <yr>`
(`HolidayManager.java:74, :93, :104`).

On a successful API tier-1 hit the cache file is rewritten so the next
process starts with fresh data.

## Consequences

- **Availability** — three independent failure modes have to coincide for
  NYSE holiday lookup to fail. Non-NYSE exchanges only have two layers
  (API + file).
- **Observability** — the `Loaded holidays from <tier>` log line is the
  signal a reader looks for in `logs/dstrader.log` when a run produces an
  unexpected "market closed" / "market open" decision.
- **Cost of being wrong at the upstream** — if the API silently returns a
  truncated NYSE list (< 9 entries) the `< 9` heuristic catches it and the
  cache wins. If the API returns a *correct-shaped but wrong* list, the
  bot trusts it; this is an accepted residual risk.
- **The classpath copy of `exchange_holidays.json` is shipped inside the
  shaded jar.** Bumping the table across a year boundary requires either a
  rebuild *or* a successful tier-1 + cache write on the prod host before
  end-of-year — operationally we rely on the latter, with the build-time
  copy as the fall-back of last resort.
- **Cliff at `2028-01-01`** — `TradingHours.java:14-17` logs an error if
  the bot is asked to validate a date past the in-source review cutoff;
  bump the cutoff (and re-audit `HolidayDataGenerator`) when the next
  multi-year window opens.
- A non-NYSE exchange running past the cache window will throw —
  intentional, because the alternative (synthesize a generic guess) is
  silent-incorrect.

## Alternatives considered

- **API-only.** Loses every offline / cold-start use case (`paper/` tests,
  fresh container before the first cron tick, FF outage on a market
  morning).
- **File-only with manual refresh.** Worked historically, but every year
  needed a hands-on PR to refresh the JSON; the API tier removes that
  yearly chore.
- **Generator-only.** NYSE schedule is rules-based but `HolidayDataGenerator`
  is **NYSE-only**; any future LSE / TSX / HKEX work would force a per-
  market generator. The API tier defers that work until it's actually
  needed.

## References

- [`docs/EXCHANGE_HOLIDAY_DATA_SOURCES.md`](../EXCHANGE_HOLIDAY_DATA_SOURCES.md)
  — the survey that chose Apptastic Trading Calendar as the upstream.
- [`docs/HOLIDAY_MANAGEMENT_IMPLEMENTATION.md`](../HOLIDAY_MANAGEMENT_IMPLEMENTATION.md)
  — Java + PHP/Laravel sides of the sync path.
- [`docs/TRADING_CALENDAR_SETUP.md`](../TRADING_CALENDAR_SETUP.md) — how
  to stand the Apptastic service up.
- [`docs/INTEGRATIONS.md`](../INTEGRATIONS.md) §4 — protocol-level view of
  the holiday adapter.
