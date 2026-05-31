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

Memory-bank docs live under [`docs/`](docs/), with root `AGENTS.md` as the index (added by the [scaffold ticket](https://github.com/jdtogni78/dstrader/issues/23); link may be a stub until that lands). Update the relevant doc in the same PR as the code/config change — stale memory-bank entries are worse than missing ones. The memory-bank is the curated set below; **`docs/SETUP.md` and `docs/SECRETS.md` are historical/setup refs and are not part of it.** Concretely, update:

- `docs/ARCHITECTURE.md` when packages, execution flow, or external boundaries shift;
- `docs/DATABASE.md` when persisted state, schema, or migrations change;
- `docs/OPERATIONS.md` when a runbook, alert, env var, or operational procedure changes;
- `docs/DEVELOPMENT.md` when the build/test/run workflow changes;
- `docs/SECURITY.md` (memory-bank threat-model overview — distinct from root [`SECURITY.md`](SECURITY.md), which is the vulnerability-reporting policy, and `docs/SECRETS.md`, which is the secrets runbook) when threat model, secrets handling, or trust boundaries change;
- `docs/DOMAIN_GLOSSARY.md` when a new domain term enters the codebase;
- `docs/INTEGRATIONS.md` when a vendor or external API integration changes (IB TWS, FamilyFund, mail, etc.);
- `docs/DECISIONS.md` (ADR index) when an architecturally-significant choice is made — add a new ADR rather than rewriting history;
- the subsystem doc (`docs/SUBSYSTEM_*.md`) when its component's behavior or boundaries change.

Tick the **"Memory-bank docs"** box in the PR template (and name the file(s) you changed), or explicitly note **N/A** with a one-line reason (typo, dep bump, test-only change, or an internal refactor with no package-boundary, workflow, integration, data, or behavior change).

## Reporting bugs

Use the **Bug report** issue template. Include: Java version, IB TWS/Gateway version, OS, the portfolio JSON (redact account IDs), and relevant `logs/` output.

## Reporting vulnerabilities

**Do not file public issues for security bugs.** See [`SECURITY.md`](SECURITY.md).

## Code of conduct

By participating you agree to [`CODE_OF_CONDUCT.md`](CODE_OF_CONDUCT.md).

## License

By contributing you agree your contributions are licensed under the [MIT License](LICENSE).
