# DSTrader — Setup (Mac)

Java/Maven trading bot that connects to Interactive Brokers TWS. This doc covers a from-zero Mac setup.

Related repos: [FamilyFund](../../FamilyFund), [dstrader-docker](../../dstrader-docker), [fin-export](../../fin-export).

---

## 1. Mac base — once per machine

```bash
# Homebrew
/bin/bash -c "$(curl -fsSL https://raw.githubusercontent.com/Homebrew/install/HEAD/install.sh)"

# Claude desktop app
brew install --cask claude

# Claude Code CLI
brew install --cask claude-code   # or: npm i -g @anthropic-ai/claude-code
claude /login                     # sign in with claude.ai account

# GitHub CLI + auth
brew install gh
gh auth login                     # GitHub.com → HTTPS → login with browser
```

## 2. Clone

```bash
mkdir -p ~/dev && cd ~/dev
gh repo clone jdtogni78/dstrader
cd dstrader
```

## 3. Java toolchain

```bash
brew install openjdk@21 maven
sudo ln -sfn $(brew --prefix openjdk@21)/libexec/openjdk.jdk /Library/Java/JavaVirtualMachines/openjdk-21.jdk
```

> **Use JDK 21 — not a newer one.** The build targets Java 21 and pins Lombok 1.18.34,
> which fails to compile on JDK 24+ with `ExceptionInInitializerError: com.sun.tools.javac.code.TypeTag :: UNKNOWN`.
> Plain `brew install openjdk` pulls the latest JDK and hits exactly this. If a newer JDK
> is also your default (e.g. `mvn -v` shows 25/26), pin builds to 21:
> ```bash
> JAVA_HOME=$(/usr/libexec/java_home -v 21) mvn ...
> ```

> The original README references **JDK 1.6** for IntelliJ module settings — that's the historical IB API target. Modern OpenJDK works for `mvn` builds; only revisit 1.6 if you're attaching to IB's bundled JVM.

## 4. Interactive Brokers — TWS + API

1. Create an IB account (or log in): https://www.interactivebrokers.com
2. Download **Trader Workstation (TWS)** for Mac: https://www.interactivebrokers.com/en/trading/tws.php
3. Download the **TWS API source** (IB Gateway / TWS API): https://interactivebrokers.github.io/ — pick the version that matches `pom.xml` (currently **10.19.03**).
4. Build `TwsApi.jar` from the API source (`source/JavaClient` directory).
5. **Install it into your local Maven repo.** `pom.xml` declares `com.ib:twsapi:10.19.03` as a *normal* dependency (not a `systemPath`), and IB does not publish to Maven Central — so the build can only resolve it from your `~/.m2`:
   ```bash
   mvn install:install-file -Dfile=/path/to/TwsApi.jar \
     -DgroupId=com.ib -DartifactId=twsapi -Dversion=10.19.03 -Dpackaging=jar
   ```
   The `-Dversion` must match `pom.xml`. **Skipping this step makes a fresh clone fail to compile** — it's the one dependency not available from a public repo.
   > Quick local recovery if you can't rebuild from IB source but have a deployed
   > `DSTrader.jar` (it's a shaded uber-jar that bundles `com/ib/**` unrelocated):
   > extract those classes (`unzip DSTrader.jar 'com/ib/*'`), `jar` them up, and
   > `install:install-file` the result under the same coordinates.
6. In TWS → Edit → Global Configuration → API → Settings:
   - Enable **ActiveX and Socket Clients**
   - Default ports: 7497 (paper) / 7496 (live)
   - Add `127.0.0.1` to Trusted IPs
7. Enable data subscriptions on IB account (per README):
   - NYSE American, BATS, ARCA, IEX, and Regional Exchanges (Network B)
   - US Securities Snapshot and Futures Value Bundle (waived if monthly commissions ≥ $30)

## 5. IntelliJ (optional, recommended for Java dev)

```bash
brew install --cask intellij-idea-ce
```

* Open `~/dev/dstrader` as a Maven project
* Module Settings:
  * JDK: select your installed JDK (README mentions 1.6 — only needed for legacy IB attach scenarios)
  * Add `TwsApi.jar` as a library; **relink if it was added before installing the API**
  * Test Resources Directory: not auto-copied while running — manually copy if a test needs them

## 6. Configuration files

Create the two property files referenced by the runtime:

```bash
cp portfolios/portfolio.example.json portfolios/portfolio.json   # if an example exists; otherwise build from scratch
touch mail.properties familyfund.properties
```

`mail.properties` — SMTP for notifications. Minimum keys (see `SendMail` source for the full list):

```
mail.smtp.host=smtp.example.com
mail.smtp.port=587
mail.smtp.user=...
mail.smtp.password=...
mail.from=...
mail.to=...
```

`familyfund.properties` — endpoint + credentials for posting positions to FamilyFund.

## 7. Build & test

```bash
mvn clean compile
mvn clean package

mvn test                                            # all tests
mvn test -Dtest=TestSimpleRebalanceStrategy         # single class
mvn test -Dtest=TestSimpleRebalanceStrategy#testRebalancePlan
```

## 8. Run

```bash
# <portfolio json|API> <runtime> [opt: <tws port>]
java -cp target/classes com.dotstar.dstrader.DailyRun portfolios/portfolio.json morning
java -cp target/classes com.dotstar.dstrader.DailyRun API morning
```

Dry-run / safety env vars:

| Variable | Effect |
|---|---|
| `DSTRADER_DONT_EXECUTE_ORDERS` | Skip actually placing orders |
| `DSTRADER_DONT_RUN_STRATEGY` | Skip strategy execution |
| `DSTRADER_DONT_VALIDATE_TRADING_HOURS` | Allow running outside market hours |
| `DSTRADER_DONT_UPDATE_ACCOUNT_AFTER_RUN` | Skip post-run account update |

## 9. IB accounts in use

| Account ID | Name | Strategy |
|---|---|---|
| U0000003 | Dani Growth 1 | SimpleRebalance |
| U0000004 | Dani Growth 2 | LinearRegression |
| U0000005  | FamilyFund1 | SimpleRebalance |

## 10. Credentials checklist (what you need before running)

- [ ] IB account login (TWS GUI login)
- [ ] IB data subscriptions enabled (Network B + Snapshot bundle)
- [ ] `TwsApi.jar` built and on disk
- [ ] SMTP credentials in `mail.properties`
- [ ] FamilyFund API endpoint + creds in `familyfund.properties`

> **No secrets in this repo.** Property files are gitignored.

---

## Related

- Deploy to prod server: see [dstrader-docker/docs/SETUP.md](../../dstrader-docker/docs/SETUP.md)
- Position sync from banks → FamilyFund: see [fin-export/docs/SETUP.md](../../fin-export/docs/SETUP.md)
- FamilyFund webapp: see [FamilyFund/docs/SETUP.md](../../FamilyFund/docs/SETUP.md)
