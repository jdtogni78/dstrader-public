# DSTrader — Integrations

Four external systems are wired into DSTrader: Interactive Brokers TWS/IB
Gateway, the FamilyFund Laravel API (which fronts MariaDB), Gmail SMTP for
the daily report, and the FamilyFund-hosted exchange-holiday endpoint (which
itself proxies Apptastic Trading Calendar). This doc is the protocol-level
reference for each: how it's reached, where the credentials live, what fails
and how, and the Java entry points.

For broader context see [`ARCHITECTURE.md`](ARCHITECTURE.md) (C4 view +
sequence diagram), [`DATABASE.md`](DATABASE.md) (which FF endpoints touch
which tables), [`OPERATIONS.md`](OPERATIONS.md) (failure-mode runbook), and
[`SECRETS.md`](SECRETS.md) (credential layout).

---

## 1. Interactive Brokers — TWS / IB Gateway (broker)

Broker of record. DSTrader **never reaches IB over the public internet**: it
speaks the TWS Socket API to a TWS or IB Gateway running on the same host.

| Aspect | Value | Source |
|---|---|---|
| Wire | TCP, `com.ib:twsapi:10.19.03` (installed locally — not on Maven Central) | [`pom.xml:22-24`](../pom.xml), [`docs/SETUP.md`](SETUP.md) |
| Host | Hard-coded `127.0.0.1` | [`IBWrapper.java:116`](../src/main/java/com/dotstar/dstrader/IBWrapper.java) |
| Port | Default `4002` (IB Gateway paper); `7497` constant exists but is misleading — see Ports below | [`IBWrapper.java:56-57`](../src/main/java/com/dotstar/dstrader/IBWrapper.java) |
| Client ID | Random `[0, 10000) + sequence` per `IBWrapper` instance | [`IBWrapper.java:102-105`](../src/main/java/com/dotstar/dstrader/IBWrapper.java) |
| Java entry | `com.dotstar.dstrader.IBWrapper implements EWrapper` | [`IBWrapper.java:55`](../src/main/java/com/dotstar/dstrader/IBWrapper.java) |
| Live order path | `IBOrderExecutor` (vs `SimulatedOrderExecutor` for backtests) | `portfolio/orders/IBOrderExecutor.java` |

### Ports (read this once)

The `tws_live_port = 7497` constant in `IBWrapper.java:57` is misnamed:
per IB's own convention **7497 is TWS *paper*** and **7496 is TWS live**.
The IB Gateway pair is **4002 (paper)** / **4001 (live)**. DSTrader defaults
to `4002`. Always pass the port explicitly as the third CLI arg if you are
not on IB Gateway paper. See also `OPERATIONS.md` §1 "Ports".

### Connect / disconnect

`IBWrapper.connect()` calls `EClientSocket.eConnect(host, port, clientId)`
and spawns two daemon threads — an `EReader` and a message-processing loop
that calls `m_signal.waitForSignal()` then `reader.processMsgs()`
([`IBWrapper.java:113-144`](../src/main/java/com/dotstar/dstrader/IBWrapper.java)).
`patientlyConnect()` retries `connect()` every `patienceStep = 1000ms` for
up to `patientConnectTimeout = 15 minutes` before throwing
`ConnectionException`
([`IBWrapper.java:67-68`, `:920-935`](../src/main/java/com/dotstar/dstrader/IBWrapper.java)).
A JVM shutdown hook calls `disconnect()` to flush state — invoked by
`attachDisconnectHook(this)` in the constructor.

### What flows over the socket (per daily run)

```
DailyRun
 └─ ibWrapper.patientlyConnect()
 └─ AccountManager.updateCurrentAccount()
      ib.reqAccountUpdates(false, acct)   // stop prior subscription
      ib.reqAccountUpdates(true,  acct)   // start; broker pushes
                                          // updateAccountValue + updatePortfolio
                                          // until accountDownloadEnd
 └─ PriceUpdateManager.updateMissingPrices()
      for datatype in [1, 2, 3]:          // live → frozen → delayed
          ib.reqMarketDataType(datatype)
          ib.reqMktData(...)              // snapshot=true
      // returns when no missing prices remain or datatype loop exhausts
 └─ BaseStrategy.runStrategy
      IBOrderExecutor.placeOrder(...)     // SELLs first, then BUYs
                                          // orderStatus callback → OrderStatusController
 └─ ibWrapper.disconnect()
```

Key call sites: [`AccountManager.java:163-166`](../src/main/java/com/dotstar/dstrader/portfolio/AccountManager.java),
[`PriceUpdateManager.java:38, :49-50`](../src/main/java/com/dotstar/dstrader/portfolio/PriceUpdateManager.java),
[`IBOrderExecutor.java:58`](../src/main/java/com/dotstar/dstrader/portfolio/orders/IBOrderExecutor.java) (crypto guard).

### Reconnect / retry

On TWS-side errors (codes `502 / 504 / 513` — connect / not-connected /
account-update send error), `IBWrapper.error(int,int,String)` calls
`patientlyConnect()` again. Bounded by `retries = 3` and
`MAX_RECONNECT_DEPTH = 3` to avoid infinite loops; when both bounds are hit
it logs `Max reconnect depth reached, giving up` and falls through
([`IBWrapper.java:268-342`](../src/main/java/com/dotstar/dstrader/IBWrapper.java)).
Local fetch retries: `PortfolioUtils.waitAndRetry` wraps async IB callbacks;
`AccountManager.updateCurrentAccount` retries 3×; price fetch walks
`marketDataType` 1→2→3.

### IB error noise filter

A static allow-list of known-non-fatal IB error strings is downgraded from
ERROR to WARN so the report email isn't flagged red on noise
([`IBWrapper.java:198-220`](../src/main/java/com/dotstar/dstrader/IBWrapper.java)).
Currently allow-listed:

- `Cannot invoke "...m_dis..."` (clean socket close)
- `API client has been unsubscribed from account data.`
- `BuyingPower`, `AccountOrGroup`, `Cryptocurrency`, `AccountReady`,
  `WhatIfPMEnabled`, `FullAvailableFunds-P`, `AccruedCash`, `AccountCode`
  (`For input string:` parse warnings from the TWS API itself)

Anything else logs ERROR and goes to `RunReport.loggedError`. Edit this list
in `IBWrapper.error(Exception)` if a new noise pattern starts dominating
runs.

### TWS prerequisites

In TWS → **Global Config → API → Settings**: enable *ActiveX and Socket
Clients*, trust `127.0.0.1`, set the Socket Port to match the runtime arg.
TWS / IB Gateway must be logged in *before* DSTrader is invoked — the
patient-connect loop won't log you in.

### IB accounts in use

| Account ID | Name | Strategy |
|---|---|---|
| U0000003 | Dani Growth 1 | SimpleRebalance |
| U0000004 | Dani Growth 2 | LinearRegression |
| U0000005 | FamilyFund1 | SimpleRebalance |

(Same table as `../AGENTS.md` "IB accounts in use". Live account IDs are
*not* committed in `portfolios/*.json` — see "Things to avoid" in
`AGENTS.md`.)

---

## 2. FamilyFund web API (portfolios, prices, positions, gaps, holidays)

[FamilyFund](https://github.com/jdtogni78/FamilyFund) is the sibling Laravel
app + MariaDB store. DSTrader **never connects to MariaDB directly** (no
JDBC driver in `pom.xml`); every DB touch goes through FamilyFund's HTTP
API. See `DATABASE.md` §2 for the property → endpoint → table map.

| Aspect | Value | Source |
|---|---|---|
| HTTP client | `org.apache.httpcomponents:httpclient:4.5.14` | [`pom.xml:91-94`](../pom.xml) |
| Default base URL | `http://localhost:3000/api/...` (dev) | [`familyfund.properties:1-4`](../familyfund.properties) |
| Auth | Bearer (Laravel Sanctum). `FF_API_TOKEN` env var wins; `familyfund.api_token` in props file is fallback | [`HTTPUtils.java:39-52`](../src/main/java/com/dotstar/dstrader/portfolio/utils/HTTPUtils.java), [`HolidayAPIClient.java:47-59`](../src/main/java/com/dotstar/dstrader/portfolio/utils/HolidayAPIClient.java) |
| Java entry | `portfolio.utils.HTTPUtils` (generic), `portfolio.setup_api.TradePortfolio` (portfolios) | source |
| TLS | None at this layer — `localhost:3000` is plaintext; production termination is upstream of the container | `familyfund.properties` |

### Endpoints

| Property key (`familyfund.*`) | HTTP | Direction | Java entry |
|---|---|---|---|
| `portfolio_setup_url` | `GET /api/trade_portfolios[/{account}]` | FF → DST | `TradePortfolio.getAllTradePortfolios()` / `.getTradePortfolio(name)` ([`TradePortfolio.java:44, :52`](../src/main/java/com/dotstar/dstrader/portfolio/setup_api/TradePortfolio.java)) |
| `price_url` | `POST /api/asset_prices_bulk_update` | DST → FF | `Portfolio.sendAssetReport(src, "price")` → `HTTPUtils.sendPost` ([`Portfolio.java:451-465`](../src/main/java/com/dotstar/dstrader/portfolio/model/Portfolio.java)) |
| `position_url` | `POST /api/portfolio_assets_bulk_update` | DST → FF | `Portfolio.sendAssetReport(src, "position")` |
| `gaps_url` | `GET /api/asset_prices/gaps?days=&exchange=` | FF → DST | `AssetReportRun.gapsCheck` ([`AssetReportRun.java:352, :410`](../src/main/java/com/dotstar/dstrader/AssetReportRun.java)) |
| (base + `/api/exchange_holidays/{ex}/{year}`) | `GET` | FF → DST | `HolidayAPIClient.fetchHolidays` (see §4) |

The `mode` arg passed to `HTTPUtils.sendPost(json, mode)` /
`sendGet(mode, name, type)` is the key suffix (`"price"`, `"position"`,
`"portfolio_setup"`, `"gaps"`) — it's looked up against
`familyfund.<mode>_url` in the properties file
([`HTTPUtils.java:55, :85`](../src/main/java/com/dotstar/dstrader/portfolio/utils/HTTPUtils.java)).
Mode `"API"` in `DailyRun` args is a *different* concept — it picks the
source for portfolio definitions (FF API vs file).

### Error handling — asymmetric writes vs reads

**Writes (`sendPost`) check the status code.** Non-2xx throws `IOException`
so a silent FamilyFund miss surfaces as a failed daily run
([`HTTPUtils.java:78-81`](../src/main/java/com/dotstar/dstrader/portfolio/utils/HTTPUtils.java)).

**Reads (`sendGet` / `sendGetJson`) do NOT check the status code.** They
deserialize the response body unconditionally. A 401 or 5xx surfaces only as
a downstream JSON parse failure or empty-object behavior. If a future
endpoint matters for correctness (e.g. gaps backfill), audit the call site
explicitly. TODO(verify): treat as known drift point until either symmetry
is restored or callers add their own guards.

### Anti-corruption layer

The wire types `TradePortfolio` /
`TradePortfolio.Item` ([`TradePortfolio.java:14-42`](../src/main/java/com/dotstar/dstrader/portfolio/setup_api/TradePortfolio.java))
mirror the FamilyFund JSON 1:1 (raw `int` ids, snake_case fields). They're
converted to the domain `Portfolio` model by
`Portfolio.createPortfolioFromAPI(tradePortfolioAPI)` — that conversion is
the only place wire-field names leak into the rest of the code. Keep it
that way: don't reference `tradePortfolio.cash_reserve_target` etc. outside
the conversion.

### Token surface

A token is sent only when one is *configured*. With neither env var nor
properties entry set, the `Authorization` header is omitted and the request
hits FF as anonymous — which the Sanctum middleware rejects. See
`SECRETS.md` §"FamilyFund API token" for how to generate one.

---

## 3. Gmail SMTP (notification email)

Every scheduled run optionally emails an HTML report with allocation charts
inline and the run-report log attached. Email is best-effort: failures log
WARN, do **not** abort orders, and do **not** trigger a re-run (orders may
already be in flight). See `OPERATIONS.md` §4.3.

| Aspect | Value | Source |
|---|---|---|
| Library | `javax.mail:mail:1.4.7` | [`pom.xml:77-81`](../pom.xml) |
| Transport | SMTP + STARTTLS, `TLSv1.2` | [`SendMail.java:258-261`](../src/main/java/com/dotstar/dstrader/portfolio/utils/SendMail.java) |
| Host / port | Read from `mail.smtp.host` / `mail.smtp.port` in `mail.properties` | [`SendMail.java:254-255`](../src/main/java/com/dotstar/dstrader/portfolio/utils/SendMail.java) |
| Auth | `mail.smtp.user` + `mail.smtp.password` (Gmail app-password) | [`SendMail.java:256-257, :270-272`](../src/main/java/com/dotstar/dstrader/portfolio/utils/SendMail.java) |
| From | `mail.from` | [`SendMail.java:38`](../src/main/java/com/dotstar/dstrader/portfolio/utils/SendMail.java) |
| Java entry | `portfolio.utils.SendMail` (static `sendMail`, `sendHtmlMail`, `sendHtmlMailWithInlineImages`) | source |

### `mail.properties` — what the template doesn't show

`mail.properties.template` lists only `mail.from`, `mail.smtp.user`, and
`mail.smtp.password`. But `SendMail.getGMailSession()` *also* reads
`mail.smtp.host` and `mail.smtp.port` from the same file
([`SendMail.java:254-255`](../src/main/java/com/dotstar/dstrader/portfolio/utils/SendMail.java)).
Production fills them in (Gmail: `smtp.gmail.com` / `587`); the template
omits them because they're not secrets. If you copy the template verbatim
and don't add host/port, `Transport.connect` will throw.

### Recipients

Recipient addresses are **hard-coded** in `DailyRun` / `AssetReportRun` /
`TestEmailSender`, currently as the placeholders `redacted2@users.noreply`
and `redacted1@users.noreply`
([`DailyRun.java:180, :261`](../src/main/java/com/dotstar/dstrader/DailyRun.java),
[`AssetReportRun.java:27`](../src/main/java/com/dotstar/dstrader/AssetReportRun.java),
[`SendMail.java:301`](../src/main/java/com/dotstar/dstrader/portfolio/utils/SendMail.java),
[`TestEmailSender.java:72, :105`](../src/main/java/com/dotstar/dstrader/portfolio/report/TestEmailSender.java)).
The real recipient list is held in the private deploy repo
(`dstrader-secrets`); the placeholders are a deliberate public-release
redaction. Changing recipients today requires a code edit + redeploy —
externalizing to config is a known drift point.

### Send gate

Email fires only if `portfolio.neededUpdate()` is true OR run status is
non-`Success`
([`DailyRun.sendPortfolioReport`, `DailyRun.java:129-130`](../src/main/java/com/dotstar/dstrader/DailyRun.java)).
No-op runs (no trades, no errors) are silent. The HTML payload is built by
`portfolio.report.*` and embeds per-symbol chart PNGs as `cid:chart-<SYM>`
inline parts ([`SendMail.java:148-208`](../src/main/java/com/dotstar/dstrader/portfolio/utils/SendMail.java)).

### Failure mode

`Transport.connect` failures throw `MessagingException`. `DailyRun.sendReport`
catches `MessagingException | IOException`, prints the stack to stderr, and
falls back to plain-text — there is no guaranteed `ERROR DailyRun -` line
for an email failure. See `OPERATIONS.md` §4.3 for recovery. Stop condition:
**do not re-run `DailyRun` just to retry the email** — orders may already
have been placed.

---

## 4. Exchange-holiday API (FamilyFund-fronted, three-tier fallback)

Holiday lookups gate trading-hours validation
(`TradingHours.validateTradingHours` — see `ARCHITECTURE.md` §6). The
lookup goes through the same FamilyFund base URL as §2 but is its own
adapter with its own fallback chain.

| Aspect | Value | Source |
|---|---|---|
| Endpoint | `GET <FF_base>/api/exchange_holidays/{exchange}/{year}` | [`HolidayAPIClient.java:62`](../src/main/java/com/dotstar/dstrader/portfolio/utils/HolidayAPIClient.java) |
| Base URL derivation | Strip everything from `/api/` onward in `familyfund.price_url`; fall back to `http://localhost:3000` | [`HolidayAPIClient.java:22-40`](../src/main/java/com/dotstar/dstrader/portfolio/utils/HolidayAPIClient.java) |
| HTTP client | Same Apache HttpClient (separate `CloseableHttpClient` per call) | [`HolidayAPIClient.java:64`](../src/main/java/com/dotstar/dstrader/portfolio/utils/HolidayAPIClient.java) |
| Timeouts | Connect 5000 ms, read 10000 ms (constants in source; not on the Apache request builder, so they're informational only — see TODO below) | [`HolidayAPIClient.java:19-20`](../src/main/java/com/dotstar/dstrader/portfolio/utils/HolidayAPIClient.java) |
| Auth | Same Bearer/`FF_API_TOKEN` scheme as §2 | [`HolidayAPIClient.java:47-59`](../src/main/java/com/dotstar/dstrader/portfolio/utils/HolidayAPIClient.java) |
| Refresh CLI | `com.dotstar.dstrader.RefreshHolidays` (writes `exchange_holidays.json`) | `src/main/java/com/dotstar/dstrader/RefreshHolidays.java` |

### Three-tier load chain

`HolidayManager.loadHolidays(exchange, year)` walks
([`HolidayManager.java:55-110`](../src/main/java/com/dotstar/dstrader/portfolio/utils/HolidayManager.java)):

1. **API** — `HolidayAPIClient.fetchHolidays`. If NYSE returns < 9 entries,
   treat as incomplete and fall through.
2. **Local file** — `./exchange_holidays.json` in CWD (writable cache;
   populated by tier 1 on success and by `RefreshHolidays`); falls back to
   the classpath resource bundled in the jar. Same < 9 NYSE validation.
3. **Generated NYSE** — `HolidayDataGenerator.generateNYSEHolidays(year)`
   synthesizes the standard NYSE schedule. NYSE only — any other exchange
   throws `RuntimeException` if it gets here.

The log line tells you which tier hit:
`Loaded holidays from API` / `Loaded holidays from local file` /
`Generated holidays for: <ex> <yr>`.

### Upstream

FamilyFund's `/api/exchange_holidays/...` itself proxies the self-hosted
**Apptastic Trading Calendar** at `http://trading-calendar:8080`
(`ARCHITECTURE.md` §1). Deep-dive: [`EXCHANGE_HOLIDAY_DATA_SOURCES.md`](EXCHANGE_HOLIDAY_DATA_SOURCES.md),
[`HOLIDAY_MANAGEMENT_IMPLEMENTATION.md`](HOLIDAY_MANAGEMENT_IMPLEMENTATION.md),
[`TRADING_CALENDAR_SETUP.md`](TRADING_CALENDAR_SETUP.md).

### Known drift

- The `CONNECT_TIMEOUT` / `READ_TIMEOUT` constants in
  [`HolidayAPIClient.java:19-20`](../src/main/java/com/dotstar/dstrader/portfolio/utils/HolidayAPIClient.java)
  are not wired into the `HttpGet` request config — wall-clock hangs are
  bounded only by JVM/OS defaults. TODO(verify): if a stuck FF API ever
  blocks a run, wire `RequestConfig.custom().setConnectTimeout(...)` here.
- The "≥ 9 NYSE holidays" sanity check is a heuristic — the actual NYSE
  schedule is 9–11 days/year depending on observances. False-positive risk
  is low but worth knowing.

---

## 5. Cross-cutting

### File-based config DSTrader expects in CWD

All four integrations resolve their config relative to the JVM's working
directory at launch:

| File | Used by | Required for |
|---|---|---|
| `familyfund.properties` | `HTTPUtils.reload`, `HolidayAPIClient.getBaseUrl/authToken` | §2, §4 (token may also come from `FF_API_TOKEN`) |
| `mail.properties` | `SendMail` ctor | §3 (only when email is wanted) |
| `exchange_holidays.json` (writable cache) | `HolidayManager` tier 2 | §4 fallback; optional — classpath copy + generator are below it |
| `log4j2.xml` | Log4j2 init | observability of all of the above |

Production materializes `mail.properties` and `FF_API_TOKEN` from a SOPS+age
bundle at container start (`dstrader-docker`). Source of truth for
encrypted material is the deploy repo, not this one — see `SECRETS.md`.

### What is NOT an integration

- **No JDBC driver.** DSTrader holds no DB credentials; FF API is the only
  DB-shaped surface (§2). See `DATABASE.md` §1 for confirmation.
- **No webhooks / inbound HTTP.** DSTrader is a batch CLI; it never opens a
  listening port. The scheduler drives it.
- **No message broker.** No Kafka / Redis / SQS / RabbitMQ on the classpath.
- **No cloud SDKs in this repo.** AWS interactions (if any) belong to
  `dstrader-docker`.

### Cross-references

- [`ARCHITECTURE.md`](ARCHITECTURE.md) §1 (context diagram), §4 (runtime
  sequence) — the same integrations from the C4 angle.
- [`OPERATIONS.md`](OPERATIONS.md) §4 — what to do when one of these
  integrations breaks mid-run.
- [`SECRETS.md`](SECRETS.md) — `mail.properties` and `FF_API_TOKEN` rotation.
- [`DATABASE.md`](DATABASE.md) §2 — endpoint → MariaDB table mapping.
- [`HOLIDAY_MANAGEMENT_IMPLEMENTATION.md`](HOLIDAY_MANAGEMENT_IMPLEMENTATION.md)
  — full holiday-sync deep dive (Java + PHP/Laravel sides).
