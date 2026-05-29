# 0003 — Interactive Brokers via local TWS / IB Gateway only

- **Status:** Accepted
- **Date:** 2026-05-29 (back-filled — code in force since
  `IBWrapper`'s introduction)
- **Deciders:** repo owner (`jdtogni78`)
- **Tags:** broker, integrations, security

## Context

DSTrader needs a brokerage to (a) push real orders, (b) read live cash and
position state, and (c) get market-data quotes during the strategy run.
Interactive Brokers is the broker of record — chosen for breadth of
instruments, the published API, and the operator's pre-existing accounts
(see [Accounts table](../../AGENTS.md#ib-accounts-in-use)).

IB exposes its API in two essentially equivalent forms:

1. **Local Trader Workstation (TWS) / IB Gateway** — a desktop app that
   logs into the IB user account and exposes a localhost socket. The
   client (DSTrader) connects to that socket and never sees IB's password
   or 2FA flow.
2. **Direct internet endpoints** — IB's Client Portal Gateway plus the
   newer REST surface; require the client to hold credentials and handle
   2FA / session refresh.

The choice has ripple effects: deployability, security surface, error
modes (TWS auto-logout vs HTTP session expiry), test ergonomics, and what
secrets this repo carries.

## Decision

DSTrader connects **only** to a local TWS or IB Gateway process at
`127.0.0.1:<port>`. The host is hard-coded
([`IBWrapper.java:116`](../../src/main/java/com/dotstar/dstrader/IBWrapper.java) —
`String host = "127.0.0.1";`); the port is configurable as the third
CLI arg to `DailyRun` and defaults to `4002` (IB Gateway paper). The
`tws_live_port = 7497` constant
([`IBWrapper.java:57`](../../src/main/java/com/dotstar/dstrader/IBWrapper.java))
is **misnamed** — per IB convention 7497 is TWS *paper*, 7496 is TWS
*live*; IB Gateway uses 4002 (paper) / 4001 (live). Always pass the port
explicitly when running anything other than IB Gateway paper. See
[`docs/INTEGRATIONS.md`](../INTEGRATIONS.md) §1 "Ports".

The wire library is `com.ib:twsapi:10.19.03`, vendor-distributed and
installed into the local Maven repo per [`docs/SETUP.md`](../SETUP.md) §
"twsapi install" — **not on Maven Central**.

Auth model: the IB password lives inside TWS / IB Gateway, not in
DSTrader. TWS holds the IB session; DSTrader holds only a client-ID
integer ([`IBWrapper.java:102-105`](../../src/main/java/com/dotstar/dstrader/IBWrapper.java))
plus an account ID (`U0000003` / `U0000004` / `U0000005`) it uses in
`reqAccountUpdates` calls.

Reliability: `IBWrapper.patientlyConnect()` retries the local connect
every 1 s for up to 15 min before throwing `ConnectionException`
([`IBWrapper.java:67-68, :920-935`](../../src/main/java/com/dotstar/dstrader/IBWrapper.java)).
On TWS-side error codes 502 / 504 / 513 the wrapper reconnects bounded by
`retries = 3` and `MAX_RECONNECT_DEPTH = 3`
([`IBWrapper.java:268-342`](../../src/main/java/com/dotstar/dstrader/IBWrapper.java)).

## Consequences

- **Smaller secret surface.** This repo carries **no IB credentials** —
  [`docs/SECURITY.md`](../SECURITY.md) "Secret surface" — which is why
  it can be public-released ahead of full prod-side rotation work.
- **TWS / IB Gateway must be logged in *before* DSTrader runs.** The
  patient-connect loop will not log you in; for headless production the
  `dstrader-docker` stack runs an autologin helper out-of-process (see
  [`docs/INTEGRATIONS.md`](../INTEGRATIONS.md) §1 "TWS prerequisites").
- **No DSTrader-side 2FA handling.** IB's web 2FA happens inside the TWS
  GUI session; DSTrader is downstream of it.
- **Local-only TCP.** Listening only on `127.0.0.1` (TWS API setting:
  "Trusted IP = 127.0.0.1") means no inbound external attack surface
  against the API socket from this code path. Remote-TWS — a
  not-localhost host — would require a `host` parameter and a re-audit
  of "no inbound HTTP listener" assumptions throughout the codebase.
- **Test tiering** — tests that need a real socket (`paper/`, `live/`)
  are isolated from the `standalone/` CI tier; see
  [`AGENTS.md`](../../AGENTS.md) "Test" section.
- **Vendor jar drift** — the `TwsApi.jar` installed locally must match
  the `pom.xml` version (`10.19.03`,
  [`pom.xml:22-24`](../../pom.xml)); a silent version drift will break
  Lombok-on-JDK-21-style at link time.

## Alternatives considered

- **IB Client Portal Gateway (REST).** Pushes the credentials and 2FA
  flow into this repo, doubling the secret surface — and the API shape
  is newer / less mature than the TWS API. Not worth the swap for a
  single-operator deployment.
- **Direct internet REST.** Same secret-surface problem; also loses the
  "TWS holds the session" property that makes our reconnect logic simple.
- **A third-party broker abstraction (e.g. CCXT-style).** Adds a
  dependency layer and forecloses IB-specific features (`whatIf`
  margin pre-trade, `marketDataType` walk, the `Cryptocurrency` parse
  warning we explicitly tolerate). Single broker, single layer.

## References

- [`docs/ARCHITECTURE.md`](../ARCHITECTURE.md) §1, §4 — context diagram
  and the trade sequence.
- [`docs/INTEGRATIONS.md`](../INTEGRATIONS.md) §1 — protocol-level view
  of the TWS adapter.
- [`docs/SETUP.md`](../SETUP.md) §"twsapi install" — how to install the
  vendor jar.
- [`docs/SECURITY.md`](../SECURITY.md) — why DSTrader holding no IB
  credentials matters for the secret surface.
