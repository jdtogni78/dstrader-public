# Subsystem — Holiday Sync

NYSE publishes next year's holiday calendar mid-year, so trading-hours
validation needs a refreshable holiday source rather than a hardcoded array.
"Holiday sync" is the pipeline that keeps this calendar current: a
centrally-managed list (FamilyFund DB) is exposed over HTTP and consumed by
DSTrader, with two fallback tiers so a network blip never blocks
`validateTradingHours()`.

Builds on `../HOLIDAY_MANAGEMENT_IMPLEMENTATION.md` (design summary),
`../TEST_COVERAGE_HOLIDAY_SYNC.md` (test plan), and
`../EXCHANGE_HOLIDAY_DATA_SOURCES.md` (data-source survey). This doc is the
operational picture: where the code is, what calls what, and how it fails.

## Consumer side (this repo): `HolidayManager`

`portfolio.utils.HolidayManager`
(`src/main/java/com/dotstar/dstrader/portfolio/utils/HolidayManager.java`).

Singleton with a `ConcurrentHashMap<exchange, Map<year, Map<date,name>>>`
in-memory cache (line 21). Used only from `TradingHours.validateHolidays()`
(`portfolio/utils/TradingHours.java:63-69`), which `BaseStrategy.runStrategy()`
calls before creating a plan (`BaseStrategy.java:73-75`).

### Three-tier load (per `<exchange, year>`)

`loadHolidays()` — `HolidayManager.java:57-110`:

| Tier | Source | Trigger | On fail |
|---|---|---|---|
| 1 | FamilyFund REST API via `HolidayAPIClient.fetchHolidays()` | Always first | log WARN, fall through |
| 2 | Local file `exchange_holidays.json` (CWD) — or JAR resource `/exchange_holidays.json` as seed if file missing | Tier 1 failed | log WARN, fall through |
| 3 | `HolidayDataGenerator.generateNYSEHolidays(year)` — rules-based (NYSE only) | Tiers 1+2 failed AND exchange is `NYSE` | `RuntimeException` |

Tier 1 success writes the result back to the local file
(`saveToLocalFile()` at `:178`), so the next cold start has Tier 2 covered
even if Tier 1 stays down. NYSE results are validated for ≥9 holidays/year
(`:63`, `:86`); a shorter response is treated as incomplete and falls
through.

### API client

`portfolio.utils.HolidayAPIClient`
(`portfolio/utils/HolidayAPIClient.java`):

- URL: `<base>/api/exchange_holidays/<EXCHANGE>/<YEAR>` (`:62`).
- `<base>` derived from `familyfund.price_url` in `familyfund.properties`,
  fallback `http://localhost:3000` (`:22-40`).
- Auth: `Bearer <token>` from `FF_API_TOKEN` env var, or
  `familyfund.api_token` in `familyfund.properties` (`:47-59`).
- Timeouts: 5 s connect, 10 s read (`:19-20`).
- Response shape: `{"holidays": {"YYYY-MM-DD": {"name": "...", ...}, ...}}`,
  parsed at `:79-92`.

### Manual refresh CLI

`com.dotstar.dstrader.RefreshHolidays`
(`src/main/java/com/dotstar/dstrader/RefreshHolidays.java`):

```
java -cp target/DSTrader.jar com.dotstar.dstrader.RefreshHolidays \
    [exchange] [startYear] [endYear]
```

Defaults: `NYSE`, current year, current year + 2. Calls
`HolidayManager.refreshFromAPI()` per year (which clears the cache entry
and re-runs `loadHolidays()`), so a successful run leaves
`exchange_holidays.json` updated for use as Tier 2 going forward.

## Schedule / triggers

DSTrader itself does not schedule holiday syncs — it consumes on demand. The
upstream (FamilyFund) runs a quarterly scheduled job that refreshes the DB
for `[currentYear-1 .. currentYear+2]` against an external trading-calendar
service. Operationally:

- **On every `DailyRun`** — `TradingHours.validateHolidays()` calls
  `HolidayManager.isHoliday()` for today's date. If the year isn't cached
  yet, `loadHolidays()` runs (the only API call DSTrader normally makes for
  holidays in a day).
- **Manually** — `RefreshHolidays` from a shell when forcing a refresh of
  multiple years (e.g. after FamilyFund publishes new year data).
- **Stale-data warning** — `TradingHours.validateTradingHours()` emits a
  `RunReport.loggedWarn("Need to review holidays by 2028-01-01")` when the
  trading date is within 90 days of the hardcoded review date
  (`TradingHours.java:14, 22-24`); past the cutoff it logs an error and
  skips holiday validation entirely (`:14-18`). This is the
  documentation-rot tripwire — it fires on the consumer side regardless of
  what the upstream is doing.

## Failure handling

| Failure | Behavior |
|---|---|
| API HTTP error / timeout | `HolidayAPIClient` throws `IOException`; `HolidayManager` logs WARN and falls to Tier 2 |
| API returns < 9 NYSE holidays | Treated as incomplete; falls to Tier 2 (`:63-66`) |
| `exchange_holidays.json` missing | `loadFromLocalFile()` reads the JAR-bundled `/exchange_holidays.json` instead (`:212-215`) |
| Local file also incomplete (NYSE < 9) | Falls to Tier 3 (`:85-90`) |
| All three tiers fail | `RuntimeException("Unable to load holidays for ...")` (`:109`). `validateTradingHours()` lets it bubble, which surfaces as a `Plan` failure |
| Local file write fails after Tier 1 success | Logged as WARN, not fatal — cache is still populated (`:203-205`) |
| Trading date ≥ `2028-01-01` (hardcoded `latest` in `TradingHours.java:14`) | Error logged, holiday validation skipped, run continues. Bump `latest` when extending the calendar |

## One sync cycle (sequence)

`RefreshHolidays NYSE 2027` — refresh one year on demand:

```mermaid
sequenceDiagram
    participant CLI as RefreshHolidays.main
    participant HM as HolidayManager
    participant API as HolidayAPIClient
    participant FF as FamilyFund API
    participant FS as exchange_holidays.json

    CLI->>HM: getInstance().refreshFromAPI("NYSE", 2027)
    HM->>HM: cache.remove("NYSE", 2027)
    HM->>HM: loadHolidays("NYSE", 2027)

    rect rgb(235, 245, 255)
        note right of HM: Tier 1 — API
        HM->>API: fetchHolidays("NYSE", 2027)
        API->>FF: GET /api/exchange_holidays/NYSE/2027 (Bearer token)
        FF-->>API: 200 { holidays: { "2027-01-01": {...}, ... } }
        API-->>HM: Map<LocalDate,String>
        HM->>HM: validate size >= 9
        HM->>HM: cacheHolidays("NYSE", 2027, ...)
        HM->>FS: saveToLocalFile("NYSE", 2027, ...)
    end

    HM-->>CLI: log "Loaded holidays from API"
    CLI-->>CLI: print "✓ Successfully refreshed NYSE 2027"
```

Live-path call from `DailyRun` (same `loadHolidays` invoked transparently
when the year isn't cached):

```
DailyRun.runDailyLoop
  → BaseStrategy.runStrategy            (BaseStrategy.java:60)
    → TradingHours.validateTradingHours (TradingHours.java:10)
      → TradingHours.validateHolidays   (TradingHours.java:63)
        → HolidayManager.isHoliday      (HolidayManager.java:38)
          → loadHolidays (if year miss) (HolidayManager.java:57)
            → HolidayAPIClient.fetch...  (Tier 1)
            → loadFromLocalFile          (Tier 2)
            → HolidayDataGenerator       (Tier 3, NYSE only)
```

## Persistence / caching

| Layer | Location | Scope | Format |
|---|---|---|---|
| In-process cache | `HolidayManager.holidayCache` | Per JVM (singleton) | `ConcurrentHashMap` |
| Local file | `./exchange_holidays.json` (CWD) | Across runs on this host | `{ "<EXCH>": { "<year>": { "YYYY-MM-DD": {"name": "...", "early_close": null}, ... }, ... } }` |
| JAR-bundled seed | `src/main/resources/exchange_holidays.json` | Shipped with the build, used only if no CWD file exists | same JSON shape |
| Upstream of truth | FamilyFund DB tables `exchange_holidays`, `exchange_holiday_sync_log` | Per environment | see `../HOLIDAY_MANAGEMENT_IMPLEMENTATION.md` |

`early_close` is parsed by `HolidayManager` but written as `null` on save
(`:193`). DSTrader currently treats holidays as full closes only; early-close
half-days are not modeled in `validateHours()`.

## Caveats / known gaps

- `validateHolidays()` only checks NYSE — other exchanges aren't validated
  at all (`TradingHours.java:65`).
- `latest = "2028-01-01"` is hardcoded in `TradingHours.java:14`. Bumping it
  is a manual step; the 90-day warning is the only nudge.
- A failed Tier 1 + populated Tier 2 silently masks API outages (only WARNs
  in `RunReport`). Monitoring should rely on the FamilyFund-side sync log,
  not on DSTrader's behavior.

## Related

- [SUBSYSTEM_TRADING_ENGINE](SUBSYSTEM_TRADING_ENGINE.md) — the caller of
  `validateTradingHours()`.
- `../HOLIDAY_MANAGEMENT_IMPLEMENTATION.md` — full design + FamilyFund-side
  components.
- `../TEST_COVERAGE_HOLIDAY_SYNC.md` — test matrix.
- `../EXCHANGE_HOLIDAY_DATA_SOURCES.md` — candidate external data sources.
- `../TRADING_CALENDAR_SETUP.md` — operational setup of the upstream
  trading-calendar service.
