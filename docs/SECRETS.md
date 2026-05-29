# DSTrader — Secrets & Credentials

> Consolidated into [`docs/SECURITY.md`](SECURITY.md) (memory-bank initiative, #28).
> That doc is the source of truth for the secret surface, dev/prod handling, the
> SOPS+age pipeline, and the threat model. This file is kept as a thin pointer for
> backward-compatible links and the per-field quick-reference below.

This repo's direct secret surface is small. Two consumers:

| File | Used by | Required for |
|---|---|---|
| `mail.properties` | `com.dotstar.dstrader.portfolio.utils.SendMail` | Email notifications (daily-run summaries, error alerts) |
| `FF_API_TOKEN` (env var) | `familyfund.properties` reader | Pushing prices/positions to the FamilyFund web app |

Other configuration (`portfolios/*.json`, log4j, etc.) holds no secrets.

---

## Dev / pre-prod

```bash
cp mail.properties.template mail.properties
# edit mail.properties — see fields below
```

`mail.properties` is in `.gitignore`. Only `mail.properties.template` is tracked.

### `mail.properties` fields

| Key | Example | Notes |
|---|---|---|
| `mail.from` | `you@example.com` | "From" address on notification emails |
| `mail.smtp.user` | `you@example.com` | SMTP auth username |
| `mail.smtp.password` | `…` | SMTP auth password (or app-specific password) |

The SMTP host / port / TLS settings live in `SendMail.java`; only the three credentials above are externalized.

### FamilyFund API token (dev)

```bash
export FF_API_TOKEN='<dev-token-from-FamilyFund-app>'
```

Generate by logging into the FamilyFund dev app as a system-admin user and creating a personal access token. The token line in `familyfund.properties` must stay blank — env var wins.

---

## Prod

Plaintext `mail.properties` is materialized **at container start** by `dstrader-docker` from a SOPS+age-encrypted blob (`secrets/<runtime>/mail.properties.sops`). The Java app reads the materialized file — same code path as dev.

Same pattern for `FF_API_TOKEN`: the prod runtime injects it as an env var from the SOPS-decrypted bundle.

**No `.sops` ciphertext lives in this Java repo.** Source of truth for the encrypted material is `dstrader-docker`; operational runbooks live in the private `dstrader-secrets` repo.

For details on rotating prod credentials and the SOPS+age pipeline, see:

- `jdtogni78/dstrader-docker` — public, containerized runtime + decrypt pipeline
- `jdtogni78/dstrader-secrets` — **private**, deploy runbook + non-ciphertext operational notes
- `jdtogni78/dstrader-aws` — **private**, AWS deploy + prod SOPS cutover tickets (#10, #11)

---

## What never gets committed

The `.gitignore` blocks `*.pem`, `*.key`, `*.pgp`, `*.gpg`, `*.p12`, `*.pfx`, `*.jks`, `*.keystore`, `id_rsa`, `id_ed25519`, all `.env*` files, `mail.properties`, and `auto_login.properties`.

`.gitleaks.toml` + pre-commit / pre-push hooks (`bin/install-git-hooks.sh`) + the CI secret-scan workflow (`.github/workflows/security-scan.yml`) are the layered defense; see [`SECURITY.md`](../SECURITY.md).
