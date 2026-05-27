# DSTrader

[![License: MIT](https://img.shields.io/badge/License-MIT-yellow.svg)](LICENSE)

DSTrader is a Java/Maven portfolio rebalancer that integrates with [Interactive Brokers](https://www.interactivebrokers.com/) (TWS / IB Gateway) to execute systematic trading strategies. It runs as a daily cron job, computes target allocations, and submits orders through the IB API.

In production it is containerized and orchestrated via `dstrader-docker`; for local development it runs straight from `java -cp target/classes …`.

## Strategies

- **SimpleRebalance** — drift-based threshold rebalancing against target weights
- **LinearRegression** — momentum overlay using rolling-window linear regression
- **EasyQuitter** — exit-on-drawdown variant

See [`portfolio.orders`](src/main/java/com/dotstar/dstrader/portfolio/orders) and the architecture overview in [`CLAUDE.md`](CLAUDE.md).

## Quick start

```bash
mvn clean package
java -cp target/classes com.dotstar.dstrader.DailyRun portfolios/portfolio.json morning
```

Full setup (JDK toolchain, TWS API local-Maven install, `mail.properties`, dry-run env vars) is in [`docs/SETUP.md`](docs/SETUP.md). Secrets handling is in [`docs/SECRETS.md`](docs/SECRETS.md).

### Dry-run env vars

| Variable | Effect |
|---|---|
| `DSTRADER_DONT_EXECUTE_ORDERS` | Compute the plan but do not place orders |
| `DSTRADER_DONT_RUN_STRATEGY` | Skip strategy execution entirely |
| `DSTRADER_DONT_VALIDATE_TRADING_HOURS` | Run outside market hours |
| `DSTRADER_DONT_UPDATE_ACCOUNT_AFTER_RUN` | Skip post-run account update |

## Tests

```bash
mvn test                                      # all tests
mvn test -Dtest=TestSimpleRebalanceStrategy   # one class
```

Tests are split by execution context: `standalone/` (no IB connection — runs everywhere), `paper/` (requires IB paper account), `live/` (requires live IB account).

## Related repos

- **`dstrader-docker`** — containerized prod runtime (DSTrader + TWS + FamilyFund + MariaDB)
- **`FamilyFund`** — web app companion (member portal + investment ledger)
- **`dstrader-aws`** — AWS deployment glue

## Security

Vulnerabilities → use GitHub's **Report a vulnerability** button on the Security tab. Do not file public issues. See [`SECURITY.md`](SECURITY.md).

## Contributing

See [`CONTRIBUTING.md`](CONTRIBUTING.md) and [`CODE_OF_CONDUCT.md`](CODE_OF_CONDUCT.md).

## License

MIT — see [`LICENSE`](LICENSE).
