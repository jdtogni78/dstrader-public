# 0004 — Gmail SMTP for the daily report

- **Status:** Accepted
- **Date:** 2026-05-29 (back-filled — code in force since `SendMail`
  was introduced)
- **Deciders:** repo owner (`jdtogni78`)
- **Tags:** notifications, mail, integrations

## Context

Every scheduled run optionally emails an HTML report — allocation table,
per-symbol price chart PNGs embedded inline as `cid:chart-<SYM>`, status
line, and the run log as an attachment — so the single operator can
audit what happened without tailing log files. The report is the **second
channel** beside the IB account history; it's what surfaces a noisy IB
error code or a "no trades today, here's why" status.

Options for the notification channel:

- SMTP relay (Gmail / SendGrid / Mailgun / Amazon SES / self-hosted).
- A push channel (Slack / Telegram / Discord webhook, Twilio SMS).
- An ops dashboard (Grafana / a Laravel admin page in FamilyFund).

The operator already runs a Gmail account; the volume is ~3 reports / day
per portfolio; the recipient list is tiny and stable.

## Decision

Send via **Gmail SMTP, STARTTLS on port 587**, with a Gmail
**app-password** held in `mail.properties`. Implementation:
[`SendMail.getGMailSession()`](../../src/main/java/com/dotstar/dstrader/portfolio/utils/SendMail.java)
sets `mail.smtp.starttls.enable=true`, `mail.smtp.auth=true`, and
`mail.smtp.ssl.protocols=TLSv1.2`
([`SendMail.java:258-261`](../../src/main/java/com/dotstar/dstrader/portfolio/utils/SendMail.java)).
Library: `javax.mail:mail:1.4.7` ([`pom.xml:77-81`](../../pom.xml)).

`mail.properties` lives **outside the repo** (gitignored) and is
materialized in production from the SOPS+age bundle managed by
`dstrader-docker` — see [`docs/SECURITY.md`](../SECURITY.md). The
template at `mail.properties.template` declares `mail.from`,
`mail.smtp.user`, and `mail.smtp.password`; the additional
`mail.smtp.host` / `mail.smtp.port` keys read by `getGMailSession` are
**not** in the template and must be added by hand
([`docs/SECRETS.md`](../SECRETS.md) "`mail.properties` — what the
template doesn't show").

Recipient list is **hard-coded** in `DailyRun` / `AssetReportRun` /
`TestEmailSender` as placeholders `redacted1@users.noreply` /
`redacted2@users.noreply` ([`DailyRun.java:180, :261`](../../src/main/java/com/dotstar/dstrader/DailyRun.java)).
The real recipients live in the private deploy repo as a public-release
redaction ([`docs/INTEGRATIONS.md`](../INTEGRATIONS.md) §3).

**Send gate:** mail fires only when `portfolio.neededUpdate()` is true
**or** run status is non-`Success`
([`DailyRun.sendPortfolioReport`, `DailyRun.java:127-130`](../../src/main/java/com/dotstar/dstrader/DailyRun.java)).
No-op runs (no trades, no errors) are silent.

**Failure semantics:** mail is **best-effort**. `Transport.connect`
raises `MessagingException`; `DailyRun.sendReport` catches it, prints to
stderr, and falls back to plain-text — there is no guaranteed
`ERROR DailyRun -` line for an email failure. Stop condition:
**do not re-run `DailyRun` just to retry the email** — orders may already
have been placed.

## Consequences

- **Zero extra moving parts in prod.** Gmail SMTP is reachable from
  every cloud / home network; no relay service to provision, no IP
  reputation to manage.
- **No revenue / billing dependency** at our volume (~10 messages/day).
- **App-password is the load-bearing secret.** Compromise = the
  attacker can send mail as the operator from Gmail. Mitigation: the
  password is SOPS+age-encrypted in `dstrader-docker`, the env var is
  injected only at container start, and the password is excluded from
  log4j formatters (see [`docs/SECURITY.md`](../SECURITY.md) "Logging
  hygiene"). Rotation = generate a new Gmail app-password and re-encrypt.
- **Inline charts mean the HTML body is heavy** (one PNG per symbol via
  `cid:` parts) — fine at our volume; Gmail's per-message limit (25 MB)
  is the cap.
- **Externalizing the recipient list is a known drift point.** Today,
  changing recipients = code edit + redeploy; see "Risks & known drift"
  in [`docs/ARCHITECTURE.md`](../ARCHITECTURE.md). If the operator ever
  needs per-environment recipient routing this ADR gets superseded.
- **TLS protocol pinned to 1.2.** Will need a bump when JDK 21 drops
  TLS 1.2 (`jdk.tls.disabledAlgorithms`) — long horizon but tracked.

## Alternatives considered

- **Slack / Telegram webhook.** Bigger / nicer rendering for ad-hoc
  ops, but requires a workspace, a bot token (yet another secret in the
  rotation set), and rate-limit handling. For a single-operator daily
  report, email is enough.
- **A transactional-mail service (SES / SendGrid / Mailgun).** Stronger
  delivery guarantees + audit logs, but adds an account, a billing
  surface, and a dependency on the service's API. Not worth the cost at
  our volume.
- **Self-hosted SMTP relay (Postfix).** Operator already does this
  elsewhere, but adds one more service to the prod stack with no
  practical upside vs Gmail at this scale.

## References

- [`docs/INTEGRATIONS.md`](../INTEGRATIONS.md) §3 — protocol-level view
  of the mail adapter.
- [`docs/SECRETS.md`](../SECRETS.md) "`mail.properties`" — keys + the
  template-gap trap.
- [`docs/SECURITY.md`](../SECURITY.md) — SOPS+age envelope for
  `mail.properties` in prod, and the logging-hygiene rule that keeps
  the password out of logs.
- [`docs/OPERATIONS.md`](../OPERATIONS.md) §4.3 — runbook for an
  email-failure-mid-run.
