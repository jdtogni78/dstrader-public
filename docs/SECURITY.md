# DSTrader — Security

Threat model, secrets handling, and the layered controls that keep credentials and broker access out of the repo and the logs. This is the consolidated landing page for security topics — the root `SECURITY.md` is kept as the conventional GitHub vulnerability-reporting entry point, and `docs/SECRETS.md` is retained as a thin pointer for backward compatibility.

> Reporting a vulnerability: use GitHub private vulnerability reporting on the
> [Security tab](https://github.com/jdtogni78/dstrader/security) — see root `SECURITY.md` for the policy. Acknowledgement within 7 days; fix timelines are best-effort.

## Secret surface

DSTrader's direct secret surface is small. Three consumers:

| Secret | File / env | Used by | Required for |
|---|---|---|---|
| SMTP credentials | `mail.properties` | `portfolio.utils.SendMail` (loaded in the constructor, `SendMail.java`) | Daily-run / asset-report email notifications |
| FamilyFund API token | `FF_API_TOKEN` env var (fallback: `familyfund.api_token` in `familyfund.properties`) | `HTTPUtils#authToken` (`portfolio.utils.HTTPUtils`), `HolidayAPIClient#authToken` (`portfolio.utils.HolidayAPIClient`) | Bearer auth against the FamilyFund Sanctum-protected `/api/*` surface |
| IB broker credentials | TWS GUI session (held by IB Trader Workstation / IB Gateway process) | `IBWrapper#connect` connects to `127.0.0.1:<port>` only (host hardcoded in `IBWrapper.java`) | Order placement, market data, account queries |

Notes:

- DSTrader itself never sees the IB password. TWS/IB Gateway holds the login; DSTrader connects to the local TWS socket on `127.0.0.1` (the alternative `jts.host` system-property branch is commented out — if it is re-enabled, this assumption must be revisited). Headless TWS auto-login (a separate concern) lives in `dstrader-docker`, not this repo, and its config files are listed below as "never commit".
- `portfolios/*.json`, `log4j2.xml`, `familyfund.properties` (URLs only), and `pom.xml` hold no secrets.

## Dev vs prod handling

### Dev / pre-prod

```sh
cp mail.properties.template mail.properties     # fill in SMTP creds
export FF_API_TOKEN='<dev token from FamilyFund>' # for FF integration
```

`mail.properties` and any non-template `auto_login.properties*` are git-ignored (see `.gitignore`). `mail.properties.template` is tracked because it was added before the `mail.properties.*` rule landed — there is no explicit `!mail.properties.template` negation, so a fresh `git add mail.properties.template` on a new clone would be silently ignored; treat the existing tracked copy as the source of truth.

`mail.properties` fields **as required by `SendMail#getGMailSession` in `SendMail.java`**:

| Key | In template? | Notes |
|---|---|---|
| `mail.from` | yes | "From" address on notification emails |
| `mail.smtp.user` | yes | SMTP auth username |
| `mail.smtp.password` | yes | SMTP auth password (use an app-specific password for Gmail) |
| `mail.smtp.host` | no — add by hand | SMTP server; required (NPE on connect if missing) |
| `mail.smtp.port` | no — add by hand | Submission port (e.g. 587 for STARTTLS) |

STARTTLS and `mail.smtp.auth=true` are set in code (`SendMail#getGMailSession`); only the keys above are externalized. TODO(verify): consider extending `mail.properties.template` to include the two host/port keys to remove the trap.

The `familyfund.api_token=` line in `familyfund.properties` must stay blank — the env var is the source of truth. `HTTPUtils#authToken` and `HolidayAPIClient#authToken` both prefer `FF_API_TOKEN` and fall back to the properties file only if the env var is unset.

### Prod

Plaintext `mail.properties` is materialized **at container start** by `dstrader-docker` from a SOPS+age-encrypted blob (`secrets/<runtime>/mail.properties.sops`). `FF_API_TOKEN` is injected as an env var from the same SOPS-decrypted bundle. The Java app reads the materialized file / env var via the same code path as dev — no prod-only branch.

**No `.sops` ciphertext lives in this Java repo.** Source of truth for encrypted material is `jdtogni78/dstrader-docker`; the deploy runbook and key-custody notes live in the private `jdtogni78/dstrader-secrets` repo.

```mermaid
flowchart LR
  age[age key on prod host] --> sops[SOPS decrypt at container start]
  blob[mail.properties.sops<br/>in dstrader-docker] --> sops
  sops --> mp[mail.properties on disk]
  sops --> env[FF_API_TOKEN env var]
  mp --> dstrader[DSTrader JVM]
  env --> dstrader
  dstrader -->|127.0.0.1:port| tws[IB TWS / Gateway<br/>holds broker login]
```

The diagram reflects the current container-on-host runtime; it will need an update after the `dstrader-docker` prod cutover lands.

## Threat model (STRIDE)

Scoped to what DSTrader **the Java repo** owns. Container/host concerns (jump-server SSH, TWS auto-login, AWS IAM) belong to `dstrader-docker` and `dstrader-secrets`.

| Threat | Asset at risk | Mitigation in this repo |
|---|---|---|
| **S — Spoofing the FamilyFund API caller** | Reference-data writes are system-admin-only | Sanctum bearer token via `FF_API_TOKEN`; never committed; injected from SOPS in prod |
| **T — Tampering with config in transit / at rest** | `mail.properties`, IB-account assignments | SOPS+age envelope for prod; git-ignore + gitleaks for dev; portfolios are JSON in-repo and reviewed via PR |
| **R — Repudiation of orders** | IB order history | IB account holds the canonical audit trail; daily-run summary email is the second channel |
| **I — Information disclosure via committed secrets** | SMTP password, FF API token, any private key | `.gitignore` + `.gitleaks.toml` + pre-commit/pre-push hooks + CI `Security Scan` workflow (see "Layered defense" below) |
| **I — Information disclosure via market data** | Real positions, real account IDs (`U…`) | Account IDs and portfolio JSONs live in-repo for a single operator; out-of-scope for redaction. Logs `logs/*.log` are git-ignored and not shipped |
| **D — Denial of service against IB API** | Daily-run availability | Out of scope for the repo (handled by IB rate limits + reconnect logic in `IBWrapper`); not a confidentiality concern |
| **E — Elevation of privilege via deserialization** | `PortfolioUtils.loadJsonString` (GSON) — deserializes both local portfolio JSON and FamilyFund API responses via `HTTPUtils#sendGet` / `#sendGetJson` | FamilyFund is treated as trusted infra (same operator, internal API). No untrusted-network deserialization path under that assumption; revisit if FamilyFund ever exposes shared multi-tenant data |

### OWASP Top 10 (2021) — how the in-repo controls map

| OWASP risk | Where covered |
|---|---|
| A02: Cryptographic Failures | SOPS+age envelope for prod secrets; STARTTLS on the SMTP submission session |
| A05: Security Misconfiguration | Hardened `.gitignore`, `.gitleaks.toml`, pre-commit/pre-push hooks (layered defense below) |
| A07: Identification & Authentication Failures | Bearer-token auth for FamilyFund; IB password held by TWS, never by DSTrader |
| A08: Software & Data Integrity Failures | IB TWS API jar is vendor-distributed and installed into the local Maven repo per `docs/SETUP.md` §"twsapi install" — not pulled from public mirrors |
| A09: Security Logging & Monitoring | See "Logging hygiene" below; CI `Security Scan` runs on PR / push / daily cron |

Out of scope (covered elsewhere): TWS auto-login automation, AWS account hardening, jump-server SSH, MariaDB binlog, third-party CVEs in TWS API / Lombok / GSON (report upstream).

## Layered defense — keep secrets out of git

Defense in depth — each layer is independent so a miss on one is caught by the next.

1. **Hardened `.gitignore`** — blocks `*.pem`, `*.key`, `*.pgp`, `*.gpg`, `*.p12`, `*.pfx`, `*.jks`, `*.keystore`, `id_rsa`, `id_ed25519`, all `.env*` files (except `.env.example`), `mail.properties` + `mail.properties.*`, `auto_login.properties` (except `*.encr`), raw DB dumps (`*.sql.gz`, `*.ibd`, `*.frm`), and `*.jar` (which doubles as a guard against committing the vendor-distributed IB TWS API jar, not just build output).
2. **Local pre-commit hook** — `.githooks/pre-commit` extracts the staged content into a temp tree (so worktree `.git`-as-file works) and runs `gitleaks detect --no-git` against it. Install once per clone with `bin/install-git-hooks.sh` (sets `core.hooksPath`).
3. **Local pre-push hook** — `.githooks/pre-push` repeats the scan against outgoing commits so a secret added then "deleted" in history is still caught before it leaves the machine.
4. **Shared scanner runner** — both hooks source `.githooks/_gitleaks.sh`, which uses a local `gitleaks` binary if present, falls back to the official `ghcr.io/gitleaks/gitleaks` Docker image, and fails open (warn + exit 0) only when neither is available — because layer 5 is the hard gate.
5. **CI secret scan** — `.github/workflows/security-scan.yml` runs `gitleaks` on every PR, every push to `main`, and on a daily cron (see the workflow for the exact time). The build fails on any finding.
6. **Gitleaks config** — `.gitleaks.toml` extends the default rule set and only allow-lists `target/` and `out/` (build output, not ours to scan).

Emergency local bypass: `SKIP_GITLEAKS=1 git commit ...` (or `git push ...`). Do **not** use to silence a real finding; CI will still block the PR. Rotate any secret that ever hit a branch.

## What never gets committed

Anything matching the `.gitignore` patterns above. Beyond that, by convention:

| Path | Why |
|---|---|
| `mail.properties` (non-template) | SMTP password |
| `auto_login.properties` (non-`.encr`) | Headless TWS login credentials (lives in `dstrader-docker`; listed here for completeness because the `.gitignore` rule applies if anyone accidentally copies it into this repo) |
| `familyfund.properties` with a non-blank `familyfund.api_token=` | FF Sanctum bearer token — use `FF_API_TOKEN` env var instead |
| `logs/*.log`, `sysout*.log`, `daily_run.log*`, `tws.log*` | May contain account IDs, holdings, order details |
| `portfolios/*.json` with personal account IDs other than the documented IB accounts | Reviewed case-by-case; in-repo is the current convention |
| Any IB-API jar (`TwsApi.jar`) | Vendor-distributed; install locally per `docs/SETUP.md` §"twsapi install" |
| Raw DB dumps, datadirs, keystores, PEM/keyfiles | Wrong repo entirely; live in `dstrader-docker` / `dstrader-secrets` |

## Logging hygiene

`log4j2.xml` writes to `logs/dstrader.log`, `logs/tws.log`, `logs/run_report.log`, all under `logs/` which is git-ignored. Things that must not be logged:

- SMTP password (loaded into `SendMail.properties` but never printed; do not add a "loaded properties" debug line that dumps it).
- `FF_API_TOKEN` / `Authorization: Bearer …` header (set by the private auth helper in `HTTPUtils` and by `HolidayAPIClient#fetchHolidays`; do not log the full request).
- Full HTTP request/response bodies on auth-failed responses — `HTTPUtils#sendPost` raises an `IOException` that includes the FamilyFund response body on any non-2xx status (see `HTTPUtils.java` around the status-code check). That body is FamilyFund-side validation output, not a secret, but keep an eye on it if FamilyFund ever echoes the bearer back.

Account IDs (`U0000003`, etc.) and holdings **are** present in logs by design — they're operational signal for the single operator running this bot. Redact only if sharing logs externally (e.g. attaching to a bug report — see `CONTRIBUTING.md`).

## Cross-repo references

For details on the SOPS+age pipeline, key custody, and rotation runbooks:

- `jdtogni78/dstrader-docker` — **private**, containerized runtime + AWS deploy + prod SOPS cutover; future `dstrader-docker-public` will mirror the sanitized subset
- `jdtogni78/dstrader-secrets` — **private**, deploy runbook + non-ciphertext operational notes

## Out of scope

- Third-party dependency CVEs (IB TWS API, Lombok, GSON, etc.) — report upstream.
- Trading-strategy correctness and P&L outcomes — DSTrader is MIT-licensed "as is" (see `LICENSE`).
- TWS auto-login automation, AWS IAM, jump-server SSH — owned by `dstrader-docker` / `dstrader-secrets`.
