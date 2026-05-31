# DEVELOPMENT

Day-to-day dev workflow for DSTrader contributors and agents. Pairs with
[`SETUP.md`](SETUP.md) (one-time machine bootstrap) and
[`../CLAUDE.md`](../CLAUDE.md) (architecture pointer for AI agents — will be
superseded by root `AGENTS.md` once the scaffold ticket lands).

For the **why** behind these conventions (Lombok pin, test split, dry-run env
vars), see the linked source: this doc is the runbook, not the rationale.

---

## 1. Prerequisites

Required toolchain — versions are load-bearing, do not bump without testing.

| Tool | Version | Why pinned |
|---|---|---|
| **JDK** | **21** (Temurin/OpenJDK) | `pom.xml` `maven.compiler.source/target` is 21; Lombok 1.18.34 crashes on JDK 24+ (`UNKNOWN` TypeTag — see [`SETUP.md`](SETUP.md) §3) |
| **Maven** | 3.9+ | Tested with the Homebrew default |
| **TWS API jar** | `com.ib:twsapi:10.19.03` | IB-distributed, **not on Maven Central** — install manually (see below) |
| **gitleaks** | optional but recommended | Used by `.githooks/pre-commit` and `.githooks/pre-push`; falls back to Docker if not on `$PATH` |

Optional:

- **IntelliJ IDEA** — `DSTrader.iml` is committed (Maven module descriptor); `.idea/` is gitignored, so IntelliJ creates a fresh one on first import
- **Docker Desktop** — only needed if you rely on gitleaks via Docker or run the `dstrader-docker` containers

### One-time per clone

```bash
# Install IB TWS API into your local ~/.m2 (skipping this breaks compile)
mvn install:install-file -Dfile=/path/to/TwsApi.jar \
  -DgroupId=com.ib -DartifactId=twsapi -Dversion=10.19.03 -Dpackaging=jar

# Wire up the secret-scan git hooks (sets core.hooksPath -> .githooks)
bin/install-git-hooks.sh
```

### Environment

- `JAVA_HOME` — must point at JDK 21 when your shell default is newer (very
  common on a `brew install openjdk` machine). Used by both `mvn` builds and
  the runtime `java -cp …` invocations:
  `export JAVA_HOME=$(/usr/libexec/java_home -v 21)`
- **Runtime property files** at repo root (gitignored; templates in
  [`SETUP.md`](SETUP.md) §6 and `mail.properties.template`):
  - `mail.properties` — SMTP for notifications
  - `familyfund.properties` — endpoint + creds for the FamilyFund web app
- **Runtime env vars** consumed by main code:
  - `DSTRADER_DONT_*` — dry-run guards (see §4)
  - `FF_API_TOKEN` — bearer token used by
    `portfolio/utils/HTTPUtils.java` and `portfolio/utils/HolidayAPIClient.java`
    when posting to the FamilyFund API
  - `GAP_ALERT_THRESHOLD` — numeric threshold read by `AssetReportRun` for
    price-gap alerting; defaults are baked into the code

---

## 2. Build

```bash
mvn clean compile            # compile only (fastest feedback loop)
mvn clean package            # compile + tests + shaded uber-jar -> target/DSTrader.jar
mvn package -DskipTests      # skip tests when iterating on the build itself
```

Build details that matter (plugin IDs, not line numbers — line ranges drift):

- **Shaded uber-jar** — `maven-shade-plugin` bundles every dependency
  (`<includes><include>*:*</include></includes>`) — most importantly the
  locally-installed `com.ib:twsapi` — into `target/DSTrader.jar` so the prod
  container can run it without a separate TWS-API install. Main class:
  `com.dotstar.dstrader.DailyRun`. (`pom.xml` also lists a now-stale
  `com.ib:client` include; harmless because nothing resolves under that id.)
- **Multi-release manifest** — `maven-jar-plugin` sets `Multi-Release: true`
  to suppress Log4j2's reflection warning.
- **Git commit ID** — `git-commit-id-maven-plugin` injects build metadata at
  the `initialize` phase; consumed via a filtered `build-info.properties` in
  `src/main/resources/`.
- **Annotation processing** — Lombok is wired through `maven-compiler-plugin`'s
  `annotationProcessorPaths`; IntelliJ users must enable
  **Settings → Build → Compiler → Annotation Processors → Enable**.

---

## 3. Test

```bash
mvn test                                            # full suite
mvn test -Dtest=TestSimpleRebalanceStrategy         # one class
mvn test -Dtest=TestSimpleRebalanceStrategy#testRebalancePlan   # one method

# Standalone-only (no TWS required) — pattern, not a profile:
mvn test -Dtest='com.dotstar.dstrader.standalone.*'
```

### Test layout

Tests live under `src/test/java/com/dotstar/dstrader/`, split by **execution
context** (what external systems they need):

| Directory | Requires | Default in `mvn test`? |
|---|---|---|
| `standalone/` | nothing (mocks only) | yes |
| `paper/` | running IB Gateway / TWS on the paper port (7497) | yes — fails if TWS not up |
| `live/` | live IB account | yes — owner-only in practice |
| `familyfund_dev/` | local FamilyFund dev stack | yes |

**There is no Maven profile or Surefire `includes`/`excludes` filter that
segments these** — `mvn test` walks every `Test*` class on the classpath. To
run only standalone tests, pass `-Dtest='com.dotstar.dstrader.standalone.*'`
explicitly. `maven-surefire-plugin` is configured for serial execution
(`parallel=none`, `forkCount=1`, `reuseForks=true`) because TestNG suites
that touch the IB connection cannot run concurrently.

> **Convention vs reality:** `.github/PULL_REQUEST_TEMPLATE.md` says `mvn test`
> is "all standalone" — that's the *contributor expectation* (PRs must pass
> standalone), not what plain `mvn test` does. Use the standalone-only command
> above when you don't have TWS running, or expect IB-dependent tests to fail.

### Frameworks

- **TestNG 7.7.0** — `@Test`, `@DataProvider`, `@BeforeMethod`. No JUnit.
- **Mockito 5.14.2** (`-Dnet.bytebuddy.experimental=true` is set in Surefire's
  `argLine` to support recent JDKs).
- **SLF4J simple** for test logging (prod uses Log4j2 via `log4j2.xml`).

### Coverage (JaCoCo)

```bash
mvn test                                # auto-generates report at:
open target/site/jacoco/index.html
```

JaCoCo 0.8.11 attaches via `prepare-agent` and writes the report in the `test`
phase. The agent arg is interpolated into Surefire's `argLine` — if you
override `argLine` locally, **preserve `${jacoco.agent.argLine}`** or coverage
data will be empty.

Coverage targets and the per-class backlog live in
[`../COVERAGE_PLAN.md`](../COVERAGE_PLAN.md): goal is 70%+ line coverage per
class. `TestSmallClasses.java`, `TestExceptions.java`, and `TestJsonAdapters.java`
are the pattern for cheap fill-in tests.

### Manual / integration

End-to-end happy-path checks against a paper TWS instance are documented in
[`../MANUAL_INTEGRATION_TEST.md`](../MANUAL_INTEGRATION_TEST.md). Holiday-sync
specific coverage is in [`../TEST_COVERAGE_HOLIDAY_SYNC.md`](../TEST_COVERAGE_HOLIDAY_SYNC.md).

---

## 4. Run locally

Entry points: `DailyRun` (trading) and `AssetReportRun` (reporting); see
`src/main/java/com/dotstar/dstrader/`.

```bash
# After mvn package:
java -cp target/classes com.dotstar.dstrader.DailyRun portfolios/portfolio.json morning
java -cp target/classes com.dotstar.dstrader.DailyRun API           morning
```

Args: `<portfolio.json | "API"> <runtime> [tws-port]`. Default ports follow IB:
**7497 paper / 7496 live**.

### Safety env vars (dry-run guards)

Parsed with `Boolean.parseBoolean` (see `DailyRun.getEnvBoolean`), so **`true`
turns them on**; any other value (including `1`) is treated as `false`.

| Variable | Effect |
|---|---|
| `DSTRADER_DONT_EXECUTE_ORDERS=true` | Compute and log the plan, skip placing IB orders |
| `DSTRADER_DONT_RUN_STRATEGY=true` | Skip strategy execution entirely |
| `DSTRADER_DONT_VALIDATE_TRADING_HOURS=true` | Allow running outside `TradingHours` window |
| `DSTRADER_DONT_UPDATE_ACCOUNT_AFTER_RUN=true` | Skip post-run account refresh |

**Use `DSTRADER_DONT_EXECUTE_ORDERS=true` for any local run against a live
account.** Note this in the PR test plan when you change order-execution code.

---

## 5. IDE setup

The `DSTrader.iml` module descriptor is committed (so IntelliJ picks up the
Maven module on first open), but `.idea/` itself is gitignored — IntelliJ
generates a fresh per-user `.idea/` when you import the repo. The multi-repo
VS Code workspace `dstrader.code-workspace` is also committed. Open the repo
root as a Maven project; no extra import wizardry needed.

Watch-outs:

- **JDK** — IntelliJ may default to your latest installed JDK (e.g.
  `openjdk-23`) on first import. Set the project SDK to JDK 21
  (Project Structure → Project SDK) or the Lombok crash bites at rebuild
  time. CLI builds always use `JAVA_HOME`, so they're unaffected.
- **Lombok plugin** — install the JetBrains Lombok plugin and enable annotation
  processing or every `@Getter` field will resolve as red.
- **TWS API library** — IntelliJ resolves it from `~/.m2`. If you reinstall the
  TWS jar with new coordinates, re-link the library or invalidate caches.
- **Test resources** — `pom.xml` declares two test-resource roots: the
  conventional `src/test/resources/` (which exists) and a legacy `resources/`
  directory at the repo root (which **does not exist** in the current tree and
  is effectively dead config). Put new test resources under
  `src/test/resources/`. IntelliJ does not auto-copy them when running a single
  test from the gutter — run via Maven if the test needs them.

The VS Code workspace `dstrader.code-workspace` opens this repo alongside its
siblings (`dstrader_python`, `DSTraderAnalysis`, `FamilyFund`, `dstrader-docker`,
`laravel-generator`, `lara_sample`).

---

## 6. Lint / format conventions

There is **no enforced formatter or linter** in `pom.xml`. Conventions are
upheld by review and a few automated guards:

- **Java style** — IntelliJ's `Default` code style (no project-level style
  config is committed, since `.idea/` is gitignored). No checkstyle /
  spotless / google-java-format.
- **Lombok** — preferred over hand-written getters/setters/builders. `@SneakyThrows`
  is used in entry-point code paths where checked exceptions are noise.
- **Comments** — don't add comments that just describe what well-named code
  already says (per [`../CLAUDE.md`](../CLAUDE.md) and
  [`../CONTRIBUTING.md`](../CONTRIBUTING.md)).
- **Logging** — Log4j2 via `log4j2.xml`. Use SLF4J-style parameterized messages.
- **Tests** — prefer `@DataProvider`-driven TestNG cases over copy-pasted methods.
  Mock at package-protected seams rather than reaching for PowerMock.

### Automated guards

- **`.githooks/pre-commit`** — gitleaks scan of the staged tree; bypass with
  `SKIP_GITLEAKS=1 git commit ...` (discouraged).
- **`.githooks/pre-push`** — gitleaks scan of the outgoing commit range; catches
  secrets that were added then later deleted from HEAD.
- **`.github/workflows/security-scan.yml`** — same gitleaks rules in CI on PR,
  push to `main`, daily cron (10:17 UTC), and `workflow_dispatch`.
- **`.gitleaks.toml`** — allowlists `target/` and `out/` so build output isn't
  scanned.

Install the hooks once per clone:

```bash
bin/install-git-hooks.sh   # idempotent; sets core.hooksPath -> .githooks
```

---

## 7. Workflow & PR conventions

- **Branches** — short-lived feature branches off `main`; one logical change per PR.
- **Commit messages** — imperative subject, body explains *why*. Reference the
  tracking issue (`#NN`) when it exists.
- **PR template** — `.github/PULL_REQUEST_TEMPLATE.md` requires: summary,
  tracker link, test plan (which `mvn` invocations + paper/live note if order
  paths changed), risk + rollback.
- **Tracking** — work is tracked on the **Trading & Fund** GitHub Project board
  (user-level project [#1](https://github.com/users/jdtogni78/projects/1)),
  shared with `dstrader-docker`, `dstrader_python`, `DSTraderAnalysis`, and
  `FamilyFund`. CLI requires `gh auth refresh -s project` for the project scope.
- **Issue templates** — bug report + feature request live in
  `.github/ISSUE_TEMPLATE/`.

---

## 8. Related docs

- [`SETUP.md`](SETUP.md) — one-time Mac bootstrap (Homebrew, JDK, TWS install)
- [`SECRETS.md`](SECRETS.md) — what's a secret, where it lives, rotation
- [`../CONTRIBUTING.md`](../CONTRIBUTING.md) — contributor expectations (this
  doc is the *how*; CONTRIBUTING is the *social contract*)
- [`../SECURITY.md`](../SECURITY.md) — vulnerability reporting
- [`../COVERAGE_PLAN.md`](../COVERAGE_PLAN.md) — per-class coverage backlog
- [`../MANUAL_INTEGRATION_TEST.md`](../MANUAL_INTEGRATION_TEST.md) — paper-TWS
  smoke test
- [`../CLAUDE.md`](../CLAUDE.md) — architecture overview for AI agents (will
  become a pointer to `AGENTS.md` once the scaffold ticket lands)
