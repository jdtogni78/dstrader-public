# DSTrader — Operations

How to run DSTrader, where its output goes, and what to do when it breaks.

**Service owner:** repo owner (`jdtogni78`). No formal on-call rotation —
failures surface via the post-run email and the trading account itself.
**Severity model (informal):**

| Severity | What it looks like | Action window |
|---|---|---|
| SEV-1 | Orders placed against the wrong account, or runaway re-submission | Stop the next scheduled run, reconcile in TWS immediately |
| SEV-2 | Run aborted before placing planned orders (IB disconnect, holiday-sync miss, account-fetch failure) | Recover before the next slot in the same trading day |
| SEV-3 | Notification email failed; the run itself completed cleanly | Fix before next day |

Production runtime is containerized via **`dstrader-docker`** — this doc
covers the Java app itself plus the failure modes you'll hit either there
or in a local run.

> Local setup (JDK, TWS, properties files) is in [`SETUP.md`](SETUP.md).
> Secrets handling is in [`SECRETS.md`](SECRETS.md).

---

## 1. Run locally

### Prerequisites (fresh clone)

1. JDK 21 + Maven installed (`SETUP.md` §3).
2. `com.ib:twsapi:10.19.03` installed into your local `~/.m2` — IB does not
   publish to Maven Central, so a clean clone won't compile until you run
   `mvn install:install-file` from `SETUP.md` §4.
3. TWS or IB Gateway running and logged in.
4. `mail.properties` and `familyfund.properties` present in CWD (see `SECRETS.md`).

### Build

```bash
JAVA_HOME=$(/usr/libexec/java_home -v 21) mvn clean compile   # quick check
JAVA_HOME=$(/usr/libexec/java_home -v 21) mvn clean package   # produces target/DSTrader.jar (shaded uber-jar)
JAVA_HOME=$(/usr/libexec/java_home -v 21) mvn test            # full test suite
JAVA_HOME=$(/usr/libexec/java_home -v 21) mvn test -Dtest=TestSimpleRebalanceStrategy            # one class
JAVA_HOME=$(/usr/libexec/java_home -v 21) mvn test -Dtest=TestSimpleRebalanceStrategy#testRebalancePlan  # one method
```

`mvn package` produces a shaded uber-jar at `target/DSTrader.jar` with all
dependencies (including `com/ib/**`) bundled in — that's the artifact the
production container runs and what you should use locally too. The
`java -cp target/classes` form in older docs only works when the IB jar is
also on the classpath; prefer `java -jar` to avoid classpath confusion.

### Entry points

| Entry point | Class | Purpose |
|---|---|---|
| `DailyRun` | [`com.dotstar.dstrader.DailyRun`](../src/main/java/com/dotstar/dstrader/DailyRun.java) | Daily portfolio rebalance + email |
| `AssetReportRun` | [`com.dotstar.dstrader.AssetReportRun`](../src/main/java/com/dotstar/dstrader/AssetReportRun.java) | Standalone asset/positions report |
| `RefreshHolidays` | [`com.dotstar.dstrader.RefreshHolidays`](../src/main/java/com/dotstar/dstrader/RefreshHolidays.java) | Refresh local `exchange_holidays.json` from the FamilyFund API |

### Invocation

```bash
# Daily run, single portfolio file
java -jar target/DSTrader.jar portfolios/portfolio.json morning

# Daily run, all portfolios from the FamilyFund API
java -jar target/DSTrader.jar API morning

# Override IB port (default in code: 4002, see "Ports" below)
java -jar target/DSTrader.jar API morning 7497

# Refresh local holiday cache for current + next 2 years
java -cp target/DSTrader.jar com.dotstar.dstrader.RefreshHolidays NYSE \
    "$(date +%Y)" "$(($(date +%Y) + 2))"
```

`java -jar` runs `DailyRun` because `pom.xml` sets it as the `Main-Class`.
For other entry points use `java -cp target/DSTrader.jar <fully-qualified-class> <args>`.

Args: `<portfolio.json | API> <runtime-label> [tws-port]`.
The **runtime label** (`morning`, `midday`, etc.) is a free-form string
used only for log lines and the email subject prefix
(`[DSTrader][<runtime>] ...`, see `DailyRun.sendReport` /
`sendHtmlReport`). Pick any tag that makes sense for the slot.

### Ports

`IBWrapper` defaults to port `4002` (`ib_paper_port` constant — IB Gateway
paper). It also defines `tws_live_port = 7497`, but per IB's convention
**7497 is actually the TWS paper port and 7496 is TWS live** — the
constant name is historical and misleading. Always pass the port
explicitly as the third arg if you're not on IB Gateway paper.

### Expected environment

| Variable | Required | Effect |
|---|---|---|
| `FF_API_TOKEN` | preferred for API mode | FamilyFund API bearer token. Falls back to `familyfund.api_token` in `familyfund.properties` if unset (`HolidayAPIClient`, `HTTPUtils`). Env var wins so the secret stays out of committed config. |
| `DSTRADER_DONT_EXECUTE_ORDERS` | no | Compute plan, do not place orders |
| `DSTRADER_DONT_RUN_STRATEGY` | no | Skip strategy execution entirely |
| `DSTRADER_DONT_VALIDATE_TRADING_HOURS` | no | Allow run outside market hours / on weekends |
| `DSTRADER_DONT_UPDATE_ACCOUNT_AFTER_RUN` | no | Skip post-run account refresh |

Files expected in CWD when running: `mail.properties`,
`familyfund.properties`, the chosen `portfolios/*.json`, an
`exchange_holidays.json` (optional — falls through to the classpath copy
or to generated NYSE holidays if missing).

### Preconditions before a daily run

1. TWS or IB Gateway is up and logged in at the configured port.
2. TWS → Global Config → API → Settings has **ActiveX/Socket Clients** enabled and `127.0.0.1` trusted.
3. The IB account in `portfolios/*.json` matches the account TWS is logged into.
4. SMTP credentials in `mail.properties` are valid (otherwise the report email step throws — the run itself still completes; orders are placed first).

---

## 2. Deploy

Production deployment is owned by
[`dstrader-docker`](../../dstrader-docker) — DSTrader runs inside a
container alongside TWS, the FamilyFund webapp, MariaDB, and the
Trading Calendar service. Cross-link targets in that repo:

- [`dstrader-docker/CLAUDE.md`](../../dstrader-docker/CLAUDE.md) — current container index (will be supplanted by `dstrader-docker/AGENTS.md` once issue jdtogni78/dstrader-docker#17 lands).
- [`dstrader-docker/local/deploy_dstrader.sh`](../../dstrader-docker/local/deploy_dstrader.sh) — local-to-prod jar push.
- [`dstrader-docker/dstrader/runtime/start_dstrader.sh`](../../dstrader-docker/dstrader/runtime/start_dstrader.sh) — in-container daily-run orchestration.
- [`dstrader-docker/dstrader/runtime/dstrader.sh`](../../dstrader-docker/dstrader/runtime/dstrader.sh) — actual `java` invocation: `java -Dlog4j.configurationFile=log4j2.xml -jar DSTrader.jar <portfolio|API> <runtime> <tws-port>`.

Future cross-link targets (tracked under the dstrader-docker umbrella):
`docs/DEPLOYMENT.md` (issue jdtogni78/dstrader-docker#19) and
`docs/OPERATIONS.md` (issue jdtogni78/dstrader-docker#20).

Standard release for this repo:

```bash
# 1. Build the jar locally
JAVA_HOME=$(/usr/libexec/java_home -v 21) mvn clean package
# → target/DSTrader.jar (shaded uber-jar, bundles com/ib/**)

# 2. Hand off to dstrader-docker (see that repo for the
#    deploy script + prod compose pattern)
```

DSTrader itself has no migration step, no startup script of its own — it
is a batch job that exits when done. The container scheduler in
`dstrader-docker` invokes `dstrader.sh`, which in turn runs the
`java -jar DSTrader.jar` command above.

---

## 3. Logs

### Two `log4j2.xml` files (important)

| Path | Used when | Appenders wired |
|---|---|---|
| [`log4j2.xml`](../log4j2.xml) (repo root) | Maven test classpath / `java -cp target/classes ...` | CONSOLE only (root logger) |
| [`src/main/resources/log4j2.xml`](../src/main/resources/log4j2.xml) | Packaged into `target/DSTrader.jar`; used by `java -jar` and by prod via `-Dlog4j.configurationFile=log4j2.xml` (a copy is shipped alongside the jar in `dstrader-docker`) | CONSOLE + DSTRADER + PORTFOLIO_ROUTING (root); TWS (named logger `IBWrapper`, `additivity="false"`); RUNNER (named logger `RunReport`) |

If you only see console output and no `logs/*.log` files, you're hitting
the root `log4j2.xml`. **The two configs must be kept in sync** — they
currently aren't (the root one is stale and missing the routing /
per-portfolio appenders). Drift here is the highest-risk part of
operations; treat any change to file appenders as touching both files.

### Files (relative to CWD at launch)

| File | Appender / source | What's in it |
|---|---|---|
| `logs/dstrader.log` | `DSTRADER` (root) | App logger output (strategies, portfolio manager, order executor) |
| `logs/portfolio-<portfolioId>.log` | `PORTFOLIO_ROUTING` via `${ctx:portfolioId}` ThreadContext | Per-portfolio slice of the same stream (jar config only) |
| `logs/tws.log` | `TWS` (named logger `IBWrapper`, `additivity="false"`) | IBWrapper / TWS-API traffic (errors, ticks, order status) |
| `logs/run_report.log` | `RUNNER` (named logger `RunReport`, additivity default — also goes to root) | Concise human-readable per-run summary (`RunReport.info/loggedError/loggedWarn`) — this is what gets emailed |

### Layout

```
[<thread>] <yyyy-MM-dd HH:mm:ss.SSS> <LEVEL> <logger> - <message>
```

Defined as the `PatternLayout` in both `log4j2.xml` files.

### Rotation

`OnStartupTriggeringPolicy` rolls each file at every JVM start, with
`DefaultRolloverStrategy max="7"`. Old files:
`logs/dstrader-YYYY-MM-DD-N.log` (and same for `tws-`, `run_report-`,
`portfolio-<id>-`). The per-portfolio routing appender also adds a
10 MB size trigger. On a typical daily cadence this gives you a week of
history.

### Tail / grep

```bash
# Live tail current run (most useful single file)
tail -f logs/run_report.log

# Today's errors
grep ' ERROR ' logs/dstrader.log

# Orders placed in last 24h (matches IBOrderExecutor log lines)
grep -E 'Placing IB order|DRY RUN - Skip order' logs/dstrader.log

# What failed in the most recent run report (between start/end markers)
sed -n '/Starting daily run/,/End of daily run/p' logs/run_report.log | tail -200
```

In `dstrader-docker` the container mounts `/app/logs/` to a host volume —
see the dstrader-docker repo for the host path.

### What goes in the post-run email

When `RunReport.errorCount() > 0`, `DailyRun.sendReport` emails the
contents of `logs/run_report.log` with `logs/dstrader.log` and
`logs/tws.log` as attachments. Normal runs also email an HTML report
with allocation charts generated under `logs/chart-<account>-<symbol>.png`.

---

## 4. Common failure modes & recovery

Each entry: **detect → diagnose → recover → verify**. Stop conditions
(when *not* to retry) are spelled out where they matter — a botched
recovery on a live trading run can place duplicate orders.

### 4.1 IB / TWS connection lost mid-run

**Detect (logs):**

```
ERROR IBWrapper - ERR-EE Cannot invoke "...read..." because "this.m_dis" is null
ERROR IBWrapper - ERR-EE Connection reset
ERROR IBWrapper - ERR-EE Socket closed
```

**What the app does automatically:** `IBWrapper.reconnectIfNeeded()` /
`reconnect()` retry up to `MAX_RECONNECT_DEPTH = 3`; initial connect uses
`patientConnectTimeout = 15 min` and polls every `patienceStep = 1s`.
After max depth: `log.error("... Max reconnect depth reached, giving up")`
and the run aborts with whatever it had.

**Diagnose:**

1. Confirm TWS / IB Gateway is up: `lsof -nP -iTCP:4002 -sTCP:LISTEN` (IB Gateway paper) or `:7497` / `:7496` (TWS).
2. Inside TWS, re-enable API: Global Config → API → Settings → "Enable ActiveX and Socket Clients".
3. Check whether you're inside an IB nightly reset window (US: ~23:45–00:45 ET; extended on Sundays). If yes, wait.

**Recover — STOP-and-check before re-running:**

1. Inspect TWS → "Orders" and "Trades" tabs for any orders that *did* go in before the disconnect.
2. Inspect the most recent `logs/run_report.log` for `Placing IB order` lines.
3. **Do not re-run if any order is still live or partially filled.** Wait for it to fill or cancel, then re-run — the strategy will re-plan against the new account state. If unsure, set `DSTRADER_DONT_EXECUTE_ORDERS=1` for the first re-run to see what would be placed.

**Verify:** post-run email arrives without IBWrapper errors; TWS account
state matches the email's allocation snapshot.

### 4.2 Market closed / holiday sync stale

**Detect:** `MarketIsClosedException: "Today is a holiday: ..."`
or `"Outside trading hours"` thrown from
[`TradingHours`](../src/main/java/com/dotstar/dstrader/portfolio/utils/TradingHours.java);
or, conversely, the run executes on a day that's actually a holiday
because the cache is wrong.

**Architecture:** three-tier fallback in
[`HolidayManager`](../src/main/java/com/dotstar/dstrader/portfolio/utils/HolidayManager.java):

1. **API** — FamilyFund `GET /api/exchange_holidays/{exchange}/{year}` (which itself proxies Apptastic Trading Calendar at `http://trading-calendar:8080`).
2. **Local file** — `exchange_holidays.json` in the CWD if present; otherwise the classpath copy bundled in the jar.
3. **Generated NYSE holidays** — `HolidayDataGenerator` synthesizes the standard NYSE schedule for the requested year as a last-resort fallback.

Log line tells you which tier hit: `"Loaded holidays from API"` /
`"Loaded holidays from local file"` / `"Generated holidays for"`.
(Some older docs reference "hardcoded fallback" — that path was replaced
by `HolidayDataGenerator`.)

**Recover:**

```bash
# Force-refresh the local file from the API (FamilyFund must be reachable)
java -cp target/DSTrader.jar com.dotstar.dstrader.RefreshHolidays NYSE \
    "$(date +%Y)" "$(($(date +%Y) + 1))"

# If FamilyFund / trading-calendar is down, sync upstream first
docker exec familyfund php artisan holidays:sync NYSE "$(date +%Y)"
# Then re-run RefreshHolidays
```

**Bypass for one run** (use only when you've manually confirmed market state):

```bash
DSTRADER_DONT_VALIDATE_TRADING_HOURS=1 \
  java -jar target/DSTrader.jar ...
```

**Verify:** next run's log shows `"Loaded holidays from API"` (or
`"Loaded holidays from local file"` if API still down but CWD copy is now
current). Confirm the date in question is correctly classified by
running `RefreshHolidays` and `grep`-ing the resulting JSON.

More detail: [`HOLIDAY_MANAGEMENT_IMPLEMENTATION.md`](../HOLIDAY_MANAGEMENT_IMPLEMENTATION.md),
[`TRADING_CALENDAR_SETUP.md`](../TRADING_CALENDAR_SETUP.md).

### 4.3 Notification email fails to send

**Detect (logs):**

```
WARN  DailyRun - Failed to send HTML report, falling back to plain text: ...
<MessagingException stack trace, printed by sendReport>
```

(The plain-text fallback catches `MessagingException | IOException` and
prints the stack to stderr; there is no guaranteed `ERROR DailyRun -`
line for the mail failure itself.)

**Diagnose:**

```bash
# Confirm mail.properties is present and readable
ls -la mail.properties && grep -v password mail.properties

# Common cause: Gmail app-password rotated/expired
```

**Recover:** rotate / regenerate the Gmail app password (DSTrader uses an
app-specific password, not the account password — see [`SECRETS.md`](SECRETS.md)),
update `mail.properties`. **Stop condition:** the trading run itself is
*not* rolled back on mail failure — orders may already have been placed.
Do **not** re-run `DailyRun` just to get the email; instead, manually
inspect `logs/run_report.log` and TWS to confirm what happened, and
investigate why the email failed before the next scheduled slot.

**Verify:** send a test email by re-running with the same args inside a
non-trading window with `DSTRADER_DONT_EXECUTE_ORDERS=1`.

### 4.4 TWS API jar not in local Maven repo

**Detect (build):**
`Could not find artifact com.ib:twsapi:jar:10.19.03 in central`

**Recover:** install from your IB-distributed jar (or extract from a deployed `DSTrader.jar`):

```bash
mvn install:install-file -Dfile=/path/to/TwsApi.jar \
    -DgroupId=com.ib -DartifactId=twsapi -Dversion=10.19.03 -Dpackaging=jar
```

Full instructions in [`SETUP.md`](SETUP.md) §4.

**Verify:** `mvn dependency:resolve | grep twsapi` lists the artifact.

### 4.5 "PORTFOLIO IS TOO DISTANT FROM TARGET TOO SOON" warning

**Detect (logs / email):**

```
WARN  RunReport - PORTFOLIO IS TOO DISTANT FROM TARGET TOO SOON
       (rebalanced N days ago): <breakdown>
```

**Meaning:** drift exceeded the strategy's threshold sooner than the
configured cooldown allows (see `DailyRun.runDailyLoopAndSendEmail`).
This is informational, not a failure — the run continues. Investigate
manually if it recurs across multiple days: usually a sign that the
target weights in `portfolios/*.json` no longer match reality (corporate
action, manual deposit/withdrawal, stock split).

### 4.6 Per-portfolio crash doesn't sink the loop

`runDailyLoopAndSendEmail` catches per-portfolio exceptions and
`RunReport.loggedError(e)`s them, then continues to the next portfolio.
A failing portfolio shows up as an error email for *that* account only;
the others run to completion. Look at `[DSTrader][<runtime>] Error - <portfolio-name>`
subject lines to find the failed one. Re-run only that portfolio's JSON
(single-file mode) once you've fixed the cause; do not re-run the whole
loop without the stop-checks from §4.1.

---

## 5. Health-check checklist (post-run)

Run after each scheduled slot completes:

- [ ] `run_report.log` contains `"End of daily run"` as the last meaningful line.
- [ ] No `ERROR` lines from `IBWrapper` other than the known-noise list documented in the comment block at the top of `IBWrapper.error()` (`ERR-EE` socket / unsubscribe / "For input string" noise).
- [ ] Per-portfolio email arrived for each portfolio in `portfolios/*.json` (or, in API mode, each one returned by `TradePortfolio.getAllTradePortfolios()`).
- [ ] Orders shown in the email reconcile to what TWS / IB shows under "Trades" for the matching account.

---

## 6. Related docs

- [`SETUP.md`](SETUP.md) — local setup (JDK, TWS, properties files).
- [`SECRETS.md`](SECRETS.md) — what credentials exist and how to rotate.
- [`../CLAUDE.md`](../CLAUDE.md) — architecture overview + IB account list (until `AGENTS.md` lands via issue jdtogni78/dstrader#23).
- [`../HOLIDAY_MANAGEMENT_IMPLEMENTATION.md`](../HOLIDAY_MANAGEMENT_IMPLEMENTATION.md), [`../TRADING_CALENDAR_SETUP.md`](../TRADING_CALENDAR_SETUP.md) — holiday-sync deep dive.
- [`../EXCHANGE_HOLIDAY_DATA_SOURCES.md`](../EXCHANGE_HOLIDAY_DATA_SOURCES.md) — upstream holiday-data options.
- `dstrader-docker/CLAUDE.md` — container-level ops today; superseded by `dstrader-docker/docs/OPERATIONS.md` (issue jdtogni78/dstrader-docker#20) once written.
