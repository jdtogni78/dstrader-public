# AGENTS.md — DSTrader

> Root index for AI agents and humans. Topical docs live in
> [`docs/`](docs/README.md); this file is the front page.

## What this repo is

**DSTrader** is a Java/Maven portfolio rebalancer that connects to
**Interactive Brokers** (TWS / IB Gateway) and executes systematic trading
strategies on a daily cron. It computes target allocations against current
positions, builds an order plan, and submits it through the IB API.

- Production runtime is containerized in the sibling repo
  [`dstrader-docker`](https://github.com/jdtogni78/dstrader-docker).
- Position reporting and member-facing UI live in the
  [`FamilyFund`](https://github.com/jdtogni78/FamilyFund) Laravel app.
- This repo is the **Java engine**. Three IB accounts run against it:
  Dani Growth 1 (SimpleRebalance), Dani Growth 2 (LinearRegression),
  FamilyFund1 (SimpleRebalance). See [`docs/SETUP.md`](docs/SETUP.md) §9.

## Tech stack

| Layer | Version | Notes |
|---|---|---|
| Language | Java 21 | Lombok 1.18.34 fails on JDK 24+; pin with `JAVA_HOME=$(/usr/libexec/java_home -v 21) mvn …` |
| Build | Maven | See [`pom.xml`](pom.xml) |
| Broker API | `com.ib:twsapi:10.19.03` | **Not on Maven Central** — install from IB-distributed `TwsApi.jar` (see [`docs/SETUP.md`](docs/SETUP.md) §4) |
| Lombok | 1.18.34 | `@Getter` / `@Setter` / `@Builder` / `@SneakyThrows` used widely |
| Tests | TestNG | `@DataProvider` for parameterized tests |
| JSON | GSON | Custom `LocalDate` / `LocalDateTime` adapters in `portfolio.utils.json` |
| Logging | Log4j2 | Config in [`log4j2.xml`](log4j2.xml) |

## Commands

```bash
# Build
mvn clean compile
mvn clean package

# Run all tests
mvn test

# Single class / method
mvn test -Dtest=TestSimpleRebalanceStrategy
mvn test -Dtest=TestSimpleRebalanceStrategy#testRebalancePlan

# Run the daily job
#   <portfolio json|API> <runtime> [opt: <tws port>]
java -cp target/classes com.dotstar.dstrader.DailyRun portfolios/portfolio.json morning
java -cp target/classes com.dotstar.dstrader.DailyRun API morning
```

### Dry-run / safety env vars

| Variable | Effect |
|---|---|
| `DSTRADER_DONT_EXECUTE_ORDERS` | Compute the plan, do not place orders |
| `DSTRADER_DONT_RUN_STRATEGY` | Skip strategy execution entirely |
| `DSTRADER_DONT_VALIDATE_TRADING_HOURS` | Run outside market hours |
| `DSTRADER_DONT_UPDATE_ACCOUNT_AFTER_RUN` | Skip post-run account update |

Setting any of these in your shell makes a run side-effect-free against IB.

## Architecture (one screen)

```
DailyRun (entry point — src/main/java/com/dotstar/dstrader/DailyRun.java)
    → IBWrapper (IB API connection lifecycle)
    → PortfolioManager (orchestration)
        → Portfolio (state & config — portfolio.model)
        → AccountManager (accounts, cash, positions)
        → PriceUpdateManager (real-time prices)
        → BaseStrategy (trading logic — portfolio.orders) → Plan (orders)
        → OrderExecutor: IBOrderExecutor (live) | SimulatedOrderExecutor (sim)
```

### Key packages

- **`com.dotstar.dstrader`** — entry points (`DailyRun`, `AssetReportRun`,
  `RefreshHolidays`) and the IB wrapper (`IBWrapper`).
- **`portfolio.model`** — `Portfolio`, `StockInfo`, `StockOrder`, `Plan`,
  `RunState`.
- **`portfolio.orders`** — `BaseStrategy` (abstract, factory
  `getStrategy()`) and the concrete strategies: `SimpleRebalanceStrategy`,
  `LinearRegressionStrategy`, `EasyQuitterStrategy`. Order execution:
  `IBOrderExecutor` (live) and `SimulatedOrderExecutor` (backtesting).
- **`portfolio.history`** — price history + analysis: `HistoryManager`,
  `PriceCache`, `Simulator`.
- **`portfolio.exceptions`** — 19 domain-specific exception types.
- **`portfolio.utils`** — `PortfolioUtils`, `TradingHours`, `HolidayManager`,
  `HolidayAPIClient`, `SendMail`.

### Tests

Tests are split by execution context so they can be filtered by environment:

- `src/test/java/com/dotstar/dstrader/standalone/` — unit tests with mocks; no
  IB connection required, runs everywhere.
- `…/paper/` — requires an IB **paper** account + TWS.
- `…/live/` — runs against the **live** IB account; gate carefully.
- `…/familyfund_dev/` — development tests for FamilyFund-integrated features.

## Code style

- **Lombok-heavy.** Prefer `@Getter`/`@Setter`/`@Builder` over hand-written
  boilerplate. `@SneakyThrows` is used for IB-API checked exceptions that the
  surrounding code can't meaningfully handle.
- **Domain exceptions, not generics.** The 19 types in
  `portfolio.exceptions` cover the model surface — pick the specific one
  (`MarketIsClosedException`, `NoPriceException`, …) instead of
  `RuntimeException`.
- **No secrets in code or config that ships.** Credentials come from
  gitignored `mail.properties` / `familyfund.properties` and the
  `FF_API_TOKEN` env var. See [`docs/SECRETS.md`](docs/SECRETS.md).

## Configuration files

- `portfolios/*.json` — portfolio definitions (asset allocations, strategy
  settings); `portfolio.example.json` is the template.
- `mail.properties` — SMTP for notification emails. **Gitignored**; only
  `mail.properties.template` is tracked.
- `familyfund.properties` — endpoint config for the FamilyFund API. Token
  comes from `FF_API_TOKEN` env var, not the file.

## Security notes

- Vulnerability reports go through GitHub's **Report a vulnerability** button
  on the Security tab — **never** as a public issue. See
  [`SECURITY.md`](SECURITY.md).
- `.gitignore` blocks `*.pem`, `*.key`, `*.pgp`, `*.gpg`, `*.p12`, `*.pfx`,
  `*.jks`, `*.keystore`, `id_rsa`, `id_ed25519`, all `.env*` files,
  `mail.properties`, and `auto_login.properties`.
- Layered defenses: `.gitleaks.toml` + pre-commit / pre-push hooks
  (`bin/install-git-hooks.sh`) + the CI secret-scan workflow
  (`.github/workflows/security-scan.yml`).
- Production secrets are materialized at container start by `dstrader-docker`
  from SOPS+age-encrypted blobs — **no `.sops` ciphertext lives in this
  repo**. Operational runbooks are in the private `dstrader-secrets` repo.

## Things to avoid

- **Don't upgrade past JDK 21.** Lombok 1.18.34 hits
  `ExceptionInInitializerError: com.sun.tools.javac.code.TypeTag :: UNKNOWN`
  on JDK 24+. If you need a newer JDK as default, pin builds with
  `JAVA_HOME=$(/usr/libexec/java_home -v 21)`.
- **Don't run the live job without the dry-run env vars set** unless you mean
  it. `DSTRADER_DONT_EXECUTE_ORDERS=true` is the standard safety net during
  development.
- **Don't add a new dependency on `com.ib:twsapi` from a public repo** — IB
  does not publish to Maven Central. The local `~/.m2` install in
  [`docs/SETUP.md`](docs/SETUP.md) §4 is the only supported path.
- **Don't commit a populated `mail.properties` / `familyfund.properties` /
  `auto_login.properties`.** The gitleaks config + hooks should block this,
  but treat the files as radioactive.
- **Don't log credentials.** `SendMail` reads from `mail.properties` and
  should never echo the password into Log4j2 output.

## Project tracking

Work for this repo is tracked on the **Trading & Fund** GitHub Project board
(user-level project **#1**, shared with `dstrader-docker`, `dstrader_python`,
`DSTraderAnalysis`, `FamilyFund`).

- Board: <https://github.com/users/jdtogni78/projects/1>
- File + add to board:
  ```bash
  gh issue create --repo jdtogni78/dstrader --title "..." --body "..."
  gh project item-add 1 --owner jdtogni78 --url <ISSUE_URL>
  ```
- Quick board-only note: `gh project item-create 1 --owner jdtogni78 --title "..."`
- Open in browser: `gh project view 1 --owner jdtogni78 --web`

Full setup notes: `~/dev/GITHUB_PROJECTS.md`. Managing boards via CLI needs
the `project` token scope (`gh auth refresh -s project --hostname github.com`).

## Related repos

- **[`dstrader-docker`](https://github.com/jdtogni78/dstrader-docker)** —
  containerized prod runtime (DSTrader + TWS + FamilyFund + MariaDB) and
  the SOPS+age decrypt pipeline.
- **[`FamilyFund`](https://github.com/jdtogni78/FamilyFund)** — Laravel
  member portal + investment ledger + holiday sync API.
- **`dstrader-secrets`** (private) — operational runbooks for production
  secret rotation; no ciphertext in this Java repo.
