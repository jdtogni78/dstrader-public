# Security Policy

> For the full threat model, secrets-handling pipeline (SOPS+age, `mail.properties.template`),
> sensitive paths that must not be logged/committed, and the OWASP/STRIDE mapping, see
> [`docs/SECURITY.md`](docs/SECURITY.md). This file is kept at the repo root as the
> conventional GitHub vulnerability-reporting entry point.

## Supported versions

Only `main` (HEAD) is supported. There are no LTS branches.

## Reporting a vulnerability

**Do not file public issues for security bugs.** Use GitHub's private vulnerability reporting:

1. Go to the [Security tab](https://github.com/jdtogni78/dstrader/security) of this repository.
2. Click **Report a vulnerability**.
3. Describe the issue, impact, and reproduction steps. Attach proof-of-concept code if relevant.

You should receive an acknowledgement within **7 days**. Fix timelines are best-effort and depend on severity.

## Layered defense already in place

This repo enforces several layers to prevent secrets from being committed:

- **Pre-commit + pre-push hooks** — install with `bin/install-git-hooks.sh`; backed by [`gitleaks`](https://github.com/gitleaks/gitleaks) and `.githooks/_gitleaks.sh`.
- **CI secret scan** — `.github/workflows/security-scan.yml` runs `gitleaks` on every PR, every push to `main`, and on a daily schedule.
- **Hardened `.gitignore`** — blocks `*.pem`, `*.key`, `*.jks`, `.env*`, raw DB dumps, keystores; see the file for the full list.
- **Config templates only** — `mail.properties` and other credential-bearing configs are gitignored; only `*.template` versions are tracked. See [`docs/SECRETS.md`](docs/SECRETS.md).

If a finding shows up in `gitleaks` CI, the build fails; do not bypass with `SKIP_GITLEAKS=1` outside genuine emergencies.

## Out of scope

- Issues in third-party dependencies (Interactive Brokers TWS API, Lombok, GSON, etc.) — report those upstream.
- Trading-strategy correctness or P&L outcomes — DSTrader is provided "as is" under the MIT license (see [`LICENSE`](LICENSE)).
