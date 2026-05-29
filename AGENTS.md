# AGENTS.md — DSTrader

> Root index for AI agents and humans. Follows the [AGENTS.md](https://agents.md)
> convention: project overview, exact commands, code style, security notes,
> things to avoid, and a `docs/` index. This file is the entry point — start here.

## Project overview

DSTrader is a Java/Maven portfolio rebalancer that connects to **Interactive Brokers
(TWS / IB Gateway)** to execute systematic trading strategies on a daily cron. It
loads portfolio definitions from `portfolios/*.json`, queries IB for cash/positions,
computes a target plan, and either submits orders to IB or runs in simulator mode.
In production it ships as a shaded uber-jar (`target/DSTrader.jar`) inside the
containers defined by [`dstrader-docker`](https://github.com/jdtogni78/dstrader-docker);
locally it runs straight from `java -cp target/classes …`.

## Tech stack (with versions — see [`pom.xml`](pom.xml))

Headline picks (full list, including plugin versions, is in [`pom.xml`](pom.xml)):

| Layer            | Choice                                          | Version          |
| ---------------- | ----------------------------------------------- | ---------------- |
| Language / JDK   | Java (source/target)                            | **21**           |
| Build            | Maven (shade + git-commit-id + jacoco)          | n/a              |
| Broker SDK       | `com.ib:twsapi` (Interactive Brokers)           | 10.19.03         |
| Codegen          | Lombok                                          | 1.18.34          |
| JSON             | Gson / `org.json`                               | 2.10.1 / 20240303 |
| Math             | commons-math3                                   | 3.6.1            |
| Charts           | JFreeChart                                      | 1.5.4            |
| HTTP             | Apache HttpClient                               | 4.5.14           |
| CSV / IO         | commons-csv / commons-io                        | 1.10.0 / 2.18.0  |
| Mail             | `javax.mail`                                    | 1.4.7            |
| Logging          | Log4j2 (config: [`log4j2.xml`](log4j2.xml)) + slf4j-simple (test) | 2.20.0 / 2.0.5 |
| Annotations      | JetBrains annotations                           | 24.0.1           |
| Tests            | TestNG + Mockito                                | 7.7.0 / 5.14.2   |
| Build plugins    | maven-compiler / shade / surefire / jacoco      | 3.13.0 / 3.5.1 / 2.15 / 0.8.11 |

> **Pin JDK 21.** Newer JDKs (24+) crash Lombok 1.18.34 with
> `ExceptionInInitializerError: TypeTag :: UNKNOWN`. If your default is newer,
> run `JAVA_HOME=$(/usr/libexec/java_home -v 21) mvn …`. Full setup notes:
> [`docs/SETUP.md`](docs/SETUP.md).

## Setup / build / test / run — exact commands

### One-time setup

```bash
brew install openjdk@21 maven
# Install the IB TWS API jar into the local Maven repo (NOT on Maven Central):
mvn install:install-file -Dfile=/path/to/TwsApi.jar \
  -DgroupId=com.ib -DartifactId=twsapi -Dversion=10.19.03 -Dpackaging=jar
# Property files:
#   - mail.properties is gitignored — start from the tracked template.
cp mail.properties.template mail.properties   # then fill in SMTP creds
#   - familyfund.properties IS tracked (endpoint URLs only — no secret).
#     The API token belongs in the FF_API_TOKEN env var, NOT in this file.
export FF_API_TOKEN='<dev-token-from-FamilyFund>'
# Optional: install git hooks (gitleaks pre-commit/pre-push):
bin/install-git-hooks.sh
```

Full step-by-step: [`docs/SETUP.md`](docs/SETUP.md). Secrets layout: [`docs/SECRETS.md`](docs/SECRETS.md).

### Build

```bash
mvn clean compile            # compile only
mvn clean package            # builds shaded target/DSTrader.jar (main: DailyRun)
```

### Test

```bash
mvn test                                            # all tests (uses jacoco)
mvn test -Dtest=TestSimpleRebalanceStrategy         # one class
mvn test -Dtest=TestSimpleRebalanceStrategy#testRebalancePlan
```

Test layout (by execution context — see [`CONTRIBUTING.md`](CONTRIBUTING.md)):

| Directory                            | Requires                        |
| ------------------------------------ | ------------------------------- |
| `src/test/java/…/standalone/`        | nothing — runs in CI            |
| `src/test/java/…/paper/`             | IB paper account + TWS/Gateway  |
| `src/test/java/…/live/`              | IB live account                 |
| `src/test/java/…/familyfund_dev/`    | FamilyFund dev stack            |

### Run

```bash
# <portfolio json|API> <runtime> [opt: <tws port>]
java -cp target/classes com.dotstar.dstrader.DailyRun portfolios/portfolio.json morning
java -cp target/classes com.dotstar.dstrader.DailyRun API morning
# Production: java -jar target/DSTrader.jar …  (shaded uber-jar)
```

### Dry-run / safety env vars

| Variable                                  | Effect                                      |
| ----------------------------------------- | ------------------------------------------- |
| `DSTRADER_DONT_EXECUTE_ORDERS`            | Compute the plan but do not submit orders   |
| `DSTRADER_DONT_RUN_STRATEGY`              | Skip strategy execution entirely            |
| `DSTRADER_DONT_VALIDATE_TRADING_HOURS`    | Allow running outside market hours          |
| `DSTRADER_DONT_UPDATE_ACCOUNT_AFTER_RUN`  | Skip post-run account update                |

## Code layout (high-level)

```
src/main/java/com/dotstar/dstrader/
  DailyRun.java            ← main entry point
  AssetReportRun.java      ← second entry point (asset reports)
  IBWrapper.java           ← IB API connection wrapper
  RefreshHolidays.java     ← holiday-sync entry
  portfolio/
    PortfolioManager.java  ← orchestration
    AccountManager.java    ← cash, positions, account state
    PriceUpdateManager.java← real-time prices
    model/                 ← Portfolio, StockInfo, StockOrder, Plan, RunState, …
    orders/                ← BaseStrategy + Simple/LinearRegression/EasyQuitter
                             + IBOrderExecutor / SimulatedOrderExecutor
    history/               ← HistoryManager, PriceCache, Simulator, charts
    report/                ← email + HTML report builders
    setup_api/             ← portfolio-setup HTTP client (TradePortfolio)
    utils/                 ← TradingHours, SendMail, PortfolioUtils, HTTPUtils
    exceptions/            ← 19 domain exceptions
portfolios/                ← tracked sample/redacted portfolio JSONs; do NOT add
                             private real-account configs (use a separate path
                             or keep them on disk only)
```

### IB accounts in use

| Account ID | Name          | Strategy         |
| ---------- | ------------- | ---------------- |
| U0000003   | Dani Growth 1 | SimpleRebalance  |
| U0000004   | Dani Growth 2 | LinearRegression |
| U0000005   | FamilyFund1   | SimpleRebalance  |

## Code style

- **Lombok-first.** `@Getter`/`@Setter`/`@Builder`/`@SneakyThrows` used pervasively;
  don't write hand-rolled boilerplate equivalents.
- **No comments that just describe what well-named code already says.** Comments
  document *why*, not *what*.
- **TestNG `@DataProvider`** for parameterized tests; Mockito for collaborators.
- **Custom JSON adapters** for `LocalDate`/`LocalDateTime` (see
  `portfolio.utils.json`) — don't bypass Gson with raw `Date`.
- **One logical change per PR.** Link the tracking issue.
  See [`CONTRIBUTING.md`](CONTRIBUTING.md).

## Security notes

- **No secrets in this repo.** `mail.properties`, `auto_login.properties`,
  `.env*`, `*.pem`, `*.key`, `*.jks`, `*.pgp`, `*.gpg`, and DB dumps are all
  blocked by `.gitignore` + `.gitleaks.toml`. The tracked
  `familyfund.properties` holds **endpoint URLs only** — its API token must
  come from the `FF_API_TOKEN` env var, never from the file.
  Tracked `portfolios/*.json` files use placeholder/redacted account IDs
  (`acct1`, `DU0000001`, etc.) — live account IDs do not belong in git.
- **Layered defense:** pre-commit + pre-push `gitleaks` hooks (install via
  `bin/install-git-hooks.sh`) and the CI workflow
  [`.github/workflows/security-scan.yml`](.github/workflows/security-scan.yml).
  Do **not** bypass with `SKIP_GITLEAKS=1` except in genuine emergencies.
- **Prod secrets are SOPS+age-encrypted** in `dstrader-docker`; materialized at
  container start. Details: [`docs/SECRETS.md`](docs/SECRETS.md), [`SECURITY.md`](SECURITY.md).
- **Vulnerability reports:** use GitHub's private *Report a vulnerability* button —
  never file public issues for security bugs.

## Things to avoid

- Running with a JDK newer than 21 (breaks Lombok — see Tech Stack).
- Running orders *anywhere* without first verifying dry-run env vars are unset
  intentionally — `DSTRADER_DONT_EXECUTE_ORDERS` exists for a reason.
- Committing real `mail.properties`, an `FF_API_TOKEN`-bearing version of
  `familyfund.properties`, or live-account-ID `portfolios/*.json`. The tracked
  surface is: `mail.properties.template`, the no-token-in-file
  `familyfund.properties`, and placeholder-account JSONs.
- Adding new top-level Maven dependencies without raising it first.
- Bypassing the surefire `<parallel>none</parallel>` setting (the IB API tests
  are not thread-safe — see [`pom.xml`](pom.xml) `maven-surefire-plugin`).
- Editing `CLAUDE.md` with content — it's a thin pointer to this file.

## docs/ index (memory bank)

The `docs/` tree is this repo's memory bank. As of the initial scaffold, only
[`docs/SETUP.md`](docs/SETUP.md), [`docs/SECRETS.md`](docs/SECRETS.md), and the
topical operational docs below exist. The other arc42/C4-style docs
(ARCHITECTURE, DATABASE, OPERATIONS, DEVELOPMENT, SECURITY, DOMAIN_GLOSSARY,
INTEGRATIONS, DECISIONS, subsystems) are stubbed by separate sibling tickets
and will be added as `docs/<NAME>.md` files.

| Doc                                                                                    | Summary                                                                                   |
| -------------------------------------------------------------------------------------- | ----------------------------------------------------------------------------------------- |
| [`docs/README.md`](docs/README.md)                                                     | Memory-bank index with one-line summaries (this table, expanded).                          |
| [`docs/SETUP.md`](docs/SETUP.md)                                                       | From-zero Mac setup: JDK 21, Maven, TWS API local install, property files, build/test/run. |
| [`docs/SECURITY.md`](docs/SECURITY.md)                                                 | Consolidated security topic: secret surface, STRIDE + OWASP mapping, layered controls, logging hygiene. |
| [`docs/SECRETS.md`](docs/SECRETS.md)                                                   | Thin pointer to `docs/SECURITY.md`; per-field quick-reference for `mail.properties` + `FF_API_TOKEN`.   |
| [`docs/COVERAGE_PLAN.md`](docs/COVERAGE_PLAN.md)                                       | Class-by-class plan to lift test coverage to 70% line.                                     |
| [`docs/EXCHANGE_HOLIDAY_DATA_SOURCES.md`](docs/EXCHANGE_HOLIDAY_DATA_SOURCES.md)       | Survey of exchange-holiday data sources + the chosen Apptastic self-hosted approach.       |
| [`docs/HOLIDAY_MANAGEMENT_IMPLEMENTATION.md`](docs/HOLIDAY_MANAGEMENT_IMPLEMENTATION.md) | DB-backed holiday system with three-tier fallback; FamilyFund + DSTrader components.    |
| [`docs/TRADING_CALENDAR_SETUP.md`](docs/TRADING_CALENDAR_SETUP.md)                     | How to stand up the self-hosted Trading Calendar API in Docker.                            |
| [`docs/MANUAL_INTEGRATION_TEST.md`](docs/MANUAL_INTEGRATION_TEST.md)                   | End-to-end manual test of the holiday sync path (FamilyFund → DSTrader).                   |
| [`docs/TEST_COVERAGE_HOLIDAY_SYNC.md`](docs/TEST_COVERAGE_HOLIDAY_SYNC.md)             | Test inventory for the holiday-sync subsystem (Java + PHP/Laravel sides).                  |
| [`docs/Investments.md`](docs/Investments.md)                                           | Long-form Family Fund investment thesis / philosophy (background).                         |
| [`docs/ISSUES_20260102.md`](docs/ISSUES_20260102.md)                                   | Snapshot of issues discovered in the 2026-01-02 daily-run log (dated triage notes).        |

Repo-root docs that intentionally stay at the top level (GitHub-convention files):

| File                                                                       | Role                                                  |
| -------------------------------------------------------------------------- | ----------------------------------------------------- |
| [`README.md`](README.md)                                                   | Public landing page.                                  |
| [`CONTRIBUTING.md`](CONTRIBUTING.md)                                       | PR / test conventions.                                |
| [`SECURITY.md`](SECURITY.md)                                               | Vulnerability reporting + layered-defense overview.    |
| [`LICENSE`](LICENSE)                                                       | MIT.                                                  |
| [`.github/PULL_REQUEST_TEMPLATE.md`](.github/PULL_REQUEST_TEMPLATE.md)     | PR template (memory-bank hygiene checkbox lives here).|
| [`CLAUDE.md`](CLAUDE.md)                                                   | Thin pointer to this AGENTS.md.                       |

## Project tracking

Work for this repo is tracked on the **Trading & Fund** GitHub Project board —
user-level project **#1**, shared with `dstrader-docker`, `dstrader_python`,
`DSTraderAnalysis`, `FamilyFund`.

- Board: <https://github.com/users/jdtogni78/projects/1>
- Add: `gh issue create --repo jdtogni78/dstrader …` then
  `gh project item-add 1 --owner jdtogni78 --url <ISSUE_URL>`.
- Open in browser: `gh project view 1 --owner jdtogni78 --web`.
