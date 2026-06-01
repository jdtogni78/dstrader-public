# Contributing to DSTrader

Thanks for your interest. DSTrader is a working trading bot run by its author — contributions are welcome, but expect a high bar on correctness (orders go to a real broker) and discussion before non-trivial changes.

## Before you start

For anything beyond a typo or dependency bump, **open an issue first** to discuss the change. Work is tracked on the [Trading & Fund GitHub Project](https://github.com/users/jdtogni78/projects/1) shared with `dstrader-docker`, `dstrader_python`, `DSTraderAnalysis`, and `FamilyFund`.

Read [`CLAUDE.md`](CLAUDE.md) for the architecture overview, package layout, and IB account conventions.

## Build & test

Requires **JDK 21** (newer JDKs trip a Lombok 1.18.34 compile bug — see [`docs/SETUP.md`](docs/SETUP.md)) and Maven.

```bash
mvn clean compile                              # build
mvn clean package                              # build + jar
mvn test                                       # all tests
mvn test -Dtest=TestSimpleRebalanceStrategy    # one class
mvn test -Dtest=TestSimpleRebalanceStrategy#testRebalancePlan
```

The Interactive Brokers TWS API jar is not on Maven Central; install it into your local Maven repo per [`docs/SETUP.md`](docs/SETUP.md) §"twsapi install".

## Test layout

| Directory | Requires | When to run |
|---|---|---|
| `src/test/java/.../standalone/` | nothing | Always; runs in CI |
| `src/test/java/.../paper/` | IB paper account + TWS/Gateway | When touching order-execution code |
| `src/test/java/.../live/` | IB live account | Rarely — owner only |
| `src/test/java/.../familyfund_dev/` | FamilyFund dev stack | When touching the FamilyFund integration |

PRs must pass `standalone/`. Paper/live results should be reported in the PR body if relevant.

## PR conventions

- One logical change per PR. Link the tracking issue.
- Use the PR template — at minimum: summary, tracker link, test plan, risk.
- Don't add comments that just describe what well-named code already says. See [`CLAUDE.md`](CLAUDE.md).
- Don't introduce new top-level dependencies without raising it first.

## Memory-bank updates

Update relevant `docs/` files in the same PR; see the PR template checklist.

## Reporting bugs

Use the **Bug report** issue template. Include: Java version, IB TWS/Gateway version, OS, the portfolio JSON (redact account IDs), and relevant `logs/` output.

## Reporting vulnerabilities

**Do not file public issues for security bugs.** See [`SECURITY.md`](SECURITY.md).

## Code of conduct

By participating you agree to [`CODE_OF_CONDUCT.md`](CODE_OF_CONDUCT.md).

## License

By contributing you agree your contributions are licensed under the [MIT License](LICENSE).
